package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SkillPathAndDocumentTest {

    @ParameterizedTest
    @ValueSource(strings = {"git-workflow", "a", "acme/billing/refunds", "v1.2/pdf-processing", "team_x/a1-b2"})
    void acceptsValidPaths(String path) {
        assertEquals(path, SkillPath.validate(path));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "Refunds",
                "-a",
                "a-",
                "a--b",
                "a b",
                "acme//refunds",
                "/refunds",
                "refunds/",
                "Acme/refunds",
                "../refunds",
                "acme/Refunds",
                "a_b"
            })
    void rejectsInvalidPaths(String path) {
        assertThrows(SkillValidationException.class, () -> SkillPath.validate(path));
    }

    @Test
    void rejectsNameLongerThan64() {
        assertThrows(SkillValidationException.class, () -> SkillPath.validate("a".repeat(65)));
        SkillPath.validate("a".repeat(64));
    }

    @Test
    void buildsUriAndName() {
        assertEquals("skill://acme/refunds/SKILL.md", SkillPath.skillMdUri("acme/refunds"));
        assertEquals("refunds", SkillPath.nameOf("acme/refunds"));
        assertEquals("refunds", SkillPath.nameOf("refunds"));
    }

    @Test
    void parsesFrontmatterVerbatim() {
        SkillDocument doc = SkillDocument.parse("---\r\nname: refunds\r\ndescription: Do refunds.\r\n"
                + "license: MIT\r\nmetadata:\r\n  team: billing\r\n---\r\n# Body\r\n");
        assertEquals("refunds", doc.getName());
        assertEquals("Do refunds.", doc.getDescription());
        assertEquals("MIT", doc.getFrontmatter().get("license"));
        assertEquals(java.util.Map.of("team", "billing"), doc.getFrontmatter().get("metadata"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "   ",
                "# no frontmatter",
                "---\nname: a\ndescription: d\n",
                "---\nname: a\n---\n",
                "---\ndescription: d\n---\n",
                "---\nname: Bad_Name\ndescription: d\n---\n",
                "---\nname: a\ndescription: \"\"\n---\n",
                "---\nname: a\nname: b\ndescription: d\n---\n",
                "---\n- a\n- b\n---\n",
                "---\nname: [unclosed\ndescription: d\n---\n"
            })
    void rejectsInvalidDocuments(String content) {
        assertThrows(SkillValidationException.class, () -> SkillDocument.parse(content));
    }

    @Test
    void rejectsTooLongDescription() {
        String content = "---\nname: a\ndescription: " + "x".repeat(1025) + "\n---\n";
        assertThrows(SkillValidationException.class, () -> SkillDocument.parse(content));
    }

    @Test
    void doesNotInstantiateArbitraryYamlTags() {
        assertThrows(
                SkillValidationException.class,
                () -> SkillDocument.parse("---\nname: !!javax.script.ScriptEngineManager []\ndescription: d\n---\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsEmptyDirectoryPaths(String path) {
        assertThrows(SkillValidationException.class, () -> new SkillDirectory(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {"skills", "relative/dir", " skills "})
    void acceptsRelativeDirectoryPaths(String path) {
        assertEquals(path.strip(), new SkillDirectory(path).getPath());
    }

    @Test
    void acceptsAbsoluteDirectoryPath() {
        String absolute = java.nio.file.Paths.get("").toAbsolutePath().toString();
        assertEquals(absolute, new SkillDirectory(absolute).getPath());
    }
}
