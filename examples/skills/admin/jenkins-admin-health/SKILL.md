---
name: jenkins-admin-health
description: Administer a Jenkins controller through MCP. Use when builds are not starting or are slow, to read the controller's health and system log, check administrative monitors, list log recorders, create a Pipeline job, or trigger a multibranch or organization folder scan. Uses getStatus, getSystemLog, getLogRecorders, createPipeline and scanMultibranchPipeline. Needs administrator or system read access.
---

# Controller health and administration

Use this for questions about Jenkins itself rather than a single build.

## 1. Health check

`getStatus` answers most "is Jenkins OK" questions. Read these fields:

| Field | Meaning |
| --- | --- |
| `Quiet Mode` (and `Quiet Mode reason`) | When true, no new builds start. Say so first. |
| `Full Queue Size`, `Buildable Queue Size` | Items waiting, and how many could run now. Many buildable items with no executors means a capacity problem. |
| `Available executors (any label)` | Free executors on online agents. 0 with a buildable queue explains slow builds. |
| `Defined clouds that can provide agents (any label)` | Clouds that can start agents on demand. Shown only with system read access. |
| `Active administrative monitors` | Problems Jenkins itself is reporting, such as old data or a failed plugin. List every one. |
| `Root URL Status` | If it is not `OK`, links and some tools will not work. Tell the user to set the Jenkins URL. |
| `Healthy` | False when a registered health check fails. |

## 2. System log

These tools need the Overall/SystemRead permission. If refused, say that and stop.

- `getLogRecorders` lists the configured log recorders.
- `getSystemLog` returns the newest entries first. Parameters: `limit` (default 50), `level` (for example `SEVERE`
  or `WARNING`: the minimum level to include) and `recorder` (a name from `getLogRecorders`).
  Each entry has `timestamp`, `level`, `logger`, `message` and `exception`.
- Start with `level` `SEVERE`, then `WARNING`. Group repeated messages by `logger` rather than listing all of them.
- Entries can contain internal paths and host names. Share only what the user needs.

## 3. Create a Pipeline job

`createPipeline` with `jobName` (a name or full path) and `pipelineScript` (Declarative or Scripted).

1. Check the name is free: `getJob` with the same `jobFullName` must report not found.
2. Show the user the full script and the job name. Get a clear yes.
3. Call `createPipeline` once. Then `getJob` to confirm it exists and `buildable` is true.
Do not create a job to work around a missing permission or to run arbitrary code on the controller.

## 4. Scan a multibranch pipeline

`scanMultibranchPipeline` with `jobFullName` of a Multibranch Pipeline or Organization Folder. It starts
branch indexing, like Scan Now in the UI, to discover new branches and pull requests.
Confirm with the user first; a scan can start many builds.
Afterwards use `getJobs` with `parentFullName` set to that folder to see the new branches.

## Rules
- These tools can affect every team. State what will change and for whom before acting.
- Never change anything on the basis of one log line; confirm with a second source such as `getStatus`.
