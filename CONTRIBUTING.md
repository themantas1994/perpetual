# Contributing

## Set-up
- JDK 17. Gradle runs the build on it, so `java -version` should report 17 or Gradle must be pointed at one.
- Android SDK with platform 37.1 (`compileSdk`). Set `ANDROID_HOME`, or `sdk.dir` in `local.properties`, which is never committed.
- No Gradle install is needed: use `./gradlew`. The first run downloads the libraries listed in `gradle/libs.versions.toml`.

## Branches and commits
- `main` always works. Changes come by pull request with passing checks and one approval.
- Branches: `work/<assignment id>-short-name`, or `fix/<issue>-short-name`.
- Squash merge, then delete the branch.
- Commits: `type(area): summary`, in the present tense, at most 72 characters. The body says why.
- Types: `feat`, `fix`, `perf`, `balance`, `docs`, `test`, `chore`, `refactor`. Example: `feat(world): add river floods`.

## Before a pull request
1. Write the tests first and see them fail.
2. Run `./gradlew check`.
3. Run the tests that your change touches (see below).
4. Fill in the pull request template: what changed, the spec sections, the tests and their results, and every departure from the specification.
5. Give the pull request a `type` label and an `area` label (see [labels](.github/labels.yml)).

Never weaken a test value to make a test pass.

## Tests to run
| What | Command | Where it runs |
|---|---|---|
| Everything quick | `./gradlew check` | Here, and on every push and pull request |
| Simulation | `./gradlew :core:test` | Here, and in CI |
| App and command-line tools, unit tests | `./gradlew :app:testDebugUnitTest :tools:test` | Here, and in CI |
| Banned calls in `:core` | `scripts/check-banned-calls.sh` | In `check` |
| Phone or emulator tests | `./gradlew :app:connectedDebugAndroidTest` | On a connected phone or emulator, and in CI on API 29 and 36 for pull requests to `main` |

## Tech tree changes
- Use the *Tech tree* issue form. Give the node, its current rule, the proposed rule, a realistic historical reason and a source.
- Tick the box that says the change is not only to open a path.
- Never add a route or a prerequisite only to open a path. Some worlds never reach some nodes, and that is correct.

## Dependencies and licence
- Do not add a dependency without the maintainer's approval. The list is in [spec 9.3](docs/spec/09-android.md).
- Do not add a licence or a signing key. The owner has not chosen a licence yet, so the README says all rights reserved.

## Other people's work
Do not copy code or art from anywhere. Other projects may be read for how they are organised, nothing more.

## Reporting problems and ideas
- Bugs, features, balance problems and tech-tree proposals: use the issue forms.
- Security problems: see [SECURITY.md](SECURITY.md). Do not open a public issue for them.
- Conduct: everyone follows the [code of conduct](CODE_OF_CONDUCT.md).

## Where the rules come from
The full specification is in [docs/spec/](docs/spec/README.md). The repository rules are in [spec 14](docs/spec/14-repository.md); the programmer's guide is [docs/programmers-guide.md](docs/programmers-guide.md).
