package io.jenkins.plugins.mcp.skills;

import hudson.Extension;
import hudson.security.ACL;
import io.jenkins.plugins.mcp.server.McpServerExtension;
import io.jenkins.plugins.mcp.server.annotation.Tool;
import io.jenkins.plugins.mcp.server.annotation.ToolParam;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jenkins.model.Jenkins;
import org.springframework.security.core.Authentication;

/**
 * Publishes the skills found in the configured skill directories ({@link SkillCatalog}) through the MCP Server plugin.
 *
 * <ul>
 *   <li>Resources {@code skill://<path>/SKILL.md}: the MCP Server plugin builds its resource list once at
 *       startup, so a skill added later has no resource until that plugin is reloaded. The content of a
 *       listed skill is read on every request and is always current.
 *   <li>Tools {@code list_jenkins_skills} and {@code read_jenkins_skill}: always current, for clients that
 *       do not use resources.
 * </ul>
 */
@Extension
public class SkillsMcpExtension implements McpServerExtension {

    static final String MIME_TYPE = "text/markdown";

    /**
     * Key under which the MCP Server plugin stores the caller in the transport context. Its {@code Endpoint}
     * class is not available to other plugins, so the value is repeated here; if it changes, resource reads
     * fall back to the thread's authentication and anonymous callers are denied (fail closed).
     */
    private static final String AUTHENTICATION_CONTEXT_KEY = "io.jenkins.plugins.mcp.server.Endpoint.authentication";

    @Override
    public List<McpServerFeatures.SyncResourceSpecification> getSyncResources() {
        return SkillCatalog.list().stream().map(SkillsMcpExtension::toResource).toList();
    }

    private static McpServerFeatures.SyncResourceSpecification toResource(SkillEntry skill) {
        McpSchema.Resource resource = McpSchema.Resource.builder()
                .uri(skill.uri())
                .name(skill.name())
                .description(skill.description())
                .mimeType(MIME_TYPE)
                .build();
        return new McpServerFeatures.SyncResourceSpecification(resource, SkillsMcpExtension::readResource);
    }

    static McpSchema.ReadResourceResult readResource(
            McpSyncServerExchange exchange, McpSchema.ReadResourceRequest request) {
        // Resource handlers are not wrapped by the MCP Server plugin, so authorize here and fail closed.
        Authentication caller = null;
        if (exchange != null && exchange.transportContext() != null) {
            caller = (Authentication) exchange.transportContext().get(AUTHENTICATION_CONTEXT_KEY);
        }
        if (caller == null) {
            caller = Jenkins.getAuthentication2();
        }
        SkillEntry skill;
        try (var ignored = ACL.as2(caller)) {
            Jenkins.get().checkPermission(Jenkins.READ);
            skill = SkillCatalog.findByUri(request.uri())
                    .orElseThrow(() -> McpError.RESOURCE_NOT_FOUND.apply(request.uri()));
        }
        return new McpSchema.ReadResourceResult(
                List.of(new McpSchema.TextResourceContents(skill.uri(), MIME_TYPE, skill.content())));
    }

    @Tool(
            name = "list_jenkins_skills",
            description = "Lists the skills (operating instructions) available on this Jenkins server. "
                    + "Returns each skill's path, name, description and uri. Call read_jenkins_skill with the path "
                    + "to get the full instructions.",
            annotations =
                    @Tool.Annotations(
                            title = "List Jenkins skills",
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    public List<Map<String, String>> listJenkinsSkills() {
        return SkillCatalog.list().stream()
                .map(skill -> {
                    Map<String, String> item = new LinkedHashMap<>();
                    item.put("path", skill.path());
                    item.put("name", skill.name());
                    item.put("description", skill.description());
                    item.put("uri", skill.uri());
                    return item;
                })
                .toList();
    }

    @Tool(
            name = "read_jenkins_skill",
            description = "Returns the complete SKILL.md of a skill on this Jenkins server.",
            annotations =
                    @Tool.Annotations(
                            title = "Read a Jenkins skill",
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    public String readJenkinsSkill(
            @ToolParam(description = "The skill path from list_jenkins_skills, for example 'acme/refunds'")
                    String path) {
        return SkillCatalog.find(path)
                .map(SkillEntry::content)
                .orElseThrow(() -> new IllegalArgumentException("Skill not found: " + path));
    }
}
