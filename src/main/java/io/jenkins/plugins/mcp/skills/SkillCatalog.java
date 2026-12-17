package io.jenkins.plugins.mcp.skills;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The skills currently served, merged from all configured directories. Always reads current data, so
 * changes on disk or in the configuration are visible to the next request without restarting Jenkins.
 */
public final class SkillCatalog {

    private static final Logger LOGGER = Logger.getLogger(SkillCatalog.class.getName());

    private SkillCatalog() {}

    /** All valid skills (directories in configured order; the first directory wins on a path conflict). */
    public static List<SkillEntry> list() {
        return merge(McpSkillsGlobalConfiguration.get().getSources());
    }

    static List<SkillEntry> merge(List<DirectorySkillSource> sources) {
        Map<String, SkillEntry> byPath = new LinkedHashMap<>();
        for (DirectorySkillSource source : sources) {
            for (SkillEntry entry : source.load()) {
                if (byPath.putIfAbsent(entry.path(), entry) != null) {
                    LOGGER.log(Level.WARNING, "Skill ''{0}'' from {1} ignored: an earlier source already provides it",
                            new Object[] {entry.path(), source.describe()});
                }
            }
        }
        return new ArrayList<>(byPath.values());
    }

    public static Optional<SkillEntry> find(String path) {
        return list().stream().filter(e -> e.path().equals(path)).findFirst();
    }

    /** Finds a skill by the URI of its SKILL.md, for example {@code skill://acme/refunds/SKILL.md}. */
    public static Optional<SkillEntry> findByUri(String uri) {
        return list().stream().filter(e -> e.uri().equals(uri)).findFirst();
    }
}
