# 15. Build plan

Replaces `[the browser build plan](../archive/build-plan-browser.md)` (browser version). Oversight rules are kept from it.

## 15.1 People and models
Only these models are used. No Fable.

| Model | Used for |
|---|---|
| Opus 5.6 | Cross-module and design-heavy work; second review when a trigger applies |
| Sonnet 5.6 | Overseer, reviewer, well-specified modules |
| Haiku 5.5 | Small, tightly specified work |

**Overseer: Sonnet 5.6, effort `high`.** The main session. It starts workers, sends each delivery to a **fresh Sonnet 5.6 reviewer** at the effort below, gives the verdict, merges, and runs stage checks. It writes no module code. At most 5 workers at once.

## 15.2 Assignments
| ID | Assignment | Worker | Effort | Review effort | Needs |
|---|---|---|---|---|---|
| **Wave 0, alone** | | | | | |
| W0 | Project, contracts, fixtures, CI | Opus 5.6 | xhigh | max | |
| **Wave 1, parallel: stage 1** | | | | | |
| A1 | Engine and randomness, stand-in speed test | Sonnet 5.6 | high | high | W0 |
| A2 | Save format | Sonnet 5.6 | high | high | W0 |
| A3 | World rules, tags, distance fields | Sonnet 5.6 | high | high | W0 |
| A4 | World generation and painting | Sonnet 5.6 | medium | high | W0 |
| A5 | Map drawing and gestures | Opus 5.6 | high | xhigh | W0 |
| A6 | Session, lifecycle, heat, settings, logging | Sonnet 5.6 | high | high | W0 |
| A7 | Home, New World, World, World laws, Paint screens | Sonnet 5.6 | medium | high | W0 |
| A8 | Repository documents, templates, labels | Haiku 5.5 | high | high | W0 |
| A9 | Tile inspector | Sonnet 5.6 | medium | high | W0, A3 |
| **J1, alone** | Join stage 1 | Opus 5.6 | high | xhigh | A1–A7, A9 |
| **Wave 2, parallel: stages 2 to 4** | | | | | |
| B1 | Plants and animals | Opus 5.6 | high | xhigh | W0 |
| B2 | Choosing, movement, settlements | Opus 5.6 | xhigh | max | W0 |
| B3 | Mode rules: food, water, warmth, shelter, health, safety | Sonnet 5.6 | high | high | W0 |
| B4 | Mode rules: travel, make, record, teach, study, power | Sonnet 5.6 | high | high | W0 |
| B5 | Birth, ageing, death, the cap | Sonnet 5.6 | high | high | W0 |
| B6 | Disease and violence | Sonnet 5.6 | high | high | W0 |
| B7 | Genes, names, looks | Haiku 5.5 | high | high | W0 |
| B8 | Memories and bonds | Haiku 5.5 | high | high | W0 |
| B9 | Tree loader | Sonnet 5.6 | medium | high | W0 |
| B10 | Phenomena and discovery | Opus 5.6 | high | xhigh | W0 |
| B11 | Teaching, skill, records, loss | Sonnet 5.6 | high | high | W0 |
| B12 | Perpetuals | Sonnet 5.6 | high | high | W0 |
| B13 | God commands | Sonnet 5.6 | medium | high | W0 |
| B14 | Inspector data and screens | Sonnet 5.6 | medium | high | W0, A9 |
| B15 | Chronicle, People, Tech tree, tool sheets | Sonnet 5.6 | medium | high | W0 |
| **Wave 3, in order** | | | | | |
| J2 | Join nature (stage 2) | Opus 5.6 | high | xhigh | J1, B1 |
| J3 | Join people and knowledge (stage 3) | Opus 5.6 | xhigh | max | J2, B2–B11, B13–B15 |
| J4 | Join Perpetuals (stage 4) | Sonnet 5.6 | high | high | J3, B12 |
| **Wave 4** | | | | | |
| C1 | Consequence tests | Sonnet 5.6 | high | high | J3 |
| C2 | Speed on the phone | Opus 5.6 | xhigh | max | J4 |
| C3 | Balance runs | Opus 5.6 | high | xhigh | C2 |
| C4 | Later eras: scenes and guided run (stage 5) | Sonnet 5.6 | high | high | J4 |
| C5 | First run, help, accessibility | Sonnet 5.6 | medium | high | J4 |
| C6 | Art: sprites and icon | Sonnet 5.6 | medium | high | A5 |
| **Wave 5** | | | | | |
| R1 | Release build and Play papers (stage 6) | Sonnet 5.6 | high | high | all |

Wave 2 needs only W0 and stubs, so it may start while Wave 1 runs if a worker is free.

Stubs still block some wave 1 tests, so merge A3 and A1 first: A9 starts after A3 merges, A1's `fill` tests need A3's `effectiveWarmth` and `poisonAt`, and A2's T-ENG-2 needs A1's `Simulation`.

## 15.3 What each owns, makes and must prove
Signatures are in [13](13-contracts.md). Paths: `C/` = `core/src/main/kotlin/game/perpetual/core/`, `A/` = `app/src/main/java/game/perpetual/app/`. Each also owns the matching test folder and the README of its folder. "Proves" lists tests from [12](12-testing.md).

| ID | Owns | Makes | Proves |
|---|---|---|---|
| W0 | Root Gradle files, `gradle/`, module build files, manifest, `C/contracts/`, `core/src/testFixtures/`, `.github/workflows/`, `scripts/`, `assets/data/tech-tree.json` (copied unchanged) | Everything in 13 before 13.1; empty stubs of 13.1 that throw `NotImplementedError`; the app stubs of 13.3; bodies for `hurt`, `slotOf`, `settlement`, `raise` and `turnDay`; a working `createRng` (A1 owns it afterwards); `stateHash(s)` covering every field in `testFixtures`; a `speed` build type of `:app` (not debuggable, signed with the built-in debug key); `check.yml` has no tree check until B9; `nightly.yml` is started by hand until J1; the instrumented set-up can run T-UI-1's process kill | All modules build; an empty app starts on API 29 and 36; `makeState()` works; `createRng` matches published xoshiro256** and SplitMix64 values; banned-call search fails on a planted `kotlin.random` |
| A1 | `C/engine/`, `benchmark/`, `tools/.../Main.kt`, `tools/.../speed` | `createRng`, `Simulation`, stand-in people that the app can run too, snapshot colours of 9.5 and all map modes, the state check of 11.2 every 30 ticks (`strict` stops, otherwise it clamps and logs), events with `keep` into the chronicle, births and deaths into `years` | T-ENG-1; first speed gate, on the phone if there is one, else on the JVM and reported as not measured |
| A2 | `C/save/`, `core/src/test/resources/saves/` | `SaveCodec`, `LoadResult` | T-ENG-2, T-SAV |
| A3 | `C/world/rules/`, `C/world/tags/` | `EnvironmentSystem`, `DistanceResourceIndex`, the 2.x functions, `ignite`, `WorldRates`. Raises `naturalFire`, `charredWood`, `meltedSand` and `staticSpark` entirely, hearth and action triggers included (5.3). Reapplies `World.holds` (8.1 `EditTile`). Of 2.10 it does only fading and drift; the mode rules (B4) add the pollution | T-WLD-2 to 5; its part of T-KNO-7 |
| A4 | `C/world/generate/`, `C/world/paint/`, `assets/data/materials.json` | `generateWorld`, `PaintHandler` | T-WLD-1; painting changes only listed tiles; water off restores land; undo works |
| A5 | `A/map/` | `MapView` and `MapCamera` (13.3), gestures, drawing the map modes | T-UI-2 (pinch); 30,000 sprites within frame budget on the phone; context loss recovers |
| A6 | `A/session/`, `A/settings/`, `A/logging/` | `SimSession` with `pin`, `Speed`, autosave, heat rules | Save on stop; three autosaves; damaged file leaves the world; heat table with a fake sensor |
| A7 | `A/screens/{home,newworld,world,laws,settings}/` (not `world/tools/`; its paint sheet is in `world/paint/`), `A/ui/` (not `ui/text/`), `res/values/strings.xml` sections of its screens | Screens in 10.2–10.5 (Paint), 10.8 | Compose tests for every control; a refused command shows its reason |
| A8 | Root `*.md` except LICENSE, `.github/` except workflows, `docs/programmers-guide.md` | 14.3 to 14.6 | Links work; label file has exactly 36 labels |
| A9 | `C/inspect/`, `A/screens/inspector/`, the inspector section of `strings.xml` | `describe` for `Ref.Tile`, `InspectorSheet`; read-only | A tile shows material, properties, deposits left, water body, moisture and site; another `Ref` gives "Gone" |
| J1 | `C/engine/Systems.kt` (list of systems, `newSimulation`), `core/src/test/.../integration/`, `MainActivity`, navigation, `AppContainer`, `tools/.../soak`, the `nightly.yml` schedule; may fix joins in approved files. Until B9 the tech tree is empty; until B10 `Signs` does nothing; controls with no handler or screen yet are hidden. In the `speed` build, a screen that runs the first speed gate on the phone and shows ticks a second | Stage 1 app | Stage 1 row of 12.6 |
| B1 | `C/nature/`, `assets/data/species.json` | `NatureSystem` with attacks on people (3.4), `NatureHandler`, `seedLife` | T-NAT; its part of T-KNO-7; full nature tick within 10 ms on the phone |
| B2 | `C/behaviour/choice/`, `C/behaviour/settlement/` | `BehaviourSystem`, `SettlementSystem`, `canDo`, `effect`, `reachOf`, `needFor`, `bestEffect` | T-KNO-1, T-HUM-6 (drinking, water) with fake `ModeRule`s; splits, moves, sharing; its part of T-KNO-7; time and bytes of a day reported in steps of the speed gate |
| B3 | `C/behaviour/modes/life/` | `lifeModes`: `ModeRule` for HARVEST_ANIMAL … FORESEE (in the order of 13, up to FORESEE) | One test per mode: result equals the formula in 4.8; its part of T-KNO-7 |
| B4 | `C/behaviour/modes/craft/` | `craftModes`: `ModeRule` for CROSS_WATER … ELECTRIC; `landSpeedFactor`, `waterSpeed`, `waterRange` | As B3; `power` tag appears after `generate` |
| B5 | `C/humans/life/` (needs, birth, ageing, death) | `LifecycleSystem`, `createHuman`, `kill`, `PopulationCap`, `conceptionFactor`, `placeFounders` | T-HUM-3, 4 (with B6 stub), 5; its part of T-KNO-7 |
| B6 | `C/humans/disease/`, `C/behaviour/violence/` | `DiseaseSystem`, `startStrain`, `infect`, `ViolenceSystem` (disputes and raids) | Epidemic starts and ends; immunity holds; violence falls with order; its part of T-KNO-7 |
| B7 | `C/humans/genes/`, `assets/data/names.json` | Gene, name and look functions | T-HUM-1, 2 |
| B8 | `C/humans/memory/` | `MemorySystem`, `remember`, `feelingAt`, `changeBond`, `bondBetween` | 100 kept for ordinary people, lightest dropped; a Perpetual, living or as a soul, keeps every memory with its weight; each kind has its weight; bonds are always equal on both sides; nobody has two partners; at most 1.5 ms a tick on average on the JVM with 10,000 people |
| B9 | `C/knowledge/tree/`, `tools/.../treecheck` | `TreeLoader` | T-KNO-2; reach counts equal the table in 6.2 |
| B10 | `C/knowledge/phenomena/`, `C/knowledge/discovery/` | `Signs`, `DiscoverySystem`, `meetsNeeds`, `lookAround`, `handle`, `meet` | T-KNO-3 to 6; its part of T-KNO-7; 10,000 people within 5 ms |
| B11 | `C/knowledge/transfer/` | `TransferSystem`, `teach`, `grant`, `forget`, `practise`, `nextLesson`, `learn` | T-KNO-8; no speech → visible nodes only; skills stay in 0–100 |
| B12 | `C/perpetual/` | `PerpetualSystem` and its functions, `dreamHome` | T-PER |
| B13 | `C/god/` | `GodHandler`, `EditTile` included | T-GOD-1 for its commands |
| B14 | `C/inspect/`, `A/screens/inspector/` (continues A9's files) | `describe`, inspector and edit forms, the tile form only when `tileEditing` is on | Every `Ref` kind; unknown id gives "Gone"; every editable field in 8.1 reachable |
| B15 | `A/screens/{chronicle,people,tree}/`, `A/screens/world/tools/`, `A/ui/text/EventText.kt` | Screens, with the list of Perpetuals (10.8) in `people/`; event and memory sentences (`eventText`, `memoryText`) | Every `EventKind` gives a sentence; a Perpetual is found by a former name and followed from the list; every command can be sent from some screen |
| J2, J3, J4 | As J1 | Stages 2, 3, 4. J2 runs the 5 years of nature (2.11), and its 200-year run passes the hard checks only and reports the species; J3 joins `lifeModes` and `craftModes`, calls `placeFounders`, and joins arms and guarding to the attacks of animals | Their rows of 12.6; J3 also T-KNO-7 for all 56 together |
| C1 | `core/src/test/.../consequences/` | 27 tests | T-CON. Faults go to the owner |
| C2 | Any `:core` file except `contracts/` and `*Rates.kt`; `A/map/` | Speed | 12.5; all tests still pass; results in `docs/benchmarks/` |
| C3 | Every `*Rates.kt`, `dailyChance` values, `assets/data/species.json`, `tools/.../balance` | Tuned numbers, the survival of species included | 12.4 targets; a list of each number changed and why |
| C4 | `core/src/test/.../eras/`; may fix `phenomena/` | Guided run | 323 of 323 nodes |
| C5 | `A/screens/help/`, accessibility fixes in `A/screens/`, the palette and key handling in `A/map/` (C2 changes `A/map/` in the same wave, so C5 merges first) | 10.11, 10.12 | T-UI-2, accessibility scanner clean |
| C6 | `assets/sprites/`, launcher icon | Original atlas | Sheet matches the layout file; no outside art |
| R1 | Release settings, `docs/release.md` | Signed-ready bundle, texts for the store | T-UI-1 on the release build; size ≤ 30 MB. **Stops before signing or uploading** |

A change of a shared data file after W0 (`tech-tree.json` structure, `contracts/`) goes through the overseer.

## 15.4 How a worker works
1. Own git worktree, branch `work/<ID>-name`. Read the spec files named in its row, plus 1 and 13.
2. Write the tests first and see them fail. 3. Build until they pass.
4. Run `./gradlew check`. 5. Commit, open a pull request, report `DONE`, `BLOCKED` or `NEEDS_CONTRACT_CHANGE`, with test output and every departure from the spec.

It edits only its own files. It never lowers a test value to pass. It adds no tech-tree route to open a path.

## 15.5 Review
The reviewer sees the spec, the diff and the tests, not the worker's reasoning. It:
1. runs the tests itself; 2. checks only owned files changed; 3. checks each listed test exists and is not weakened; 4. checks for banned calls, new dependencies, and copied code or art; 5. reads the code against the spec; 6. times modules that have a share of the tick.

| Verdict | When | Then |
|---|---|---|
| **APPROVE** | All pass | Merge; run the whole suite |
| **REVISE** | Fixable faults | Back to the worker; at most 2 rounds |
| **ESCALATE (review)** | A trigger below | A fresh Opus 5.6 reviewer, same effort; its verdict stands. Label `review: opus` |
| **ESCALATE (model)** | 2 rounds failed, or the approach is wrong | A fresh worker one step up, given the findings |
| **ESCALATE (user)** | See below | That assignment stops; others go on. Label `status: needs user` |

**Opus review triggers:** Sonnet cannot tell whether the code meets the spec; the same fault remains after a revision; a change to `contracts/` is asked for; a stage check fails; a module misses its time share.

**Ladder:** Haiku 5.5 high → Sonnet 5.6 high → Opus 5.6 high → Opus 5.6 xhigh → Opus 5.6 max → user. Work done at `max` is reviewed at `max`; if that fails it goes to the user.

**Goes to the user:** the spec contradicts itself or the user's words; a fix would change behaviour the user approved; a speed gate fails after C2; a phone is needed; licence, application id, name, signing, Play account; anything that costs money or reaches outside the repository.

**Contract change:** the worker stops and describes it; the overseer decides, edits `contracts/` and `docs/spec/13-contracts.md` together, runs the suite and tells every running worker.

## 15.6 Order of events
W0 → Wave 1 (with Wave 2 filling free places) → J1, stage 1 check → J2, stage 2 → J3, stage 3 → J4, stage 4 → C1, C2, C4–C6 → C3 → stage 5 → R1, stage 6. After each stage the overseer reports what was approved, revised and escalated, why, and what needs the user, and the user is invited to try the build.
