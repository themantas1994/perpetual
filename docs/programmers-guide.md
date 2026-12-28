# Programmer's guide

How the code fits together, and what is built. Stage 1 (the world) is being made, and it is not finished: the app still shows only its name. Where this guide says *stub*, the code is a placeholder. Some stubs throw `NotImplementedError` and name the assignment that builds them (most of `core`); others are placeholders in `app` that do nothing or return a fixed value, and the guide says which.

## Modules

| Module | What it is | Built now |
|---|---|---|
| `core` | The simulation, in plain Kotlin on the JVM. No Android code | Shared types in `contracts/`; random numbers; the tick loop, snapshots and speed check in `engine/`; the world rules and resource index in `world/`. The rest is stubs (see below) |
| `app` | The Android app: one activity, Compose screens, OpenGL map, session | `MainActivity` shows the app's name. The map view with its camera, gestures and drawing is built (`map/`). Placeholders: `SimSession` and `SettingsStore` are interfaces with no implementation on main; `InspectorSheet` shows nothing; `eventText` and `memoryText` return the kind's name. `Settings` is a complete data class. No screens are built yet |
| `tools` | Command-line runs on a computer | `speed` is built: a stand-in run on the computer, reported as not measured on a phone. `soak`, `balance` and `treecheck` print that they are not built yet |
| `benchmark` | Speed tests on a real phone | `StartBenchmark` and `RandomBenchmark` examples. Nothing has been measured on a phone |
| `assets` | Game data and art, outside the code | `data/tech-tree.json`: 323 nodes and 241 actions, copied unchanged from the specification. `sprites/` holds only its README |

`core` is packed with `assets/data/*.json` as resources, so the app, the tests and `tools` read one copy. Read a file with `SimState::class.java.getResourceAsStream("/tech-tree.json")`.

## Packages in `core`

The package names follow [spec 13](spec/13-contracts.md). Each package folder under `core/src/main/kotlin/game/perpetual/core/` has a README stating its purpose; its sub-folders (for example `knowledge/discovery/`) are covered by that README.

| Package | Purpose | Status |
|---|---|---|
| `contracts` | Shared types and signatures. Only the overseer changes them | Built |
| `engine` | Tick loop, random numbers, snapshots, speed check | Built, except `newSimulation` (the list of systems), a stub until J1 |
| `world` | Land, water, air, fire, weather, generation, tags, painting | `rules/` and `tags/` built (air, fire, water, poison, warmth, growth, resources within reach). `generate/` and `paint/` are stubs |
| `save` | Save format and migrations | Stub (`SaveCodec`) |
| `nature` | Plants and animals | Stubs |
| `humans` | Genes, names, needs, birth, death, disease, memory | Stubs |
| `behaviour` | Choosing, modes, settlements, violence | Stubs |
| `knowledge` | Tech tree, phenomena, discovery, teaching | Stubs |
| `perpetual` | Souls and rebirth | Stub |
| `god` | Player commands | Stub |
| `inspect` | Descriptions for the inspector | Stub |

## Rules in `core`
- **Random numbers:** use the simulation's `Rng` streams from `createRng`. Do not use `kotlin.random`, `java.util.Random`, `Math.random` or clock reads. `scripts/check-banned-calls.sh` searches for them and runs in `check`; `scripts/test-check-banned-calls.sh` plants them and checks that the search finds them.
- **Android 10:** `core` compiles to Java 8 API (`-Xjdk-release=1.8`), because a Java 9 call failed on API 29. The tests may use Java 17.
- **Harm to people** goes through `Humans.hurt`, which keeps the cause.
- **Slots:** `Humans` and `Animals` keep one person or animal per slot. `add` gives a cleared slot. `remove` moves the last one into the gap, so a slot number is valid only until the next removal. Ids are never reused; `slotOf(id)` finds a slot.
- **`-1`** means "none" in every field that holds an id, a tile, an action, a purpose, a strain or a due date.
- **Settlement help** goes through `Settlement.raise` and takes effect from the next day.
- **Test state:** `SimState` makes empty arrays of the right size. `makeState` and `makeFullState` (in `core/src/testFixtures`) fill them for tests.

## Threads and saving
The design is in [spec 9.4](spec/09-android.md) (threads) and [9.7](spec/09-android.md) (save format). In `core`, the simulation (`Simulation`) and the snapshot painter exist. The app's side is not built: the session that runs the simulation on its own thread, the three snapshot buffers and the save files are still to come. `SaveCodec` is a stub.

## Tests

| Where | What | Run with |
|---|---|---|
| `core/src/test` | Unit and fixture tests | `./gradlew :core:test` |
| `core/src/testFixtures` | Helpers: `makeWorld`, `makeState`, `makeHuman`, `makeContext`, `fixtureTree`, `makeFullState`, `stateHash` | used by the tests |
| `app/src/test` | Unit tests on the computer | `./gradlew :app:testDebugUnitTest` |
| `app/src/androidTest` | Tests on a phone or emulator, JUnit 4 | `./gradlew :app:connectedDebugAndroidTest` |
| `app/src/sharedTest` | Fakes (`FakeSession`, `FakeSettings`) used by both | not run on its own |
| `tools/src/test` | Tests of the command-line entry point and the speed command | `./gradlew :tools:test` |

Each instrumented test runs in its own process, with the orchestrator on. The app's files stay between tests, so a test must clean up what it creates. `ProcessDeathTest` shows how a test checks what survives a killed process.

## Builds

| Build type | Use |
|---|---|
| `debug` | Working on the app |
| `speed` | Speed tests on a phone. The same as `release`, shrunk by R8, but profileable and signed with this computer's debug key |
| `release` | The store build. Not signed; no signing keys are in the repository |

The debug key is made on each computer, so a debug APK from another computer does not install over this one.

## Continuous integration
- `.github/workflows/check.yml`: on every push and pull request. Banned calls, ktlint, build, unit tests and lint. The tech-tree check is not there yet; it comes with B9.
- `.github/workflows/instrumented.yml`: on pull requests to `main`. Phone-side tests on emulators, API 29 and 36.
- `.github/workflows/nightly.yml`: manual only (`workflow_dispatch`). It runs `tools` soak, which is not built yet. It has no schedule until J1.

## Where to read next
- [Spec 13](spec/13-contracts.md): names and types. It wins where two parts disagree.
- [Spec 15](spec/15-build-plan.md): who builds what, and the review rules.
- [Spec 14](spec/14-repository.md): folders, names and this repository's documents.
- [Decisions](decisions/README.md): one file for each decision taken while building.
