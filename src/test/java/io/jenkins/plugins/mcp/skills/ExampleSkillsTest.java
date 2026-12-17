package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.model.Result;
import hudson.tasks.junit.JUnitResultArchiver;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.CreateFileBuilder;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps examples/skills honest: every tool, parameter, result field and status the skills mention must exist
 * in the real MCP Server plugin, and the read-only role must not mention tools that change Jenkins.
 */
@WithJenkins
class ExampleSkillsTest {

    static final Path EXAMPLES = Paths.get("examples", "skills").toAbsolutePath();

    private static final Set<String> MUTATING_TOOLS = Set.of(
            "triggerBuild",
            "rebuildBuild",
            "replayBuild",
            "cancelBuild",
            "updateBuild",
            "createPipeline",
            "scanMultibranchPipeline");

    private static final Set<String> JENKINS_RESULTS = Set.of("SUCCESS", "FAILURE", "UNSTABLE", "ABORTED", "SEVERE", "WARNING");

    private static final JsonMapper JSON = new JsonMapper();

    private static McpSyncClient client(JenkinsRule j) throws IOException {
        j.jenkins.setCrumbIssuer(null);
        URI base = URI.create(j.getURL().toString());
        McpSyncClient client = McpClient.sync(HttpClientStreamableHttpTransport.builder(
                                base.resolve("/").toString())
                        .endpoint(base.getPath() + "mcp-server/mcp")
                        .build())
                .requestTimeout(Duration.ofSeconds(60))
                .initializationTimeout(Duration.ofSeconds(60))
                .build();
        client.initialize();
        return client;
    }

    /** Annotation-backed tools wrap their value as {"status","message","result"}. */
    private static JsonNode call(McpSyncClient client, String tool, Map<String, Object> args) {
        McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(tool, args));
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(Boolean.TRUE.equals(result.isError()), tool + " failed: " + text);
        JsonNode root = JSON.readTree(text);
        return root.has("result") ? root.get("result") : root;
    }

    private static void collectKeys(JsonNode node, Set<String> keys) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> {
                keys.add(entry.getKey());
                collectKeys(entry.getValue(), keys);
            });
        } else if (node.isArray()) {
            node.forEach(child -> collectKeys(child, keys));
        }
    }

    private static List<Path> skillFiles() throws IOException {
        try (Stream<Path> files = Files.walk(EXAMPLES)) {
            return files.filter(p -> p.getFileName().toString().equals("SKILL.md")).sorted().toList();
        }
    }

    @Test
    void allExampleSkillsAreValidAndHaveTheDocumentedPaths(JenkinsRule j) {
        List<String> paths = new DirectorySkillSource(EXAMPLES).load().stream()
                .map(SkillEntry::path)
                .sorted()
                .toList();

        assertEquals(
                List.of(
                        "admin/jenkins-admin-health",
                        "engineer/jenkins-pipeline-debug",
                        "engineer/jenkins-run-builds",
                        "jenkins-mcp-basics",
                        "viewer/jenkins-build-triage"),
                paths);
    }

    @Test
    void viewerSkillsDoNotMentionToolsThatChangeJenkins() throws IOException {
        for (Path file : skillFiles()) {
            String rel = EXAMPLES.relativize(file).toString().replace('\\', '/');
            if (!rel.startsWith("viewer/")) {
                continue;
            }
            String body = Files.readString(file);
            for (String tool : MUTATING_TOOLS) {
                // The skill may name a mutating tool only to hand over to another skill, never as a step.
                assertFalse(body.contains("`" + tool + "`"), rel + " mentions " + tool);
            }
        }
    }

    @Test
    void everyToolParameterFieldAndStatusMentionedExistsInThePlugin(JenkinsRule j) throws Exception {
        FreeStyleProject project = j.createFreeStyleProject("demo");
        // One failing test, so the junit tools return real data.
        project.getBuildersList()
                .add(new CreateFileBuilder(
                        "TEST-demo.xml",
                        "<testsuite name=\"demo\" tests=\"2\" failures=\"1\">"
                                + "<testcase classname=\"demo.A\" name=\"passes\"/>"
                                + "<testcase classname=\"demo.A\" name=\"fails\"><failure message=\"boom\">trace</failure></testcase>"
                                + "</testsuite>"));
        project.getPublishersList().add(new JUnitResultArchiver("TEST-demo.xml"));
        j.assertBuildStatus(Result.UNSTABLE, project.scheduleBuild2(0));

        Set<String> known = new HashSet<>();
        String descriptions;
        try (McpSyncClient client = client(j)) {
            List<McpSchema.Tool> tools = client.listTools().tools();
            for (McpSchema.Tool tool : tools) {
                known.add(tool.name());
                if (tool.inputSchema() != null
                        && tool.inputSchema().get("properties") instanceof Map<?, ?> properties) {
                    properties.keySet().forEach(key -> known.add(String.valueOf(key)));
                }
            }
            descriptions = tools.stream()
                    .map(t -> t.name() + " " + t.description())
                    .collect(Collectors.joining("\n"));

            // Fields that appear in real responses.
            collectKeys(call(client, "whoAmI", Map.of()), known);
            collectKeys(call(client, "getStatus", Map.of()), known);
            collectKeys(call(client, "getJobs", Map.of()), known);
            collectKeys(call(client, "getJob", Map.of("jobFullName", "demo")), known);
            collectKeys(call(client, "getBuild", Map.of("jobFullName", "demo")), known);
            collectKeys(call(client, "getBuildLog", Map.of("jobFullName", "demo")), known);
            collectKeys(
                    call(client, "searchBuildLog", Map.of("jobFullName", "demo", "pattern", "Finished", "contextLines", 1)),
                    known);
            collectKeys(call(client, "getBuildChangeSets", Map.of("jobFullName", "demo")), known);
            collectKeys(call(client, "getSystemLog", Map.of("limit", 5)), known);
            collectKeys(call(client, "getTestResults", Map.of("jobFullName", "demo")), known);
            collectKeys(call(client, "getFlakyFailures", Map.of("jobFullName", "demo")), known);
        }

        Pattern camel = Pattern.compile("`([a-z][a-z0-9]*[A-Z][A-Za-z0-9]*)`");
        Pattern constant = Pattern.compile("`([A-Z]+_[A-Z_]+)`");
        Set<String> unknown = new TreeSet<>();
        for (Path file : skillFiles()) {
            String body = Files.readString(file);
            Matcher m = camel.matcher(body);
            while (m.find()) {
                String token = m.group(1);
                if (!known.contains(token) && !descriptions.contains(token)) {
                    unknown.add(EXAMPLES.relativize(file) + ": " + token);
                }
            }
            m = constant.matcher(body);
            while (m.find()) {
                String token = m.group(1);
                if (!JENKINS_RESULTS.contains(token) && !descriptions.contains(token)) {
                    unknown.add(EXAMPLES.relativize(file) + ": " + token);
                }
            }
        }
        assertTrue(unknown.isEmpty(), "Skills mention names the Jenkins MCP plugin does not have: " + unknown);
    }

    @Test
    void documentedQueueAndBuildFlowMatchesTheRealTools(JenkinsRule j) throws Exception {
        FreeStyleProject project = j.createFreeStyleProject("demo");
        try (McpSyncClient client = client(j)) {
            JsonNode item = call(client, "triggerBuild", Map.of("jobFullName", "demo"));
            assertTrue(item.has("id"), "queue item has an id: " + item);

            long id = item.get("id").asLong();
            JsonNode state = null;
            for (int i = 0; i < 60; i++) {
                state = call(client, "getQueueItem", Map.of("id", id));
                if (state.has("executable") && !state.get("executable").isNull()) {
                    break;
                }
                Thread.sleep(500);
            }
            assertTrue(state.has("executable"), "queue item reports the started build: " + state);
            int number = state.get("executable").get("number").asInt();

            j.waitUntilNoActivity();
            JsonNode build = call(client, "getBuild", Map.of("jobFullName", "demo", "buildNumber", number));
            assertEquals("SUCCESS", build.get("result").asString());
            assertFalse(build.get("building").asBoolean());
            assertEquals(number, project.getLastBuild().getNumber());
        }
    }
}
