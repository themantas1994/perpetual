# logging

The log file and the error report (spec 11.4). Nothing here sends anything.

| | |
|---|---|
| Holds | `AppLog` (the app's `Log`), `LogFile` (512 KB at most), `errorReport` and `writeErrorReport` |
| May use | `:core`, `app/session` for the header of the open world |
| Spec | [11](../../../../../../../../../docs/spec/11-determinism-errors-settings.md) 11.4 |
| Built by | A6 |
| Test with | `./gradlew :app:testDebugUnitTest` |

The app makes one `LogFile` with `AppLog.file(context)` and one log with `AppLog.open(file)`. Never put the player's file names,
or anything from outside the app, into a message.
