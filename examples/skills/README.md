# Example skills for the Jenkins MCP tools

Five skills, organized by role. Copy the directory to your controller and add it under **MCP Skills**.
Every caller sees every skill; the role in the path tells the agent which skill fits the task.

| Path | Role | For |
| --- | --- | --- |
| `jenkins-mcp-basics` | everyone | Orientation: `whoAmI`, `getStatus`, job names, paging, errors, which skill to read next |
| `viewer/jenkins-build-triage` | viewer | Read-only investigation of failed builds, logs, tests, changes |
| `engineer/jenkins-run-builds` | engineer (build permission) | Trigger, wait for, rebuild, cancel and label builds |
| `engineer/jenkins-pipeline-debug` | engineer (build permission) | Diagnose Pipeline failures, test a fix with replay |
| `admin/jenkins-admin-health` | administrator | Controller health, system log, create jobs, scan multibranch |

## Why roles

The role split only organizes the instructions. It does not grant or limit access:
Jenkins permissions on the account behind the agent's token do that. The skills for roles with write access
tell the agent to ask the user before every change.

## Tested against the real tools

`ExampleSkillsTest` starts Jenkins with the MCP Server plugin and checks that:

- every tool, parameter, result field and status named in these skills exists in the plugin, or appears in a real response;
- the queue flow (`triggerBuild`, then `getQueueItem`, then `getBuild`) matches what is documented;
- the viewer skills mention no tool that changes Jenkins.

Some tools exist only when a Jenkins plugin is installed: `getTestResults` and `getFlakyFailures` need `junit`,
`createPipeline` needs `workflow-job` and `workflow-cps`, `scanMultibranchPipeline` needs `branch-api`.
The basics skill tells the agent about this.

## Sources

Written for this plugin from the tool descriptions and source of the
[MCP Server plugin](https://github.com/jenkinsci/mcp-server-plugin). The error patterns in the pipeline-debug skill
are common Jenkins messages; adapt them to your environment.
