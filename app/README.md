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

**Status:** stages 1 to 3 are joined: home, new world with its five years of nature and its founders, map, painting, the tools Life, People
and Events, the inspector for everything with its edit forms, following a person, the chronicle, the people, the tech tree, all world laws,
settings and saving. What has to do with Perpetuals is hidden until stage 4 (`LocalPerpetuals`); the help, the colour-blind palette and the
tutorial come with C5. In the `speed` build, Home has a speed test; it and the `debug` build have a debug file
([decision 0004](../docs/decisions/0004-debug-file.md)).
