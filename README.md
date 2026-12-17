# MCP Skills Plugin

Serves [Agent Skills](https://agentskills.io/) (`SKILL.md` files) to AI agents through the Jenkins
[MCP Server plugin](https://plugins.jenkins.io/mcp-server/), on the same endpoint as the Jenkins tools.
Skills tell an agent how to work with your Jenkins: how to triage a failed build, which job to run, what to
ask before changing anything.

Skills live in directories on the Jenkins controller, so you can manage them like code: keep them in Git and
let your deployment process, a volume mount or a git-sync sidecar put them on disk. The plugin picks up
changes without restarting Jenkins.

## Requirements

- Jenkins 2.541.3 or newer
- [MCP Server plugin](https://plugins.jenkins.io/mcp-server/) 0.245 or newer

## How agents see your skills

| Where | Name | Notes |
| --- | --- | --- |
| Tool | `list_jenkins_skills` | Path, name, description and URI of every skill |
| Tool | `read_jenkins_skill` | The complete `SKILL.md` for a path |
| Resource | `skill://<path>/SKILL.md` | `text/markdown` |

Use the tools if you can: they always reflect the current directory contents.
See [Known limitations](#known-limitations) for why resources are secondary.

## Skill directories

A skill directory is an absolute path, or a path relative to `JENKINS_HOME`: `skills` means
`$JENKINS_HOME/skills` (for example `C:\ProgramData\Jenkins\.jenkins\skills` on Windows). A relative path is resolved
on every read, so one configuration works on every controller. Environment variables such as `${JENKINS_HOME}`
are not expanded; JCasC would replace them before the plugin sees them.

Every subdirectory that contains a `SKILL.md` is a skill. The directory path relative to the configured
root is the skill path, and the last segment is the skill name:

```
/var/jenkins_home/skills/
  jenkins-mcp-basics/SKILL.md            -> skill://jenkins-mcp-basics/SKILL.md
  viewer/jenkins-build-triage/SKILL.md   -> skill://viewer/jenkins-build-triage/SKILL.md
  admin/jenkins-admin-health/SKILL.md    -> skill://admin/jenkins-admin-health/SKILL.md
```

Each `SKILL.md` starts with YAML frontmatter and follows the Agent Skills format:

```markdown
---
name: jenkins-build-triage
description: Read-only investigation of a Jenkins build. Use when asked why a build failed.
---
# Instructions for the agent
...
```

Rules, checked on every read:

- `name` and `description` are required. `description` has at most 1024 characters.
- `name` must equal the last path segment, and use lowercase letters, digits and single hyphens (at most 64 characters).
- Earlier path segments are free: lowercase letters, digits, `.`, `_` and `-`.
- A `SKILL.md` directly in the root of a skill directory is ignored. Symbolic links are never followed.
- A file larger than 1 MiB, invalid UTF-8, or an invalid skill is skipped with a warning in the Jenkins log, so one
  bad skill does not hide the rest.
- Only `SKILL.md` is served. Supporting files such as `references/` are not served yet.
- If two directories contain the same path, the directory listed first wins.

## Who can see what

Every caller with Overall/Read sees every skill. Use the directory structure (for example `viewer/`, `engineer/`,
`admin/`) and clear descriptions so agents pick the right skill.

Skills guide an agent; they do not grant access. What an agent can do is decided by the Jenkins permissions of
the account behind its API token. Do not put secrets or confidential procedures in a skill.

## Configuration

Manage Jenkins, then System, section **MCP Skills**, or JCasC:

```yaml
unclassified:
  mcpSkills:
    directories:
      - path: "skills"   # relative to JENKINS_HOME
```

Changing the configuration needs Overall/Administer.

## Example skills

[`examples/skills`](examples/skills) contains five skills written for the Jenkins MCP tools, organized by role
(viewer, engineer, admin). They are tested against the real MCP Server plugin. See its
[README](examples/skills/README.md).

## Known limitations

- **The MCP Server plugin builds its resource list once, at startup.** A skill added later is available through
  the tools immediately, but appears in `resources/list` only after the MCP Server plugin restarts. Changes to the
  text of a listed skill are visible at once.
- **Older clients (before MCP 2026-07-28) cannot read resources on the stateless endpoint (`/mcp-server/stateless`)**:
  the read is denied for everyone, because the MCP Server plugin does not pass the caller to resource handlers on that
  path. Clients using MCP 2026-07-28 can read resources on both endpoints, and the tools work everywhere.
- With MCP 2026-07-28 clients, a denied resource read is reported as "Internal error" rather than a permission error.
- `read_jenkins_skill` returns the text inside the MCP Server plugin's standard result envelope
  (`{"status": ..., "result": ...}`).
- Skills over MCP (SEP-2640) methods `skills/list` and `skills/get` are not implemented yet. The MCP Server plugin
  supports MCP 2026-07-28 since 0.245, but does not yet let extensions add their own methods.

## Building

```
mvn verify
```

Requires JDK 17 or newer and Maven 3.9.

## License

[MIT](LICENSE)
