# Contributing

## Set-up
JDK 17 and Android SDK 37. The build files are created by the first build task.

## Branches and commits
- `main` always works. Changes come by pull request with passing checks and one approval.
- Branches: `work/<assignment id>-short-name`, or `fix/<issue>-short-name`. Squash merge, then delete the branch.
- Commits: `type(area): summary`, present tense, at most 72 characters. Types: feat, fix, perf, balance, docs, test, chore, refactor.

## Before a pull request
Run `./gradlew check`. List the tests and any departure from the specification.

## Tech tree changes
Give a realistic historical reason and a source. Never add a route or prerequisite only to open a path.

## Other people's work
Do not copy code or art. Other projects are used for how they are organised, nothing else.
