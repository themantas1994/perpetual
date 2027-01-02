# 9. Android

Facts marked ✔ were confirmed by a search on 2026-12-28 (links in 9.11). Others are design choices or marked unverified.

## 9.1 Platform choices
| Item | Value | Reason |
|---|---|---|
| Language | Kotlin only | The review found no case yet for C++. No native libraries also means the 16 KB page rule needs no work |
| `minSdk` | 29 (Android 10) | First level with the thermal status listener ✔. A third-party estimate (April 2026) puts it at about 91% of devices |
| `targetSdk` | 36 (Android 16) | Required for new Play apps since 31 August 2026 ✔ |
| `compileSdk` | 37.1 | The current Compose libraries need it ✔ |
| JDK toolchain | 17 | Minimum for the Android Gradle plugin ✔ |
| Application id | `game.perpetual.app` | Placeholder. It can never change after the first Play release, so the user must confirm it before stage 6 |
| Version | `versionName` semantic (0.1.0…), `versionCode` = major×10000 + minor×100 + patch | |

If the speed gate (12.5) fails after tuning, moving `core.behaviour` and `core.nature` to C++ is the fallback. That needs the user's decision.

## 9.2 Modules
| Module | Kind | Contents | May depend on |
|---|---|---|---|
| `:core` | Plain Kotlin JVM library | The whole simulation, save format, inspector data. No Android imports (checked in CI) | Kotlin standard library, kotlinx-serialization-json |
| `:app` | Android application | Activity, Compose screens, map renderer, session, settings | `:core` |
| `:tools` | Kotlin JVM command line | Balance runs, tree checks, desktop benchmark | `:core` |
| `:benchmark` | Android test module | On-device speed tests | `:app`, `:core` |

Package root `game.perpetual`. `core` packages: `contracts, engine, save, world, nature, humans, behaviour, knowledge.{tree,discovery,phenomena,transfer}, perpetual, god, inspect`. `app` packages: `session, map, screens.{home,newworld,world,inspector,chronicle,people,tree,laws,settings,help}, ui, settings, logging`.

## 9.3 Dependencies
| Library | Version | Status |
|---|---|---|
| Android Gradle plugin | 9.5.3 | ✔ latest seen; Kotlin is built in, so the `org.jetbrains.kotlin.android` plugin is not applied ✔ |
| Gradle wrapper | 9.6.0 | ✔ the plugin's minimum and default |
| Kotlin (and Compose, serialization plugins) | 2.4.21 | ✔ exists on Maven Central; compatibility with the plugin to be proved by W0's build |
| Compose BOM | 2026.11.01 | ✔ needs Kotlin 2.2+ |
| kotlinx-coroutines | 1.11.0 | ✔ exists |
| kotlinx-serialization-json | 1.13.0 | ✔ exists |
| JUnit | 6.1.3 | ✔ exists |
| androidx activity-compose, lifecycle, navigation-compose, datastore-preferences, benchmark, test | Latest stable on the day W0 runs | Google's repository was not reachable from here; W0 writes the exact numbers in `gradle/libs.versions.toml` |

No dependency injection library, image loader, database or analytics. Objects are wired by hand in `AppContainer`. New dependencies need the overseer's approval.

## 9.4 Threads
| Thread | Work |
|---|---|
| Main | Compose, input |
| Simulation (one `Thread`, named `sim`) | Commands, ticks, snapshots, inspector queries. Sole owner of `SimState` |
| Render (made by `GLSurfaceView`) | Drawing from snapshots |
| IO (`Dispatchers.IO`) | Reading and writing files from a byte array |

**Hand-over:** three `Snapshot` buffers. The simulation fills a free one, then swaps it in with an atomic reference; the renderer takes the newest. No locks during a tick. Commands and queries go through a `LinkedBlockingQueue`; answers come back on a coroutine channel.

`SimSession`, `Speed`, the save types and the settings types are declared in [13.3](13-contracts.md). The speeds are 0, 1, 7 and 30 ticks a second, and unlimited.

The loop runs ticks against a clock; if it falls behind, it does not try to catch up. The real rate is shown ("30 → 18 days/s"). A snapshot is made at most 30 times a second.

## 9.5 Rendering
- `GLSurfaceView` inside Compose (`AndroidView`), **OpenGL ES 3.0**. The manifest requires `glEsVersion 0x00030000`.
- **Ground:** one quad with a `side × side` colour texture, updated from `Snapshot.tileColour`, nearest sampling, plus an 8×8-pixel detail pattern when zoomed in. A second texture holds the overlay (fire, flood, sites).
- **Animals and people:** instanced quads from one 1024×1024 atlas, at most 30,000, only those in view. Between ticks positions are blended at speeds DAY and WEEK. When a tile is under 6 pixels, people become coloured dots, and at under 3 pixels a density tint.
- **Colours:** ground = material colour, blended up to 70% towards the strongest plant's colour by biomass; water by salt and poison; snow tint below freezing. Map modes replace these: Normal, Fertility, Poison, Moisture, Warmth, Settlements, Knowledge (count of known nodes), one Deposit.
- **Colour-blind safe palette:** the ground colour `c` (0–1 per channel) is drawn as `clamp(c − 0.5 × (c.red − c.green), 0, 1)` on all three channels (T), in every map mode. What differs only between red and green then differs in brightness: reds become darker, greens lighter, greys stay. The New World preview uses the same formula. Sprites and dots tell sick, child, Perpetual and followed apart by shape, not by colour alone.
- All art is made for this project. Style: flat, 16×16-pixel sprites. No art is copied from the reference repositories.
- Target 60 frames a second; render only when a new snapshot or camera change exists, so a paused still view draws nothing.

## 9.6 Lifecycle
| Event | Behaviour |
|---|---|
| `onStop` | Simulation pauses. A save is written to slot `auto`. **Nothing runs in the background.** No catch-up time is simulated on return: the world waits |
| `onStart` | Session continues, paused; the player's last speed is one tap away |
| Process killed | On next launch, Home offers "Continue" from the newest good save |
| Rotation, resize, fold | The session lives in a `ViewModel`, so nothing is lost |
| `onTrimMemory` at background level | Drop the atlas caches and spare snapshots |
| Autosave | Every 5 real minutes while running, and before New World or Load. Keeps the last 3 (`auto-1..3`) |

Android 16 does not call `onBackPressed` for apps with target 36 ✔, so back uses Compose `BackHandler`. Back closes sheets first; from the map it asks nothing, saves and goes to Home.
Edge-to-edge cannot be turned off at target 36 ✔: all controls respect window insets.

## 9.7 Save format
Files in `filesDir/worlds/<slot>.ppw`. Written to `<slot>.tmp`, flushed to disk, then renamed. The one before is kept as `<slot>.bak`.

```
magic "PPW1" (4) | formatVersion u16 | flags u16 | headerLength u32 | header (UTF-8 JSON)
then chunks: id (4 letters) | uncompressedLength u32 | storedLength u32 | CRC32 u32 | bytes (deflate)
end chunk "DONE"
```
- All numbers big-endian. **Header:** world name, tick, seed, side, people, game version, tree version, saved-at time, node ids in order, action ids in order. It can be read without loading the world, for the slot list.
- **Chunks:** `WRLD` tiles (`tended` included), materials, bodies, air; `LIFE` species, plants, animals; `HUMN` people; `MIND` memories, bonds; `SOUL` souls and queue; `SETL` settlements, `languages`, `jobs`, records, strains; `CHRN` chronicle, `events`, `years`, `nodeState`, `pins`; `RAND` random states; `SEED` world spec, `name`, `tick`, `nextId`, `unborn`, `firstKnown`.
- **Versions:** `formatVersion` starts at 1. Each change adds a function `migrateNtoN+1` and a sample save in the tests. Newer than the app → `TOO_NEW`, not opened. All older versions stay supported from 1.0.
- **Tree changes:** nodes and actions are matched by id, also in `Job.action`, `nodeState` and `doing`. Unknown ones are dropped and listed to the player; a job with an unknown action is dropped.
- `keep` is written with `events`, not in the chronicle, where it is always true.
- **Damage:** a bad magic → `NOT_A_SAVE`, a bad length or CRC → `DAMAGED`; for both, `.bak` is offered if there is one. The CRC32 of the header is kept in `SEED`, so a damaged header is found too. The open world is never touched until loading has fully succeeded.
- Limits when reading: a chunk over 200 MB or a count over the hard limits → `DAMAGED`.
- **Export and import** use the system file picker (`ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT`), so no storage permission is needed.
- **Cloud backup:** Android's automatic backup is limited to 25 MB per app ✔. Settings are included; `worlds/` is excluded with `dataExtractionRules` and `fullBackupContent` (API 29–30), so an oversized world cannot stop the settings backup. The help page tells players to export worlds they care about.

## 9.8 Budgets (targets, all unmeasured)
**Reference phone:** Google Pixel 6a. **Low phone:** any 4 GB RAM phone on Android 10–12. Neither has been tested. The user must supply a device; an emulator does not count.

| Measure at 10,000 people and 20,000 animals, side 256 | Reference | Low |
|---|---|---|
| Ticks per second, first 60 s | ≥ 30 | ≥ 12 |
| Ticks per second after 20 minutes | ≥ 20 | ≥ 8 |
| Frame time, 95th percentile | ≤ 16.7 ms | ≤ 33 ms |
| Java heap | ≤ 192 MB | ≤ 192 MB |
| Save size | ≤ 25 MB | |
| Save time on the simulation thread | ≤ 300 ms | ≤ 800 ms |
| Load | ≤ 4 s | ≤ 8 s |
| Cold start to Home | ≤ 2 s | ≤ 4 s |
| App download | ≤ 30 MB | |

**Share of a 33 ms tick:** world 3, nature 10, people 12 (behaviour, settlements, lifecycle, disease), knowledge 5, everything else 3. The share of people is measured on the phone after C2 and is not a condition for merging B2, B3, B4 or J3.
A share is the mean over 8 ticks in a row. New memories and events are saved data and do not count towards the 200 KB; everything else does.

**Heap estimate** (worked out, not measured): people arrays about 20 MB; memories and bonds up to 45 MB; tiles, plants and distance fields about 6 MB; animals 2 MB; snapshots 4 MB; souls and chronicle 10 MB. About 90 MB, leaving room for the interface. The heap limit differs by device ✔, and Android 17 adds per-app memory limits on some devices ✔. At start, if `memoryClass` < 192, world side 256 is offered only with a warning. `largeHeap` is not used.

**No allocation in ticks:** hot loops use the arrays in 13 and reused buffers. The benchmark fails at over 200 KB allocated per tick.

## 9.9 Heat and battery
- API 29+: `PowerManager` thermal status listener. API 30+: `getThermalHeadroom(10)`, at most once every 10 seconds ✔ (more often can return NaN ✔); NaN or 0 on the first call means unsupported.

| State | Action |
|---|---|
| Status LIGHT or headroom ≥ 0.80 | Snapshots and frames capped at 30 a second |
| MODERATE or ≥ 0.90 | Also cap speed at 15 ticks a second |
| SEVERE or above, or ≥ 1.0 | Cap at 3 ticks a second, with a notice |

Recovery needs 60 seconds below the lower line. The player can turn the first two off in Settings; the last cannot be turned off. Battery saver on: same as the first row. The screen stays on only while running and only if the setting is on (default on).
The simulation result does not depend on these caps, only its speed.

## 9.10 Manifest and Play
- **Permissions: none.** No internet permission, so no data can leave the device.
- `android:appCategory="game"`, `resizeableActivity="true"`, no fixed orientation. One activity, `singleTask`.
- Release: Android App Bundle, R8 full mode with resource shrinking. `:core` contracts are kept from renaming only where JSON needs it.
- **Play Console list for the user** (needs their account): privacy policy URL and link inside the app, needed even with no data collected ✔; Data safety form ("no data collected"); content rating questionnaire ✔ (declare violence, disease and childbirth in mild, non-graphic form); target audience 13+; closed test with at least 12 testers for 14 days if it is a personal account made after 13 November 2023 ✔; store listing; app signing.
- Publishing, paying fees and signing keys are never done by agents.

## 9.11 Sources
[Play target API](https://support.google.com/googleplay/android-developer/answer/11926878) · [AGP 9.5](https://developer.android.com/build/releases/gradle-plugin) · [Built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin) · [Compose November 2026](https://developer.android.com/blog/posts/jetpack-compose-november-2026-release) · [Android 16 changes](https://developer.android.com/about/versions/16/behavior-changes-16) · [Orientation and resizing](https://developer.android.com/develop/adaptive-apps/guides/app-orientation-aspect-ratio-resizability) · [Thermal API](https://developer.android.com/games/optimize/adpf/thermal) · [Thermal listener](https://developer.android.com/reference/android/os/PowerManager.OnThermalStatusChangedListener) · [Auto backup](https://developer.android.com/identity/data/autobackup) · [Memory overview](https://developer.android.com/topic/performance/memory-overview) · [Android 17 memory limits](https://android-developers.googleblog.com/2026/08/app-broader-memory-limits.html) · [App content and privacy policy](https://support.google.com/googleplay/android-developer/answer/9859455) · [Testing for new personal accounts](https://support.google.com/googleplay/android-developer/answer/14151465) · [Version share, third party](https://composables.com/android-distribution-chart)
