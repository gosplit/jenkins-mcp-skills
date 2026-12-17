package io.jenkins.plugins.mcp.skills;

import hudson.Extension;
import hudson.model.AbstractDescribableImpl;
import hudson.model.Descriptor;
import hudson.util.FormValidation;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import jenkins.model.Jenkins;
import org.jenkinsci.Symbol;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.QueryParameter;

/**
 * A directory on the Jenkins controller that contains skills, one subdirectory per skill with a
 * {@code SKILL.md} inside. Intended to be filled by a deployment process, for example a git-sync sidecar
 * or a volume mount.
 *
 * <p>A relative path is resolved against {@code JENKINS_HOME} each time skills are loaded, so the same
 * configuration works on every controller and survives moving {@code JENKINS_HOME}.
 */
public class SkillDirectory extends AbstractDescribableImpl<SkillDirectory> {

    private final String path;

    /** @throws SkillValidationException if {@code path} is empty or not a valid file system path */
    @DataBoundConstructor
    public SkillDirectory(String path) {
        this.path = validate(path == null ? null : path.strip());
    }

    private static String validate(String path) {
        if (path == null || path.isEmpty()) {
            throw new SkillValidationException("Directory path must not be empty.");
        }
        try {
            Paths.get(path);
        } catch (InvalidPathException e) {
            throw new SkillValidationException("Invalid directory path: " + path, e);
        }
        return path;
    }

    /** The path as configured: absolute, or relative to {@code JENKINS_HOME}. */
    public String getPath() {
        return path;
    }

    /** The directory to read, with a relative path resolved against {@code JENKINS_HOME}. */
    Path toPath() {
        return resolve(path);
    }

    static Path resolve(String path) {
        Path p = Paths.get(path);
        if (!p.isAbsolute()) {
            p = Jenkins.get().getRootDir().toPath().resolve(p);
        }
        return p.normalize();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SkillDirectory other && path.equals(other.path);
    }

    @Override
    public int hashCode() {
        return Objects.hash(path);
    }

    @Extension
    @Symbol("skillDirectory")
    public static class DescriptorImpl extends Descriptor<SkillDirectory> {

        @Override
        public String getDisplayName() {
            return "MCP Skill Directory";
        }

        public FormValidation doCheckPath(@QueryParameter String value) {
            // Reveals whether a path exists on the controller, so administrators only.
            Jenkins.get().checkPermission(Jenkins.ADMINISTER);
            String path = value == null ? null : value.strip();
            if (path == null || path.isEmpty()) {
                // A newly added row is validated before the administrator types; saving still rejects it.
                return FormValidation.ok();
            }
            try {
                validate(path);
            } catch (SkillValidationException e) {
                return FormValidation.error(e.getMessage());
            }
            Path resolved = resolve(path);
            boolean relative = !Paths.get(path).isAbsolute();
            if (!Files.isDirectory(resolved)) {
                return FormValidation.warning("Directory " + resolved + " does not exist on the Jenkins controller.");
            }
            return relative ? FormValidation.ok("Resolves to " + resolved) : FormValidation.ok();
        }
    }
}
