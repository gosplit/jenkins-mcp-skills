---
name: jenkins-build-triage
description: Read-only investigation of a Jenkins build. Use when asked why a build or pipeline failed, whether a job is healthy, what changed between builds, which tests failed or are flaky, or to summarize the latest results. Uses getJob, getBuild, getBuildLog, searchBuildLog, getTestResults, getFlakyFailures and the SCM tools. Needs only read access.
---

# Jenkins build triage (read-only)

Goal: find out what failed, where, and since when, using as little output as possible.
This skill never changes Jenkins. If the answer requires a change, hand over to `jenkins-run-builds`
or `jenkins-pipeline-debug` and ask the user first.

## Steps

### 1. Identify the build
- `getJob` with `jobFullName`: `buildable`, `inQueue`, `lastBuild`, `lastCompletedBuild`, `healthReport`.
- `getBuild` with `jobFullName` and optionally `buildNumber`: `result` (`SUCCESS`, `FAILURE`, `UNSTABLE`, `ABORTED`),
  `building`, `timestamp`, `duration`, `url`.
- If `building` is true, say so and stop; a result does not exist yet. You may read the log so far.

### 2. Read the end of the log first
CI logs usually show the failure at the end.
- `getBuildLog` with only `jobFullName` (and `buildNumber`) returns the last 100 lines.
  The response has `lines`, `hasMoreContent`, `startLine`, `endLine`, `totalLines` and `nextCursor`.
- To read earlier or more: pass a negative `limit` for lines from the end, or `skip` and `limit` to read a range
  (a negative `skip` counts from the end, `-1` is the last line).
- To continue reading in order, pass the returned `nextCursor` as `cursor`. A cursor only works for the
  same job and build it was issued for. If `nextCursor` is set but `hasMoreContent` is false, the build is still
  writing; call again later with the same cursor.
- Do not download a whole large log. Prefer searching.

### 3. Search for the cause
`searchBuildLog` with `pattern`. Useful options: `useRegex`, `ignoreCase`, `maxMatches` (default 100) and
`contextLines` (lines shown around each match). The response lists `matches` with `matchedLineNumber`,
`matchedLine` and `contextLines`, plus `matchCount` and `hasMoreMatches`.

Start with patterns such as `ERROR`, `Exception`, `FAILED`, `Finished: FAILURE`, `script returned exit code`.
Use `contextLines` of 5 to 10 around the first real error. The first error is usually the cause; later ones are often fallout.

### 4. Tests
- `getTestResults` returns a compact summary by default: `totalCount`, `failCount`, `skipCount`, `passCount` and one
  entry per failing test with its message and how many builds it has been failing.
- Ask for full stack traces only for a test you already care about: `onlyFailingTests` set to true. That output can be large.
- `getFlakyFailures` lists tests that failed and then passed on retry. Report them separately; they are noise to
  fix, not the reason the build failed.

### 5. What changed
- `getBuildChangeSets` lists the commits that went into the build.
- `getBuildScm` shows the repository and revision that were built; `getJobScm` shows the configured repository.
- To compare, run steps 1 and 4 for the last successful build and the failing one, then read the change sets of the
  failing build.

## Answer format
Give the user:
1. Job, build number and `result`, with the build `url`.
2. The most likely cause in one sentence, with the quoted log line and its line number.
3. Evidence from tests or change sets, if relevant.
4. A suggested next step. Say clearly when you are not sure.

## Do not
- Do not call tools that change anything. This role may not have permission, and the user asked only for an investigation.
- Do not guess a cause from the job name or from a build you did not read.
