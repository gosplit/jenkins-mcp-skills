# Drafts for jenkinsci/mcp-server-plugin

Not part of the plugin. Delete this folder before the hosting request if you prefer a clean repository.
Post as two issues: the first is a concrete bug report, the second is a discussion.

---

## Issue 1

**Title:** Resource handlers do not receive the caller on the stateless endpoint, and are not wrapped like tools

**Body:**

I am writing a plugin that publishes content through `McpServerExtension#getSyncResources()` and found two
problems when the content must only be readable by authorized users.

**1. The stateless endpoint drops the transport context for resources.**
`Endpoint#convertToStatelessResources` calls the session handler with a `null` exchange:

```java
new McpStatelessServerFeatures.SyncResourceSpecification(
        resource.resource(),
        (context, request) -> resource.readHandler().apply(null, request))
```

Tools do not have this problem: `secureStatelessTool` restores the caller from the context
(`McpToolWrapper.callWithCapturedAuth`). For resources the handler cannot learn who is calling, and
`Jenkins.getAuthentication2()` is anonymous on the thread that runs it.

Reproduction (JenkinsRule, `FullControlOnceLoggedInAuthorizationStrategy` with anonymous read off, user `alice`
with a Basic auth header):

1. Register a resource through `getSyncResources()` whose handler calls `Jenkins.get().checkPermission(Jenkins.READ)`.
2. `POST /mcp-server/stateless` with `{"jsonrpc":"2.0","id":1,"method":"resources/read","params":{"uri":"..."}}` as `alice`.

Result: `{"error":{"code":-32603,"message":"anonymous is missing the Overall/Read permission"}}`.
The same request works over `/mcp-server/mcp` because the session exchange carries the context.

**2. Resource handlers on the session endpoints are not wrapped.**
Annotation-backed tools check `Jenkins.READ` and run as the captured caller; resource handlers get neither.
An extension that does not add its own check appears to serve its resources to callers without Overall/Read,
because the root action is an `UnprotectedRootAction` and only the tool wrapper checks `Jenkins.READ`
(I have not tested an unchecked resource; my own handler checks explicitly).

**Proposal:** wrap resource handlers the way programmatic tools are wrapped (switch to the captured caller,
require `Jenkins.READ`), and pass the context to the handler on the stateless path. I am happy to send a PR
with tests (a `ProgrammaticToolAuthenticationTest` style test for resources).

---

## Issue 2

**Title:** Public way for extensions to get the caller, and dynamic resources (use case: Agent Skills)

**Body:**

I am building a plugin, `mcp-skills`, that serves [Agent Skills](https://agentskills.io/) (`SKILL.md`) from
directories on the controller through `McpServerExtension`.
Source: https://github.com/gosplit/jenkins-mcp-skills (to be hosted under jenkinsci).

Before I request hosting I would like your view on a few things.

**Where should this live?** Is a separate plugin the right home, or would you rather have something like this in
`mcp-server`? I will keep it separate unless you prefer otherwise.

**1. Getting the caller.** The transport context holds the caller under `Endpoint.AUTHENTICATION`, but `Endpoint`
is restricted, so `access-modifier-checker` rejects any use from another plugin. I have copied the string
`io.jenkins.plugins.mcp.server.Endpoint.authentication` into my code, which breaks silently if it changes.
Could you expose the key, or a small helper such as `static Authentication callerOf(McpTransportContext)`,
as a supported API?

**2. Resource list is built once.** `Endpoint#init` collects `getSyncResources()` once, so a resource added later
(for example a new file in a directory) is missing from `resources/list` until the plugin restarts. Content of
existing resources can be dynamic, but the set cannot. Two options:
- allow extensions to contribute `SyncResourceTemplateSpecification`s (`skill://{path}/SKILL.md`), or
- a way to ask the endpoint to rebuild its server when an extension's content changes.

**3. Roadmap.** Skills over MCP (SEP-2640, `io.modelcontextprotocol/skills`, `skills/list`, `skills/get`) needs
base protocol 2026-07-28, which the legacy `McpServer` in SDK 2.1.x does not support; it is in the new
`io.modelcontextprotocol.modern` server of SDK 2.2.0. Is moving to that server planned? If so I would adapt
`mcp-skills` to it and could contribute the `skills/*` handlers. If not, I will keep the tool-based approach.

Thank you for the plugin.
