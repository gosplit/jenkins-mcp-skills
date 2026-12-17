# Hosting request draft

Not part of the plugin. Fill in the open items and delete this file afterwards.

Request page: https://www.jenkins.io/doc/developer/publishing/requesting-hosting/ (button "Open Hosting request").

| Field | Value |
| --- | --- |
| Repository URL | https://github.com/gosplit/jenkins-mcp-skills |
| Proposed new repository name | `mcp-skills-plugin` |
| Plugin ID (artifactId) | `mcp-skills` |
| Plugin name | MCP Skills |
| GitHub user(s) to get write access | `gosplit` |
| Jenkins account (accounts.jenkins.io) for upload permission | **TODO: your username** |
| License | MIT (`LICENSE` in the repository and in `pom.xml`) |

**Description**

Serves Agent Skills (`SKILL.md`) from directories on the controller to AI agents through the MCP Server plugin,
with JCasC support. Depends on `mcp-server`.

**Checklist before sending**

- [ ] Repository is public and has `LICENSE`, `README.md`, `Jenkinsfile`, `.mvn/` (incrementals), `.github/workflows/cd.yaml`
- [ ] `mvn verify` passes (spotbugs, tests)
- [ ] Questions to the `mcp-server` maintainers posted (see `upstream-issues-draft.md`); link the issue here
- [ ] Jenkins security scan workflow enabled
- [ ] Decide whether to keep the `docs/*-draft.md` files in the published repository (recommended: delete)

**After approval**

1. The repository is forked into `jenkinsci`; delete your original and re-fork if you want to keep working on it.
2. A pull request to `jenkins-infra/repository-permissions-updater` adds upload permissions for your account. Merge it.
3. Add the `MAVEN_USERNAME` / `MAVEN_TOKEN` repository secrets as described in
   https://www.jenkins.io/doc/developer/publishing/releasing-cd/ and run the `cd` workflow.
