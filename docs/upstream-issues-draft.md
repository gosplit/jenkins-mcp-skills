# Drafts for jenkinsci/mcp-server-plugin

Not part of the plugin. Post at https://github.com/jenkinsci/mcp-server-plugin/issues as two separate issues,
the bug first. Copy only the text under **Body**. Delete this file before the hosting request.

Checked against mcp-server 0.245.v64e23a_245de3 (after #340). Related but different: #208 (tools run as
anonymous) and #227 (filter order, fixed by #270).

---

## Issue 1 (bug)

**Title:** Older clients on /mcp-server/stateless: resource handlers run as anonymous

**Body:**

On `/mcp-server/stateless`, clients that do not send `MCP-Protocol-Version: 2026-07-28` reach resource handlers
through `Endpoint#convertToStatelessResources`, which passes a `null` exchange:

```java
(context, request) -> resource.readHandler().apply(null, request)
```

The handler cannot see the caller, and `Jenkins.getAuthentication2()` is anonymous on that thread. Tools are not
affected because `secureStatelessTool` restores the caller.

**To reproduce (0.245):** security on, anonymous read off. Register a resource whose handler calls
`Jenkins.get().checkPermission(Jenkins.READ)`. Send `resources/read` to `/mcp-server/stateless` without an
`MCP-Protocol-Version` header, with Basic auth for a user who has Overall/Read.

**Result:** `anonymous is missing the Overall/Read permission`.
The same read works on `/mcp-server/mcp`, and with a 2026-07-28 client on both endpoints.

**Suggestion:** pass the context through on this path (or wrap resource handlers like programmatic tools).
I can send a PR with a test.

---

## Issue 2 (question)

**Title:** Extension serving Agent Skills: separate plugin, and room for SEP-2640 methods?

**Body:**

I built [mcp-skills](https://github.com/gosplit/jenkins-mcp-skills), an `McpServerExtension` that serves Agent
Skills (`SKILL.md`) from directories on the controller as two tools and `skill://` resources. Thanks for #340;
`ToolPermissions.authenticationOf` and 2026-07-28 support already solved two of my problems. Two questions before
I request hosting:

1. **Separate plugin, or part of `mcp-server`?** I will keep it separate unless you prefer otherwise.
2. **SEP-2640.** The Skills extension (`io.modelcontextprotocol/skills`) needs a capability entry and the
   `skills/list` and `skills/get` methods on the 2026-07-28 server. Would you accept an extension point that lets
   `McpServerExtension`s add a `McpFeature` to `ModernMcpServer`? I could send a PR.

One smaller point: `getSyncResources()` is collected once at startup, so resources added later appear only after a
restart. Is that intended, or would resource templates from extensions be welcome?
