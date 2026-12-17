package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jenkins.plugins.mcp.server.McpServerExtension;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class SkillsMcpExtensionTest {

    @Test
    void extensionIsDiscoveredByMcpServer(JenkinsRule j) {
        assertTrue(
                McpServerExtension.all().stream().anyMatch(SkillsMcpExtension.class::isInstance),
                "SkillsMcpExtension should be registered as an McpServerExtension");
    }
}
