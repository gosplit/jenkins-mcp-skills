# Drafts for jenkinsci/mcp-server-plugin

Not part of the plugin. Post at https://github.com/jenkinsci/mcp-server-plugin/issues as two separate issues,
the bug first. Copy only the text under **Body**. Delete this file before the hosting request.

---

## Issue 1 (bug)

**Title:** Resource handlers run as anonymous on the stateless endpoint

**Body:**

`Endpoint#convertToStatelessResources` calls the resource handler with a `null` exchange, so the handler cannot
see the caller, and `Jenkins.getAuthentication2()` is anonymous on that thread:

```java
(context, request) -> resource.readHandler().apply(null, request)
```

Tools do not have this problem because `secureStatelessTool` restores the caller from the context.

**To reproduce:** security on, anonymous read off. Register a resource whose handler calls
`Jenkins.get().checkPermission(Jenkins.READ)`, then send `resources/read` to `/mcp-server/stateless` with Basic auth
for a user who has Overall/Read.

**Result:** `anonymous is missing the Overall/Read permission`. The same request works on `/mcp-server/mcp`.

**Suggestion:** wrap resource handlers like programmatic tools (run as the captured caller, require
`Jenkins.READ`) on every endpoint. I can send a PR with tests.

---

## Issue 2 (question)

**Title:** Extension serving Agent Skills: separate plugin, and a public API for the caller?

**Body:**

I built [mcp-skills](https://github.com/gosplit/jenkins-mcp-skills), an `McpServerExtension` that serves Agent
Skills (`SKILL.md`) from directories on the controller as tools and `skill://` resources. Before requesting
hosting, two questions:

1. **Separate plugin, or part of `mcp-server`?** I will keep it separate unless you prefer otherwise.
2. **Getting the caller.** The caller is in the transport context under `Endpoint.AUTHENTICATION`, but `Endpoint`
   is restricted, so I copied the key string. Could the key, or a helper such as
   `Authentication callerOf(McpTransportContext)`, become a supported API?

Smaller points, happy to open separate issues if useful:

- `getSyncResources()` is collected once at startup, so resources added later appear only after a restart.
  Allowing resource templates from extensions would fix this.
- Is moving to the SDK 2.2 `modern` server planned? It would allow the Skills extension (SEP-2640,
  `skills/list`, `skills/get`), which I could then contribute.
