package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.User;
import hudson.security.FullControlOnceLoggedInAuthorizationStrategy;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.io.TempDir;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/** Drives the real MCP Server plugin over streamable HTTP, as an agent would. */
@WithJenkins
class SkillsMcpIntegrationTest {

    @TempDir
    Path skillsDir;

    static String skillMd(String name, String body) {
        return "---\nname: " + name + "\ndescription: Handles " + name + ".\n---\n" + body + "\n";
    }

    private void writeSkill(String relative, String content) throws IOException {
        Path file = skillsDir.resolve(relative).resolve("SKILL.md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static McpSyncClient client(JenkinsRule j, String basicAuthUser) throws IOException {
        // JenkinsRule's test crumb issuer rejects crumb-free POSTs from anonymous callers.
        j.jenkins.setCrumbIssuer(null);
        URI base = URI.create(j.getURL().toString());
        var builder = HttpClientStreamableHttpTransport.builder(base.resolve("/").toString())
                .endpoint(base.getPath() + "mcp-server/mcp");
        if (basicAuthUser != null) {
            String auth = "Basic "
                    + Base64.getEncoder()
                            .encodeToString((basicAuthUser + ":" + basicAuthUser).getBytes(StandardCharsets.UTF_8));
            builder.httpRequestCustomizer(
                    (request, method, endpoint, body, context) -> request.setHeader("Authorization", auth));
        }
        McpSyncClient client = McpClient.sync(builder.build())
                .requestTimeout(Duration.ofSeconds(30))
                .initializationTimeout(Duration.ofSeconds(30))
                .build();
        client.initialize();
        return client;
    }

    /** The MCP Server plugin wraps annotation-backed tool results as {"status","message","result"}. */
    private static String resultOf(McpSchema.CallToolResult result) {
        return new JsonMapper().readTree(text(result)).get("result").asString();
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private void configure() throws IOException {
        writeSkill("acme/refunds", skillMd("refunds", "from disk"));
        writeSkill("deploy", skillMd("deploy", "deploy steps"));
        McpSkillsGlobalConfiguration.get().setDirectories(List.of(new SkillDirectory(skillsDir.toString())));
    }

    @Test
    void toolsListAndReadSkills(JenkinsRule j) throws Exception {
        configure();
        try (McpSyncClient client = client(j, null)) {
            List<String> toolNames =
                    client.listTools().tools().stream().map(McpSchema.Tool::name).toList();
            assertTrue(toolNames.contains("list_jenkins_skills"), toolNames.toString());
            assertTrue(toolNames.contains("read_jenkins_skill"), toolNames.toString());

            McpSchema.CallToolResult list = client.callTool(new McpSchema.CallToolRequest("list_jenkins_skills", Map.of()));
            assertFalse(Boolean.TRUE.equals(list.isError()), text(list));
            String listText = text(list);
            assertTrue(listText.contains("acme/refunds"), listText);
            assertTrue(listText.contains("skill://deploy/SKILL.md"), listText);
            assertTrue(listText.contains("Handles refunds."), listText);

            McpSchema.CallToolResult read =
                    client.callTool(new McpSchema.CallToolRequest("read_jenkins_skill", Map.of("path", "acme/refunds")));
            assertEquals(skillMd("refunds", "from disk"), resultOf(read));
        }
    }

    @Test
    void readUnknownSkillIsAToolError(JenkinsRule j) throws Exception {
        configure();
        try (McpSyncClient client = client(j, null)) {
            McpSchema.CallToolResult read =
                    client.callTool(new McpSchema.CallToolRequest("read_jenkins_skill", Map.of("path", "nope")));
            assertTrue(Boolean.TRUE.equals(read.isError()));
            assertTrue(text(read).contains("Skill not found"), text(read));
        }
    }

    @Test
    void resourcesListAndReadSkills(JenkinsRule j) throws Exception {
        configure();
        try (McpSyncClient client = client(j, null)) {
            List<McpSchema.Resource> resources = client.listResources().resources();
            McpSchema.Resource refunds = resources.stream()
                    .filter(r -> r.uri().equals("skill://acme/refunds/SKILL.md"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError(resources.toString()));
            assertEquals("refunds", refunds.name());
            assertEquals("Handles refunds.", refunds.description());
            assertEquals("text/markdown", refunds.mimeType());
            assertTrue(resources.stream().anyMatch(r -> r.uri().equals("skill://deploy/SKILL.md")));

            McpSchema.ReadResourceResult read =
                    client.readResource(new McpSchema.ReadResourceRequest("skill://acme/refunds/SKILL.md"));
            var contents = (McpSchema.TextResourceContents) read.contents().get(0);
            assertEquals(skillMd("refunds", "from disk"), contents.text());
            assertEquals("text/markdown", contents.mimeType());
        }
    }

    @Test
    void changesAreVisibleWithoutRestart(JenkinsRule j) throws Exception {
        configure();
        try (McpSyncClient client = client(j, null)) {
            String uri = "skill://acme/refunds/SKILL.md";
            assertTrue(((McpSchema.TextResourceContents) client.readResource(new McpSchema.ReadResourceRequest(uri))
                            .contents()
                            .get(0))
                    .text()
                    .contains("from disk"));

            // Edited file: visible through resources/read.
            writeSkill("acme/refunds", skillMd("refunds", "edited on disk"));
            assertTrue(((McpSchema.TextResourceContents) client.readResource(new McpSchema.ReadResourceRequest(uri))
                            .contents()
                            .get(0))
                    .text()
                    .contains("edited on disk"));

            // New skill: visible through the tool without reloading anything.
            writeSkill("brand-new", skillMd("brand-new", "added later"));
            assertTrue(text(client.callTool(new McpSchema.CallToolRequest("list_jenkins_skills", Map.of())))
                    .contains("brand-new"));

            // Removed skill: no longer readable.
            Files.delete(skillsDir.resolve("deploy/SKILL.md"));
            McpSchema.CallToolResult gone =
                    client.callTool(new McpSchema.CallToolRequest("read_jenkins_skill", Map.of("path", "deploy")));
            assertTrue(Boolean.TRUE.equals(gone.isError()));
        }
    }

    @Test
    void anonymousCannotReadSkills(JenkinsRule j) throws Exception {
        configure();
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        FullControlOnceLoggedInAuthorizationStrategy strategy = new FullControlOnceLoggedInAuthorizationStrategy();
        strategy.setAllowAnonymousRead(false);
        j.jenkins.setAuthorizationStrategy(strategy);
        j.jenkins.setCrumbIssuer(null);
        User.getById("alice", true);

        // Authenticated user can read.
        try (McpSyncClient alice = client(j, "alice")) {
            McpSchema.ReadResourceResult read =
                    alice.readResource(new McpSchema.ReadResourceRequest("skill://acme/refunds/SKILL.md"));
            assertFalse(read.contents().isEmpty());
            assertFalse(Boolean.TRUE.equals(alice.callTool(new McpSchema.CallToolRequest("list_jenkins_skills", Map.of()))
                    .isError()));
        }

        // Anonymous cannot, neither via resources nor via tools.
        try (McpSyncClient anonymous = client(j, null)) {
            assertThrows(
                    RuntimeException.class,
                    () -> anonymous.readResource(new McpSchema.ReadResourceRequest("skill://acme/refunds/SKILL.md")));
            McpSchema.CallToolResult result =
                    anonymous.callTool(new McpSchema.CallToolRequest("list_jenkins_skills", Map.of()));
            assertTrue(Boolean.TRUE.equals(result.isError()));
        }
    }

    private static String statelessCall(JenkinsRule j, String basicAuthUser, String method, String params)
            throws Exception {
        j.jenkins.setCrumbIssuer(null);
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}";
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(j.getURL() + "mcp-server/stateless"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (basicAuthUser != null) {
            request.header(
                    "Authorization",
                    "Basic "
                            + Base64.getEncoder()
                                    .encodeToString((basicAuthUser + ":" + basicAuthUser)
                                            .getBytes(StandardCharsets.UTF_8)));
        }
        return HttpClient.newHttpClient()
                .send(request.build(), HttpResponse.BodyHandlers.ofString())
                .body();
    }

    /**
     * The MCP Server plugin does not hand the caller to resource handlers on the stateless endpoint, so
     * reading a resource there is denied for everyone (fail closed). Tools work and are authorized.
     */
    @Test
    void statelessEndpointFailsClosedForResourcesAndAuthorizesTools(JenkinsRule j) throws Exception {
        configure();
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        FullControlOnceLoggedInAuthorizationStrategy strategy = new FullControlOnceLoggedInAuthorizationStrategy();
        strategy.setAllowAnonymousRead(false);
        j.jenkins.setAuthorizationStrategy(strategy);
        User.getById("alice", true);

        String resource = "{\"uri\":\"skill://acme/refunds/SKILL.md\"}";
        String asAlice = statelessCall(j, "alice", "resources/read", resource);
        assertFalse(asAlice.contains("from disk"), asAlice);
        // Quoted in the upstream issue draft: the handler runs as anonymous although alice authenticated.
        assertTrue(asAlice.contains("anonymous is missing the Overall/Read permission"), asAlice);
        assertFalse(statelessCall(j, null, "resources/read", resource).contains("from disk"));

        String tool = "{\"name\":\"read_jenkins_skill\",\"arguments\":{\"path\":\"acme/refunds\"}}";
        assertTrue(statelessCall(j, "alice", "tools/call", tool).contains("from disk"));
        assertFalse(statelessCall(j, null, "tools/call", tool).contains("from disk"));
    }
}
