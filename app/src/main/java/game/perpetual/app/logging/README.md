# logging

The log file, the error report (spec 11.4) and the debug file (decision 0004). Nothing here sends anything.

| | |
|---|---|
| Holds | `AppLog` (the app's `Log`), `LogFile` (512 KB at most), `errorReport`, `writeErrorReport`, `writeDebugFile`, `CrashKeeper` and `KeptText` |
| May use | `:core`, `app/session` for the header of the open world |
| Spec | [11](../../../../../../../../../docs/spec/11-determinism-errors-settings.md) 11.4 |
| Built by | A6, J1 |
| Test with | `./gradlew :app:testDebugUnitTest` |

The app makes one `LogFile` with `AppLog.file(context)` and one log with `AppLog.open(file)`. Never put the player's file names,
or anything from outside the app, into a message.
