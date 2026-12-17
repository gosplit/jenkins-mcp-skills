---
name: jenkins-run-builds
description: Start, rebuild, replay, cancel and annotate Jenkins builds through MCP. Use when the user asks to run a job, run it with parameters, re-run a failed build, stop a running build or queued item, wait for a triggered build to start and finish, or label a build. Uses triggerBuild, getQueueItem, getBuild, rebuildBuild, cancelBuild and updateBuild. Needs build permission.
---

# Running builds

These tools change Jenkins. Before calling any of them, tell the user the job, the parameters and the expected
effect, and get a clear yes. Then call exactly once.

## Start a build

1. Check the job first: `getJob` with `jobFullName`. Confirm `buildable` is true.
   If `inQueue` is true, tell the user a build is already waiting; ask whether to add another.
2. If the job takes parameters, ask the user for the values. Do not invent values.
3. `triggerBuild` with `jobFullName` and, if needed, `parameters` as an object, for example
   `{"BRANCH": "main", "DRY_RUN": true}`.
4. The call returns a queue item, not a build. A build number exists only after the item leaves the queue.

## Wait for it

1. Poll `getQueueItem` with the item `id` every few seconds. While it waits, `why` explains the delay
   (for example no executor or a blocked label). When the item has started a build, its `executable` holds the build `number`.
2. Then poll `getBuild` with that `buildNumber` until `building` is false and read `result`.
3. Poll no more than about once every 10 seconds and give up after a time the user agrees to.
   If the item sits in the queue for long, run `getStatus` and look at `Quiet Mode`, `Buildable Queue Size`
   and `Available executors (any label)`.
4. When it finishes with anything other than `SUCCESS`, continue with `jenkins-build-triage`.

## Rebuild or replay

- `rebuildBuild` runs the build again with the same parameters and the same trigger causes, like the Rebuild button.
  Use it for a flaky or environmental failure. Omitting `buildNumber` rebuilds the last build.
- `replayBuild` re-runs a Pipeline with a modified script; use `jenkins-pipeline-debug` for that.

## Cancel

`cancelBuild` has two forms:
- A running build: `jobFullName` and `buildNumber`.
- A queued item: `queueId` only.

Results: `STOP_REQUESTED` (asked to stop; it may take time, so check `getBuild` and call again if still building),
`CANCELLED` (removed from the queue), `NOT_RUNNING` (already finished), `NOT_FOUND`, `NO_PERMISSION`, `NOT_SUPPORTED`.
Only cancel what the user named. Never cancel several builds to "clean up".

## Annotate

`updateBuild` sets `displayName` and/or `description` of a build. Use it when the user asks to label a build,
for example with a ticket number. Leave a field out to keep it.

## Rules
- One change-making call per user confirmation. Do not loop or retry a failed trigger.
- If `triggerBuild` or `cancelBuild` is refused, report it. Do not look for another way around the permission.
- Report the final state with the build `url`.
