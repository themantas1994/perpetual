# Programmer's guide

How the code fits together, and what is built. Stages 1 and 2, the world and its plants and animals, are joined and can be played. Of people and knowledge (stages 3 and 4) some parts are built and tested but not joined yet; the others are stubs that throw `NotImplementedError` and name the assignment that builds them. No screen offers what they are for.

## Modules

| Module | What it is | Built now |
|---|---|---|
| `core` | The simulation, in plain Kotlin on the JVM. No Android code | Everything of stages 1 and 2, the tech tree loader and parts of stage 3 (see below) |
| `app` | The Android app: one activity, Compose screens, OpenGL map, session | The session, saving, settings, log, map, and the screens of stages 1 and 2. Still a placeholder: `eventText` and `memoryText` return the kind's name (B15) |
| `tools` | Command-line runs on a computer | `speed`, `soak` and `treecheck`. `balance` prints that it is not built yet (C3) |
| `benchmark` | Speed tests on a real phone | `StartBenchmark`, `RandomBenchmark` and `TickBenchmark` (one tick of the first speed gate). Not run on a phone yet. The app's own speed test was: see [benchmarks](benchmarks/README.md) |
| `assets` | Game data and art, outside the code | `data/tech-tree.json`: 323 nodes and 241 actions, copied unchanged from the specification; `data/materials.json`: the 24 materials; `data/species.json`: 13 plants and 14 animals; `data/names.json`: the parts of names. `sprites/` holds only its README |

`core` is packed with `assets/data/*.json` as resources, so the app, the tests and `tools` read one copy. Read a file with `SimState::class.java.getResourceAsStream("/tech-tree.json")`.

## Packages in `core`

The package names follow [spec 13](spec/13-contracts.md). Each package folder under `core/src/main/kotlin/game/perpetual/core/` has a README stating its purpose; its sub-folders (for example `knowledge/discovery/`) are covered by that README.

| Package | Purpose | Status |
|---|---|---|
| `contracts` | Shared types and signatures. Only the overseer changes them | Built |
| `engine` | Tick loop, random numbers, snapshots, speed check | Built. `newSimulation` in `Systems.kt` lists the systems that run: `EnvironmentSystem` and `NatureSystem`, with `PaintHandler` and `NatureHandler`, so far. `growLife` there gives a new world its first five years |
| `world` | Land, water, air, fire, weather, generation, tags, painting | Built, except the marks that people leave on air and land (B4) |
| `save` | Save format and migrations | Built: format version 1 |
| `nature` | Plants and animals | Built |
| `humans` | Genes, names, needs, birth, death, disease, memory | Built, not joined (J3) |
| `behaviour` | Choosing, modes, settlements, violence | `violence/` built, not joined. The rest is stubs |
| `knowledge` | Tech tree, phenomena, discovery, teaching | `tree/` (the loader), `phenomena/` and `discovery/` built; the last two are not joined (J3). `transfer/` is stubs |
| `perpetual` | Souls and rebirth | Stub |
| `god` | Player commands | Stub |
| `inspect` | Descriptions for the inspector | Built for tiles; every other thing is "Gone" (B14) |

## Rules in `core`
- **Random numbers:** use the simulation's `Rng` streams from `createRng`. Do not use `kotlin.random`, `java.util.Random`, `Math.random` or clock reads. `scripts/check-banned-calls.sh` searches for them and runs in `check`; `scripts/test-check-banned-calls.sh` plants them and checks that the search finds them.
- **Android 10:** `core` compiles to Java 8 API (`-Xjdk-release=1.8`), because a Java 9 call failed on API 29. The tests may use Java 17.
- **Harm to people** goes through `Humans.hurt`, which keeps the cause.
- **Slots:** `Humans` and `Animals` keep one person or animal per slot. `add` gives a cleared slot. `remove` moves the last one into the gap, so a slot number is valid only until the next removal. Ids are never reused; `slotOf(id)` finds a slot.
- **`-1`** means "none" in every field that holds an id, a tile, an action, a purpose, a strain or a due date.
- **Settlement help** goes through `Settlement.raise` and takes effect from the next day.
- **Test state:** `SimState` makes empty arrays of the right size. `makeState` and `makeFullState` (in `core/src/testFixtures`) fill them for tests.

## Threads and saving
The design is in [spec 9.4](spec/09-android.md) (threads) and [9.7](spec/09-android.md) (save format).

`ThreadedSimSession` (`app/session`) runs `newSimulation` on the thread `sim`, which alone touches the world. It fills three snapshots in turn; the map and the screens read the newest. Screens send commands and ask questions with `query`. `SaveCodec` (`core/save`) turns a world into bytes on that thread, and the files are written on another. Leaving the app pauses, saves to the slot `auto` and waits for the disk.

## How the app is joined
`PerpetualApp` holds one `AppContainer`: settings, log, tech tree. `GameModel`, a `ViewModel`, holds the session, so a rotation keeps it. `AppScreens` has the ways between the screens. At its top are the lists of menu entries, tabs and settings that the present stage has something behind: a later stage adds to them. After the system has ended the process, the player begins at Home, which offers to continue.

**A new world** is made by `GeneratingWorldMaker`: `generateWorld` for the land, then `growLife` for five years of plants and animals. That takes seconds, so the New World screen shows the progress and can give it up. `newSimulation` gives the default species to a world that has none, which is how a save of stage 1 goes on.

A command that no handler takes makes `Simulation.apply` throw, and the session then stops the world. So a control may be shown only when its handler is in `newSimulation`.

## Tests

| Where | What | Run with |
|---|---|---|
| `core/src/test` | Unit and fixture tests; `integration/` runs stages 1 and 2 as the app does, and shows what each property of land, water and air changes | `./gradlew :core:test` |
| `core/src/testFixtures` | Helpers: `makeWorld`, `makeState`, `makeHuman`, `makeContext`, `fixtureTree`, `makeFullState`, `stateHash` | used by the tests |
| `app/src/test` | Unit tests on the computer | `./gradlew :app:testDebugUnitTest` |
| `app/src/androidTest` | Tests on a phone or emulator, JUnit 4 | `./gradlew :app:connectedDebugAndroidTest` |
| `app/src/sharedTest` | Fakes (`FakeSession`, `FakeSettings`) used by both | not run on its own |
| `tools/src/test` | Tests of the commands | `./gradlew :tools:test` |

Each instrumented test runs in its own process, with the orchestrator on. The app's files stay between tests, so a test must clean up what it creates. `ProcessDeathTest` shows how a test checks what survives a killed process, and `StageOneStoryTest` (T-UI-1) uses it. Fill a text field with `fill`, never with `performTextReplacement`: that one brings up the keyboard, which moves buttons away while the test taps them.

## Builds

| Build type | Use |
|---|---|
| `debug` | Working on the app |
| `speed` | Speed tests on a phone. The same as `release`, shrunk by R8, but not obfuscated, profileable and signed with this computer's debug key. Home has a speed test |
| `release` | The store build. Not signed; no signing keys are in the repository |

The debug key is made on each computer, so a debug APK from another computer does not install over this one.

## Continuous integration
- `.github/workflows/check.yml`: on every push and pull request. Banned calls, ktlint, build, unit tests, tech tree and lint.
- `.github/workflows/instrumented.yml`: on pull requests to `main`. Phone-side tests on emulators, API 29 and 36.
- `.github/workflows/nightly.yml`: every night and by hand. `tools` soak: 20 worlds of 500 years, and 10 larger ones of 200 years.

## Where to read next
- [Spec 13](spec/13-contracts.md): names and types. It wins where two parts disagree.
- [Spec 15](spec/15-build-plan.md): who builds what, and the review rules.
- [Spec 14](spec/14-repository.md): folders, names and this repository's documents.
- [Decisions](decisions/README.md): one file for each decision taken while building.
