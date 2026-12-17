package io.jenkins.plugins.mcp.skills;

import edu.umd.cs.findbugs.annotations.CheckForNull;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.security.Permission;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import jenkins.model.GlobalConfiguration;
import jenkins.model.GlobalConfigurationCategory;
import jenkins.model.Jenkins;
import net.sf.json.JSONObject;
import org.jenkinsci.Symbol;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.StaplerRequest2;

/** Administrator-managed list of skill directories, editable on the System page and through JCasC ({@code mcpSkills}). */
@Extension
@Symbol("mcpSkills")
public class McpSkillsGlobalConfiguration extends GlobalConfiguration {

    private volatile List<SkillDirectory> directories = new ArrayList<>();

    public McpSkillsGlobalConfiguration() {
        load();
    }

    @NonNull
    public static McpSkillsGlobalConfiguration get() {
        return GlobalConfiguration.all().getInstance(McpSkillsGlobalConfiguration.class);
    }

    @NonNull
    @Override
    public GlobalConfigurationCategory getCategory() {
        return GlobalConfigurationCategory.get(GlobalConfigurationCategory.Unclassified.class);
    }

    @Override
    public Permission getRequiredGlobalConfigPagePermission() {
        return Jenkins.ADMINISTER;
    }

    /** An immutable snapshot of the configured skill directories, in precedence order. */
    @NonNull
    public List<SkillDirectory> getDirectories() {
        return Collections.unmodifiableList(directories);
    }

    /**
     * Replaces the skill directories.
     *
     * @throws SkillValidationException if two entries share a path
     */
    @DataBoundSetter
    public void setDirectories(@CheckForNull List<SkillDirectory> directories) {
        // ArrayList, not List.copyOf: XStream cannot serialize the JDK immutable collections.
        List<SkillDirectory> copy = directories == null ? new ArrayList<>() : new ArrayList<>(directories);
        if (new HashSet<>(copy).size() != copy.size()) {
            throw new SkillValidationException("Duplicate skill directory.");
        }
        this.directories = copy;
        save();
    }

    @NonNull
    List<DirectorySkillSource> getSources() {
        return getDirectories().stream()
                .map(directory -> new DirectorySkillSource(directory.toPath()))
                .toList();
    }

    @Override
    public boolean configure(StaplerRequest2 req, JSONObject json) throws FormException {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        // Rebuild from the submitted form so deleted entries disappear; restore on invalid input.
        List<SkillDirectory> previous = this.directories;
        this.directories = new ArrayList<>();
        try {
            req.bindJSON(this, json);
        } catch (SkillValidationException e) {
            this.directories = previous;
            throw new FormException("MCP Skills: " + e.getMessage(), "directories");
        }
        save();
        return true;
    }
}