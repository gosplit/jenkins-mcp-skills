package io.jenkins.plugins.mcp.skills;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * A parsed {@code SKILL.md}: YAML frontmatter followed by a Markdown body.
 *
 * <p>Independent of MCP and Jenkins so it can be reused by whatever transport serves the skill.
 */
public final class SkillDocument {

    static final int MAX_DESCRIPTION_LENGTH = 1024;
    private static final String DELIMITER = "---";

    private final Map<String, Object> frontmatter;
    private final String name;
    private final String description;

    private SkillDocument(Map<String, Object> frontmatter, String name, String description) {
        this.frontmatter = frontmatter;
        this.name = name;
        this.description = description;
    }

    /**
     * Parses and validates the content of a SKILL.md.
     *
     * @throws SkillValidationException if the frontmatter is missing, malformed, or lacks a valid
     *     {@code name} or {@code description}
     */
    public static SkillDocument parse(String content) {
        if (content == null || content.isBlank()) {
            throw new SkillValidationException("SKILL.md content must not be empty.");
        }
        String yamlText = extractFrontmatter(content);
        Object loaded;
        try {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            options.setMaxAliasesForCollections(10);
            loaded = new Yaml(new SafeConstructor(options)).load(yamlText);
        } catch (YAMLException e) {
            throw new SkillValidationException("SKILL.md frontmatter is not valid YAML: " + e.getMessage(), e);
        }
        if (!(loaded instanceof Map<?, ?> raw)) {
            throw new SkillValidationException("SKILL.md frontmatter must be a YAML mapping.");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        raw.forEach((k, v) -> map.put(String.valueOf(k), v));

        String name = requireString(map, "name");
        SkillPath.validateName(name);
        String description = requireString(map, "description");
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new SkillValidationException(
                    "Frontmatter 'description' is longer than " + MAX_DESCRIPTION_LENGTH + " characters.");
        }
        return new SkillDocument(Collections.unmodifiableMap(map), name, description);
    }

    private static String extractFrontmatter(String content) {
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        String[] lines = text.split("\r?\n", -1);
        if (!lines[0].stripTrailing().equals(DELIMITER)) {
            throw new SkillValidationException("SKILL.md must begin with YAML frontmatter delimited by '---'.");
        }
        StringBuilder yaml = new StringBuilder();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].stripTrailing().equals(DELIMITER)) {
                return yaml.toString();
            }
            yaml.append(lines[i]).append('\n');
        }
        throw new SkillValidationException("SKILL.md frontmatter is not closed with a '---' line.");
    }

    private static String requireString(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String s) || s.isBlank()) {
            throw new SkillValidationException("Frontmatter must contain a non-empty string '" + key + "'.");
        }
        return s;
    }

    /** All frontmatter fields exactly as written by the author. */
    public Map<String, Object> getFrontmatter() {
        return frontmatter;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }
}
