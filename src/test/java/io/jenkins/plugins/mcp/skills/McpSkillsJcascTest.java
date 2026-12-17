package io.jenkins.plugins.mcp.skills;

import static io.jenkins.plugins.casc.misc.Util.getUnclassifiedRoot;
import static io.jenkins.plugins.casc.misc.Util.toYamlString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jenkins.plugins.casc.ConfigurationAsCode;
import io.jenkins.plugins.casc.ConfigurationContext;
import io.jenkins.plugins.casc.ConfiguratorRegistry;
import io.jenkins.plugins.casc.misc.JenkinsConfiguredWithCodeRule;
import io.jenkins.plugins.casc.misc.junit.jupiter.WithJenkinsConfiguredWithCode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Absolute paths look different on Windows and Linux, so the YAML is generated per platform. */
@WithJenkinsConfiguredWithCode
class McpSkillsJcascTest {

    private static final Path FIRST = Paths.get("").toAbsolutePath();
    private static final Path SECOND = FIRST.getParent();

    private static void apply(String yaml) throws Exception {
        Path file = Files.createTempFile("jcasc-skills", ".yaml");
        Files.writeString(file, yaml);
        ConfigurationAsCode.get().configure(file.toString());
    }

    private static String yamlFor(Path... directories) {
        StringBuilder yaml = new StringBuilder("unclassified:\n  mcpSkills:\n    directories:\n");
        for (Path directory : directories) {
            yaml.append("      - path: '").append(directory).append("'\n");
        }
        return yaml.toString();
    }

    private static List<String> configuredPaths() {
        return McpSkillsGlobalConfiguration.get().getDirectories().stream()
                .map(SkillDirectory::getPath)
                .toList();
    }

    @Test
    void loadsDirectoriesFromJcasc(JenkinsConfiguredWithCodeRule j) throws Exception {
        apply(yamlFor(FIRST, SECOND));

        assertEquals(List.of(FIRST.toString(), SECOND.toString()), configuredPaths());
    }

    @Test
    void exportsDirectories(JenkinsConfiguredWithCodeRule j) throws Exception {
        apply(yamlFor(FIRST));

        ConfigurationContext context = new ConfigurationContext(ConfiguratorRegistry.get());
        String exported = toYamlString(getUnclassifiedRoot(context).get("mcpSkills"));

        assertTrue(exported.startsWith("directories:"), exported);
        assertTrue(exported.contains(FIRST.toString().replace("\\", "\\\\")) || exported.contains(FIRST.toString()), exported);
    }

    @Test
    void reapplyingJcascReplacesTheDirectories(JenkinsConfiguredWithCodeRule j) throws Exception {
        apply(yamlFor(FIRST, SECOND));
        apply(yamlFor(SECOND));

        assertEquals(List.of(SECOND.toString()), configuredPaths());
    }
}
