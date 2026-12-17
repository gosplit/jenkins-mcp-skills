package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DirectorySkillSourceTest {

    @TempDir
    Path root;

    static String skillMd(String name) {
        return "---\nname: " + name + "\ndescription: Handles " + name + ".\n---\n# " + name + "\n";
    }

    private Path write(String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private List<String> loadedPaths() {
        return new DirectorySkillSource(root).load().stream().map(SkillEntry::path).sorted().collect(Collectors.toList());
    }

    @Test
    void loadsFlatAndNestedSkills() throws IOException {
        write("deploy/SKILL.md", skillMd("deploy"));
        write("acme/billing/refunds/SKILL.md", skillMd("refunds"));
        write("acme/billing/refunds/references/FORMS.md", "ignored supporting file");
        write("README.md", "not a skill");

        assertEquals(List.of("acme/billing/refunds", "deploy"), loadedPaths());
    }

    @Test
    void entryHasUriNameAndContent() throws IOException {
        write("acme/refunds/SKILL.md", skillMd("refunds"));

        SkillEntry entry = new DirectorySkillSource(root).load().get(0);

        assertEquals("skill://acme/refunds/SKILL.md", entry.uri());
        assertEquals("refunds", entry.name());
        assertEquals("Handles refunds.", entry.description());
        assertEquals(skillMd("refunds"), entry.content());
    }

    @Test
    void skipsInvalidSkillsAndKeepsTheRest() throws IOException {
        write("good/SKILL.md", skillMd("good"));
        write("mismatch/SKILL.md", skillMd("other"));
        write("no-frontmatter/SKILL.md", "# nothing here");
        write("Bad_Name/SKILL.md", skillMd("bad-name"));
        write("big/SKILL.md", skillMd("big") + "x".repeat((int) DirectorySkillSource.MAX_FILE_BYTES));
        Path binary = root.resolve("binary/SKILL.md");
        Files.createDirectories(binary.getParent());
        Files.write(binary, new byte[] {'-', '-', '-', '\n', (byte) 0xC3, (byte) 0x28});

        assertEquals(List.of("good"), loadedPaths());
    }

    @Test
    void ignoresSkillMdDirectlyInTheRoot() throws IOException {
        write("SKILL.md", skillMd("root"));
        write("ok/SKILL.md", skillMd("ok"));

        assertEquals(List.of("ok"), loadedPaths());
    }

    @Test
    void doesNotFollowSymbolicLinks() throws IOException {
        Path outside = Files.createTempDirectory("outside-skills");
        Files.createDirectories(outside.resolve("linked"));
        Files.writeString(outside.resolve("linked/SKILL.md"), skillMd("linked"));
        Path secret = Files.createTempFile("secret", ".md");
        Files.writeString(secret, skillMd("stolen"));
        try {
            Files.createSymbolicLink(root.resolve("dirlink"), outside.resolve("linked"));
            Files.createDirectories(root.resolve("stolen"));
            Files.createSymbolicLink(root.resolve("stolen/SKILL.md"), secret);
        } catch (UnsupportedOperationException | IOException | SecurityException e) {
            Assumptions.abort("Cannot create symbolic links here: " + e);
        }
        write("real/SKILL.md", skillMd("real"));

        assertEquals(List.of("real"), loadedPaths());
    }

    @Test
    void missingDirectoryYieldsNoSkills() {
        assertTrue(new DirectorySkillSource(root.resolve("does-not-exist")).load().isEmpty());
    }

    @Test
    void respectsMaxDepth() throws IOException {
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < DirectorySkillSource.MAX_DEPTH + 2; i++) {
            deep.append("d").append(i).append('/');
        }
        write(deep + "deep/SKILL.md", skillMd("deep"));
        write("shallow/SKILL.md", skillMd("shallow"));

        assertEquals(List.of("shallow"), loadedPaths());
    }

    @Test
    void readsFreshContentOnEveryLoad() throws IOException {
        Path file = write("deploy/SKILL.md", skillMd("deploy"));
        DirectorySkillSource source = new DirectorySkillSource(root);
        assertEquals(skillMd("deploy"), source.load().get(0).content());

        Files.writeString(file, skillMd("deploy") + "updated\n", StandardCharsets.UTF_8);

        assertTrue(source.load().get(0).content().endsWith("updated\n"));
    }

    @Test
    void earlierDirectoryWinsOnPathConflict(@TempDir Path second) throws IOException {
        write("deploy/SKILL.md", skillMd("deploy") + "from-first\n");
        Files.createDirectories(second.resolve("deploy"));
        Files.writeString(second.resolve("deploy/SKILL.md"), skillMd("deploy") + "from-second\n");
        Files.createDirectories(second.resolve("only-second"));
        Files.writeString(second.resolve("only-second/SKILL.md"), skillMd("only-second"));

        List<SkillEntry> merged =
                SkillCatalog.merge(List.of(new DirectorySkillSource(root), new DirectorySkillSource(second)));

        assertEquals(
                List.of("deploy", "only-second"),
                merged.stream().map(SkillEntry::path).sorted().toList());
        assertTrue(merged.stream()
                .filter(e -> e.path().equals("deploy"))
                .findFirst()
                .orElseThrow()
                .content()
                .endsWith("from-first\n"));
    }
}
