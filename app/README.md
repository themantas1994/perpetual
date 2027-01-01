# app

The Android shell: screens, map drawing and the running session.

| | |
|---|---|
| Holds | `session`, `map`, `screens`, `ui`, `settings`, `logging` |
| May use | `core` |
| Spec | [09-android](../docs/spec/09-android.md), [10-ui](../docs/spec/10-ui.md) |
| Built by | A5, A6, A7, A9, J1, B14, B15, C5 |
| Test with | `./gradlew :app:testDebugUnitTest`, and with a phone or emulator `./gradlew :app:connectedDebugAndroidTest` |

| Folder | Tests |
|---|---|
| `src/test/` | On the computer, JUnit 6 |
| `src/androidTest/` | On a phone or emulator, JUnit 4. Each test runs in a new process; `ProcessDeathTest` shows how to test a killed process |
| `src/sharedTest/` | `FakeSession` and `FakeSettings` for both |

| Build type | For |
|---|---|
| `debug` | Working on the app |
| `speed` | Speed tests: as `release`, but not obfuscated and signed with this computer's debug key, so `./gradlew :app:assembleSpeed` gives an APK that installs |
| `release` | The store. Not signed |

| File | What it does |
|---|---|
| `AppContainer` | What the app has one of, wired by hand: settings, log, tech tree, sessions |
| `GameModel` | The running session. It outlives a rotation |
| `AppScreens` | The screens and the ways between them, and what the stage has something behind |
| `MainActivity` | The window, the lifecycle and the theme |

**Status:** stages 1 and 2 are joined: home, new world with its five years of nature, map, painting of land, water and plants, placing of
animals (Life), all world laws, tile inspector, settings, saving. A tap on an animal shows its tile: the inspector of animals comes with B14.
People, events, the tech tree, the chronicle and help are not there, and their controls are hidden. The map is drawn with
placeholder pictures. The news line waits for its sentences (B15). In the `speed` build, Home has a speed
test; it and the `debug` build have a debug file ([decision 0004](../docs/decisions/0004-debug-file.md)).
