# settings

The player's options (spec 11.3), kept with DataStore.

| | |
|---|---|
| Holds | `Settings`, `SettingsStore` and `DataStoreSettings` |
| May use | DataStore preferences |
| Spec | [11](../../../../../../../../../docs/spec/11-determinism-errors-settings.md) 11.3 |
| Built by | A6 |
| Test with | `./gradlew :app:testDebugUnitTest` |

Make one `DataStoreSettings.open(context)` for the whole app: DataStore allows one instance a file.
