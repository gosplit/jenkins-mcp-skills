package io.jenkins.plugins.mcp.skills;

import java.util.regex.Pattern;

/**
 * The {@code <skill-path>} part of {@code skill://<skill-path>/SKILL.md}.
 *
 * <p>The last segment is the skill name and follows the Agent Skills naming rules (1-64 characters,
 * lowercase letters, digits and single hyphens, no leading or trailing hyphen). Preceding segments are
 * a free organizational prefix; this plugin restricts them to lowercase URI-safe characters.
 */
public final class SkillPath {

    public static final String URI_SCHEME_PREFIX = "skill://";
    public static final String SKILL_FILE = "SKILL.md";

    static final int MAX_NAME_LENGTH = 64;
    private static final Pattern NAME = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
    private static final Pattern PREFIX_SEGMENT = Pattern.compile("[a-z0-9][a-z0-9._-]*");

    private SkillPath() {}

    /** Validates {@code path} and returns it unchanged. */
    public static String validate(String path) {
        if (path == null || path.isEmpty()) {
            throw new SkillValidationException("Skill path must not be empty.");
        }
        String[] segments = path.split("/", -1);
        for (int i = 0; i < segments.length - 1; i++) {
            if (!PREFIX_SEGMENT.matcher(segments[i]).matches()) {
                throw new SkillValidationException("Invalid path segment '" + segments[i]
                        + "'. Prefix segments must start with a lowercase letter or digit and contain only"
                        + " lowercase letters, digits, '.', '_' and '-'.");
            }
        }
        validateName(segments[segments.length - 1]);
        return path;
    }

    /** Validates a skill name as defined by the Agent Skills specification. */
    public static String validateName(String name) {
        if (name == null || name.isEmpty()) {
            throw new SkillValidationException("Skill name must not be empty.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new SkillValidationException("Skill name '" + name + "' is longer than " + MAX_NAME_LENGTH
                    + " characters.");
        }
        if (!NAME.matcher(name).matches()) {
            throw new SkillValidationException("Invalid skill name '" + name
                    + "'. Use lowercase letters, digits and single hyphens; do not start or end with a hyphen.");
        }
        return name;
    }

    /** The skill name: the last path segment. */
    public static String nameOf(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The URI of the skill's SKILL.md, for example {@code skill://acme/refunds/SKILL.md}. */
    public static String skillMdUri(String path) {
        return URI_SCHEME_PREFIX + path + "/" + SKILL_FILE;
    }
}
