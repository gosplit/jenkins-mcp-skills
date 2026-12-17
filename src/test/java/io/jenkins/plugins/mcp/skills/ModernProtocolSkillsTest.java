package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.Item;
import hudson.model.User;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;
import io.modelcontextprotocol.modern.client.transport.McpHttpRequestCustomizer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockAuthorizationStrategy;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Clients speaking MCP 2026-07-28, which the MCP Server plugin routes to its new server since 0.245.
 * Records what works on each endpoint, so a change in the MCP Server plugin shows up here.
 */
@WithJenkins
class ModernProtocolSkillsTest {

    private static final String USER = "reader";
    private static final String URI_ = "skill://acme/refunds/SKILL.md";
    private static final String CONTENT = "---\nname: refunds\ndescription: Handles refunds.\n---\n# Refunds\n";

    @TempDir
    Path skillsDir;

    private void setUp(JenkinsRule j) throws Exception {
        Path file = skillsDir.resolve("acme/refunds/SKILL.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, CONTENT);
        McpSkillsGlobalConfiguration.get().setDirectories(List.of(new SkillDirectory(skillsDir.toString())));

        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        j.jenkins.setAuthorizationStrategy(new MockAuthorizationStrategy()
                .grant(Jenkins.READ, Item.READ)
                .everywhere()
                .to(USER));
        j.jenkins.setCrumbIssuer(null);
        User.getById(USER, true);
    }

    private static List<URI> endpoints(JenkinsRule j) throws Exception {
        URI root = j.getURL().toURI();
        return List.of(root.resolve("mcp-server/mcp"), root.resolve("mcp-server/stateless"));
    }

    private static McpSyncClient client(URI endpoint, String user) {
        var transport = HttpClientMcpTransport.builder(endpoint)
                .requestCustomizer(McpHttpRequestCustomizer.fromSync((request, headers, context) -> {
                    if (user != null) {
                        headers.set(
                                "Authorization",
                                "Basic " + Base64.getEncoder()
                                        .encodeToString((user + ":" + user).getBytes(StandardCharsets.UTF_8)));
                    }
                }))
                .build();
        return McpClient.sync(transport).build();
    }

    private static String text(List<McpSchema.Content> content) {
        StringBuilder sb = new StringBuilder();
        for (McpSchema.Content c : content) {
            if (c instanceof McpSchema.TextContent t) {
                sb.append(t.text());
            }
        }
        return sb.toString();
    }

    @Test
    void toolsWorkForAuthenticatedCallersOnBothEndpoints(JenkinsRule j) throws Exception {
        setUp(j);
        for (URI endpoint : endpoints(j)) {
            McpSyncClient client = client(endpoint, USER);

            String list = text(client.tool("list_jenkins_skills").call().content());
            assertTrue(list.contains("acme/refunds"), endpoint + ": " + list);

            var read = client.tool("read_jenkins_skill").arguments(Map.of("path", "acme/refunds")).call();
            assertTrue(text(read.content()).contains("# Refunds"), endpoint + ": " + text(read.content()));
        }
    }

    @Test
    void resourcesAreListedOnBothEndpoints(JenkinsRule j) throws Exception {
        setUp(j);
        for (URI endpoint : endpoints(j)) {
            List<String> uris = client(endpoint, USER).resources().list().resources().stream()
                    .map(McpSchema.Resource::uri)
                    .toList();
            assertTrue(uris.contains(URI_), endpoint + ": " + uris);
        }
    }

    private static String readOutcome(URI endpoint, String user) {
        try {
            var result = client(endpoint, user).resource(URI_).read();
            String body = result.contents().stream()
                    .map(c -> c instanceof McpSchema.TextResourceContents t ? t.text() : "")
                    .reduce("", String::concat);
            return body.equals(CONTENT) ? "READ" : "UNEXPECTED: " + body;
        } catch (RuntimeException e) {
            return "DENIED: " + e.getMessage();
        }
    }

    /**
     * With a 2026-07-28 client the MCP Server plugin runs resource handlers with the caller in effect, so a reader
     * gets the skill and an anonymous caller does not. (Older clients on the stateless endpoint are still denied
     * for everyone; see SkillsMcpIntegrationTest.)
     */
    @Test
    void resourceReadIsAuthorizedOnBothEndpoints(JenkinsRule j) throws Exception {
        setUp(j);
        for (URI endpoint : endpoints(j)) {
            String reader = readOutcome(endpoint, USER);
            String anonymous = readOutcome(endpoint, null);
            System.out.println("MODERN resources/read " + endpoint.getPath() + " reader=" + reader + " anonymous=" + anonymous);
            assertEquals("READ", reader, endpoint.toString());
            assertTrue(anonymous.startsWith("DENIED"), endpoint + ": " + anonymous);
        }
    }

    @Test
    void anonymousCannotUseTheTools(JenkinsRule j) throws Exception {
        setUp(j);
        for (URI endpoint : endpoints(j)) {
            String outcome;
            try {
                var result = client(endpoint, null).tool("read_jenkins_skill")
                        .arguments(Map.of("path", "acme/refunds"))
                        .call();
                outcome = text(result.content());
            } catch (RuntimeException e) {
                outcome = "DENIED: " + e.getMessage();
            }
            assertFalse(outcome.contains("# Refunds"), endpoint + ": " + outcome);
        }
    }

    @Test
    void contentMatchesTheFileOnDisk(JenkinsRule j) throws Exception {
        setUp(j);
        var read = client(endpoints(j).get(0), USER)
                .tool("read_jenkins_skill")
                .arguments(Map.of("path", "acme/refunds"))
                .call();
        String body = text(read.content());
        // The tool wraps the text in the plugin's {"status","message","result"} envelope; newlines are escaped.
        assertTrue(body.contains(CONTENT.replace("\n", "\\n")), body);
        assertEquals(1, read.content().size());
    }
}
