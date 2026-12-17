---
name: jenkins-mcp-basics
description: Start here whenever you use the Jenkins MCP tools. Explains how to identify yourself with whoAmI, check controller health with getStatus, address jobs by full name, page through job lists, recover from permission errors, and which skill to read next (build triage, running builds, pipeline debugging, admin health).
---

# Jenkins MCP basics

These rules apply to every Jenkins MCP tool. Read this skill first, then the task skill that fits.

## 1. Orient yourself

1. Call `whoAmI`. It returns `fullName`, or `anonymous` when the connection is not authenticated.
   Anonymous callers usually cannot do anything useful; tell the user instead of retrying.
2. Call `getStatus` once per session when the task is about builds not starting or Jenkins being slow.
   Key fields: `Quiet Mode` (no new builds start), `Full Queue Size`, `Buildable Queue Size`,
   `Available executors (any label)`, `Active administrative monitors`, `Root URL Status`, `Healthy`.

## 2. Address jobs by full name

Every job tool takes `jobFullName`, the path from the Jenkins root with `/` between folders,
for example `team-a/payments/deploy`. A multibranch branch is the last segment, for example
`team-a/payments/main`. Do not pass a URL.

- List what exists with `getJobs`. Set `parentFullName` to the folder to look into; omit it for the root.
  It returns at most 10 jobs per call. Page with `skip` (0, 10, 20, ...) until a call returns fewer than `limit`.
- Find the jobs that build a repository with `findJobsWithScmUrl` (`scmUrl`, optionally `branch`).
- When the user names a job loosely, search with `getJobs` first and confirm the exact `fullName` with the user
  if several jobs match. Never guess a job name for an action that changes something.

## 3. Builds

- `buildNumber` is optional on most tools; leaving it out means the latest build.
  For a failure investigation, state the build number you looked at in your answer.
- A running build has `building: true` and no final `result`. Do not conclude anything about a build that is still running.

## 4. When a call fails

- Access denied or `NO_PERMISSION`: stop. Do not try other tools to get around it.
  Tell the user which action was refused and that their Jenkins account lacks the permission.
- Not found: check the spelling of `jobFullName` with `getJobs`, then check that the build number exists with `getBuild`.
- Never repeat a failing change-making call in a loop.

## 5. Tools that may be missing

Some tools exist only when the Jenkins plugin behind them is installed. If a tool named in a skill is not offered,
say so instead of trying to work around it:

| Tools | Needs the plugin |
| --- | --- |
| `getTestResults`, `getFlakyFailures` | `junit` |
| `createPipeline` | `workflow-job` and `workflow-cps` |
| `scanMultibranchPipeline` | `branch-api` |

## 6. Which skill next

| Task | Skill |
| --- | --- |
| Why did a build fail, what changed, which tests broke | `jenkins-build-triage` |
| Start, rebuild, replay, cancel a build | `jenkins-run-builds` |
| Fix a failing Pipeline or Jenkinsfile | `jenkins-pipeline-debug` |
| Controller health, system log, create jobs, scan multibranch | `jenkins-admin-health` |

The role in a skill's path says who it is for. Following a skill does not give you permissions your account lacks.

## 7. Ground rules

- Read before you change. Use read-only tools to understand the state, then propose the change.
- Ask the user to confirm before any tool that changes Jenkins: `triggerBuild`, `rebuildBuild`, `replayBuild`,
  `cancelBuild`, `updateBuild`, `createPipeline`, `scanMultibranchPipeline`. Say which job, which build and what will happen.
- Quote log lines and build URLs as evidence rather than paraphrasing from memory.
