---
name: jenkins-pipeline-debug
description: Diagnose and fix a failing Jenkins Pipeline. Use for Jenkinsfile syntax or Groovy errors, missing credentials, offline or missing agents, container or Kubernetes agent failures, steps that hang, and when the user wants to test a Pipeline change before committing it. Uses searchBuildLog, getBuildLog, getReplayScripts and replayBuild. Needs build permission.
---

# Debugging a Pipeline

Find the first real error, decide which category it belongs to, then fix the cause. Start with the read-only part
of `jenkins-build-triage` (steps 1 to 3) so you know the build number and the first error line.

## 1. Classify the first error

Search with `searchBuildLog` (`useRegex` true, `contextLines` 5) and match what you see:

| Log shows | Likely cause | Check |
| --- | --- | --- |
| `WorkflowScript: <line>: ...`, `Expected a step`, `unexpected token` | Groovy or Declarative syntax error | The Jenkinsfile at that line |
| `No such DSL method` | The step comes from a plugin that is not installed, or is misspelled | Plugin name; ask an admin to install |
| `java.io.NotSerializableException` | A non-serializable object is held across a step in a CPS block | Move the code into a `@NonCPS` method or avoid keeping the object in a variable |
| `Could not find credentials entry with ID` | Wrong or missing credentials ID, or the job's folder cannot see it | The ID in the Jenkinsfile |
| `Waiting for next available executor`, `All nodes of label ... are offline` | No agent matches the label | `getStatus` for executors; label spelling |
| `Cannot run program`, `command not found`, `No such file or directory` | Tool missing on the agent or wrong working directory | Which agent ran the stage |
| `ImagePullBackOff`, `ErrImagePull`, `OOMKilled`, `Back-off` | Container or Kubernetes agent problem | Image name and resource limits in the pod template |
| `script returned exit code N` | A shell step failed; the cause is above it | Read the lines before it |
| `Timeout has been exceeded` | A `timeout` block or a hung step | The step that was last active |

Read the lines before the first match; later errors are often fallout.

## 2. Look at the script that ran

- `getReplayScripts` with `jobFullName` and optionally `buildNumber` returns `mainScript` and `loadedScripts`
  for a Pipeline build. This is the exact script that ran, including loaded library scripts.
- `getJobScm` and `getBuildScm` show which repository and revision hold the real Jenkinsfile.

## 3. Test a fix without committing

1. Edit the `mainScript` text (and `loadedScripts` if needed). Make the smallest change that addresses the cause.
2. Show the user the change as a diff and get a clear yes. `replayBuild` runs the job again.
3. `replayBuild` with `jobFullName`, `buildNumber`, `mainScript` and optionally `loadedScripts`.
   It returns a queue item; follow it as described in `jenkins-run-builds`.
4. If the replay passes, tell the user the fix works, and give them the final script to commit to the repository.
   A replay changes nothing in source control; the next normal build uses the committed Jenkinsfile.
5. If it fails differently, go back to step 1 with the new error. Stop after three replays and report what you learned.

## Rules
- Do not replay scripts that call deploy or release steps unless the user explicitly agrees to that side effect.
- Never print credentials or tokens you find in a log. Mask them in your answer.
- A replay is not a fix. Always end with the change the user must commit.
