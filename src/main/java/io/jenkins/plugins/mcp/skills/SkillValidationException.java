package io.jenkins.plugins.mcp.skills;

/** Thrown when a skill path or SKILL.md does not satisfy the Agent Skills / SEP-2640 rules. */
public class SkillValidationException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public SkillValidationException(String message) {
        super(message);
    }

    public SkillValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
