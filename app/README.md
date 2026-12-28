# app

The Android shell: screens, map drawing and the running session.

| | |
|---|---|
| Holds | `session`, `map`, `screens`, `ui`, `settings`, `logging` |
| May use | `core` |
| Spec | [09-android](../docs/spec/09-android.md), [10-ui](../docs/spec/10-ui.md) |
| Built by | A5, A6, A7, B14, B15, C5 |
| Test with | `./gradlew :app:testDebugUnitTest`, and with a phone or emulator `./gradlew :app:connectedDebugAndroidTest` |

| Folder | Tests |
|---|---|
| `src/test/` | On the computer, JUnit 6 |
| `src/androidTest/` | On a phone or emulator, JUnit 4. Each test runs in a new process; `ProcessDeathTest` shows how to test a killed process |
| `src/sharedTest/` | `FakeSession` and `FakeSettings` for both |

| Build type | For |
|---|---|
| `debug` | Working on the app |
| `speed` | Speed tests: as `release`, but signed with this computer's debug key, so `./gradlew :app:assembleSpeed` gives an APK that installs |
| `release` | The store. Not signed |

**Status:** an activity that shows the name of the game, and stubs of `SimSession`, `SettingsStore`, `MapView` and `InspectorSheet`.
