package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class McpSkillsGlobalConfigurationTest {

    @TempDir
    Path tmp;

    @Test
    void permissionIsAdminister(JenkinsRule j) {
        assertEquals(Jenkins.ADMINISTER, McpSkillsGlobalConfiguration.get().getRequiredGlobalConfigPagePermission());
    }

    @Test
    void rejectsDuplicateDirectories(JenkinsRule j) {
        McpSkillsGlobalConfiguration config = McpSkillsGlobalConfiguration.get();
        String dir = tmp.toString();
        assertThrows(
                SkillValidationException.class,
                () -> config.setDirectories(List.of(new SkillDirectory(dir), new SkillDirectory(dir))));
        assertTrue(config.getDirectories().isEmpty());
    }

    @Test
    void persistsAcrossReload(JenkinsRule j) {
        McpSkillsGlobalConfiguration.get().setDirectories(List.of(new SkillDirectory(tmp.toString())));

        McpSkillsGlobalConfiguration reloaded = new McpSkillsGlobalConfiguration();

        assertEquals(
                List.of(tmp.toString()),
                reloaded.getDirectories().stream().map(SkillDirectory::getPath).toList());
    }

    @Test
    void systemPageRoundTrip(JenkinsRule j) throws Exception {
        Path other = Paths.get("").toAbsolutePath();
        McpSkillsGlobalConfiguration.get()
                .setDirectories(List.of(new SkillDirectory(tmp.toString()), new SkillDirectory(other.toString())));

        j.configRoundtrip();

        assertEquals(
                List.of(tmp.toString(), other.toString()),
                McpSkillsGlobalConfiguration.get().getDirectories().stream()
                        .map(SkillDirectory::getPath)
                        .toList());
    }

    @Test
    void emptyFormClearsDirectories(JenkinsRule j) throws Exception {
        McpSkillsGlobalConfiguration config = McpSkillsGlobalConfiguration.get();
        config.setDirectories(List.of(new SkillDirectory(tmp.toString())));

        config.setDirectories(List.of());
        j.configRoundtrip();

        assertTrue(McpSkillsGlobalConfiguration.get().getDirectories().isEmpty());
    }

    /** Controllers that ran a build with access rules have them in config.xml; that must still load. */
    @Test
    void loadsConfigurationSavedWithAccessRules(JenkinsRule j) throws Exception {
        String xml = "<?xml version='1.1' encoding='UTF-8'?>\n"
                + "<io.jenkins.plugins.mcp.skills.McpSkillsGlobalConfiguration>\n"
                + "  <directories>\n"
                + "    <io.jenkins.plugins.mcp.skills.SkillDirectory>\n"
                + "      <path>" + tmp + "</path>\n"
                + "    </io.jenkins.plugins.mcp.skills.SkillDirectory>\n"
                + "  </directories>\n"
                + "  <accessRules>\n"
                + "    <io.jenkins.plugins.mcp.skills.SkillAccessRule>\n"
                + "      <pathPrefix>admin/</pathPrefix>\n"
                + "      <permission>hudson.model.Hudson.Administer</permission>\n"
                + "    </io.jenkins.plugins.mcp.skills.SkillAccessRule>\n"
                + "  </accessRules>\n"
                + "</io.jenkins.plugins.mcp.skills.McpSkillsGlobalConfiguration>\n";
        java.nio.file.Files.writeString(
                j.jenkins.getRootDir().toPath().resolve("io.jenkins.plugins.mcp.skills.McpSkillsGlobalConfiguration.xml"), xml);

        McpSkillsGlobalConfiguration reloaded = new McpSkillsGlobalConfiguration();

        assertEquals(
                List.of(tmp.toString()),
                reloaded.getDirectories().stream().map(SkillDirectory::getPath).toList());
    }

    @Test
    void relativeDirectoryIsResolvedAgainstJenkinsHome(JenkinsRule j) throws Exception {
        Path skill = j.jenkins.getRootDir().toPath().resolve("skills/team/deploy/SKILL.md");
        java.nio.file.Files.createDirectories(skill.getParent());
        java.nio.file.Files.writeString(skill, "---\nname: deploy\ndescription: Deploys.\n---\n# Deploy\n");

        McpSkillsGlobalConfiguration.get().setDirectories(List.of(new SkillDirectory("skills")));

        assertEquals("skills", McpSkillsGlobalConfiguration.get().getDirectories().get(0).getPath());
        assertEquals(
                j.jenkins.getRootDir().toPath().resolve("skills").normalize(),
                McpSkillsGlobalConfiguration.get().getDirectories().get(0).toPath());
        assertEquals(List.of("team/deploy"), SkillCatalog.list().stream().map(SkillEntry::path).toList());
    }

    @Test
    void formValidationShowsWhereARelativePathPoints(JenkinsRule j) throws Exception {
        java.nio.file.Files.createDirectories(j.jenkins.getRootDir().toPath().resolve("skills"));
        SkillDirectory.DescriptorImpl descriptor = j.jenkins.getDescriptorByType(SkillDirectory.DescriptorImpl.class);

        hudson.util.FormValidation existing = descriptor.doCheckPath("skills");
        assertEquals(hudson.util.FormValidation.Kind.OK, existing.kind);
        assertTrue(existing.getMessage().contains(j.jenkins.getRootDir().toPath().resolve("skills").toString()),
                existing.getMessage());

        hudson.util.FormValidation missing = descriptor.doCheckPath("no-such-dir");
        assertEquals(hudson.util.FormValidation.Kind.WARNING, missing.kind);
        assertTrue(missing.getMessage().contains("no-such-dir"), missing.getMessage());
    }
}
