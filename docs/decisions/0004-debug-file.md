# 0004. Debug file

**Date:** 2026-12-28. **Decided by:** the user, who asked for "a function to the dev app to make a debug file I can upload here".

## Decision
- The `debug` and `speed` builds have a **Debug file** button on Home, in the ☰ menu of the world, in the message after a fault of the
  simulation, and in the message shown when the game's data cannot be read. The `release` build does not have it, nor its code: `BuildConfig.DEV_TOOLS`
  is a constant, so R8 removes it.
- It writes one text file through the system file picker, so no permission is needed and nothing is sent. Suggested name:
  `perpetual-debug-<date-time>.txt`.
- First comes what can be read: app version and build type, time, phone, Android version, memory, screen, free space, the open world,
  how it ran when the button was pressed, the settings, the save slots, the last crash of the app, the last speed test and the log.
- Then, between `-----BEGIN WORLD SAVE-----` and `-----END WORLD SAVE-----`, the open world as a `.ppw` save in base64. If no world is
  open, or the open one cannot be saved, it is the newest autosave. A save above 5 MB (5,000,000 bytes) is left out, and the file says so.
- Names of places outside the app are taken out of fault messages.

## How
- `app/logging/DebugFile.kt`. It uses parts of the error report of spec 11.4, which stays as it was for the release build.
- The save is made on the simulation's thread, as an autosave is, and changes nothing. If that thread does not answer in 10 seconds the
  file says so and holds the newest autosave. The message afterwards says which world, if any, is in the file.
- An uncaught-exception handler (`CrashKeeper`) keeps the last crash in `filesDir/logs/last-crash.txt` and passes it on.
- The `speed` build is not obfuscated, so that its stack traces can be read.
