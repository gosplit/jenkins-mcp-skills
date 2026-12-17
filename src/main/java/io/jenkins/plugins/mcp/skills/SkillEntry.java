package io.jenkins.plugins.mcp.skills;

/**
 * A validated skill ready to be served: where it lives, its raw SKILL.md and the parsed frontmatter.
 *
 * @param path the {@code <skill-path>} in {@code skill://<skill-path>/SKILL.md}
 * @param content the complete SKILL.md, served unchanged
 * @param document the parsed frontmatter of {@code content}
 */
public record SkillEntry(String path, String content, SkillDocument document) {

    /**
     * Builds an entry, enforcing that the frontmatter {@code name} equals the last path segment.
     *
     * @throws SkillValidationException if the path or content is invalid
     */
    public static SkillEntry of(String path, String content) {
        SkillPath.validate(path);
        SkillDocument document = SkillDocument.parse(content);
        String expected = SkillPath.nameOf(path);
        if (!document.getName().equals(expected)) {
            throw new SkillValidationException("Frontmatter name '" + document.getName()
                    + "' must equal the last segment of the path ('" + expected + "').");
        }
        return new SkillEntry(path, content, document);
    }

    public String name() {
        return document.getName();
    }

    public String description() {
        return document.getDescription();
    }

    /** The URI of the SKILL.md resource. */
    public String uri() {
        return SkillPath.skillMdUri(path);
    }
}
