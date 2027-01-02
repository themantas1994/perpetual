# 11. Randomness, errors, settings, logging

## 11.1 Randomness
- Generator: xoshiro256**, seeded through SplitMix64 from `worldSeed xor (stream.ordinal × 0x9E3779B97F4A7C15)`. One per `Stream` (13). When the player's simulation takes over a world that has lived already, as after the five years of 2.11, the streams start anew from the seed and the day; a save keeps them as they are.
- One thing is drawn without a stream: skills are whole numbers, and what is left over of a point becomes a whole one by a chance that is worked out from the seed, the day, the person and the node (5.8), because `practise` is given no stream.
- `:core` never uses `kotlin.random`, `java.util.Random`, `Math.random`, clocks, thread order or hash-map order. Maps that are iterated use sorted keys; a map may be walked unsorted only where the result cannot depend on the order, marked `order-free:` with the reason. CI searches for these.
- `sin`, `exp`, `ln`, `pow` come only from `StrictMath`.
- **Promise:** the same app version, seed and commands at the same ticks give the same world. Saving and loading in the middle does not change it. This is tested on the JVM and on one device. Being identical between different devices is expected but **unverified**, so it is not promised to players.
- Speed, heat limits and what is on screen never affect results.

## 11.2 Errors
| Situation | Behaviour |
|---|---|
| Refused command | Reason shown; nothing changed |
| Exception in a tick | Simulation stops. The last autosave is kept, the current state is **not** saved over it. Message: "Something went wrong in year N." Choices: reopen last autosave, export error report |
| Exception in a query | Inspector shows "Could not read this"; simulation goes on |
| Not a number, or out of range | Debug builds check state every 30 ticks and stop. Release builds clamp and log |
| Save fails (no space) | Message with the space needed; the previous save is intact; tries again at the next autosave |
| Damaged or newer save | Clear message (9.7); the open world is untouched |
| Bad tech tree or data file | Build and unit tests fail. If it still happens in the app: message and stop |
| Everyone or everything dies | Not an error: `WORLD_EMPTY` event; time goes on |
| OpenGL context lost | Textures are made again from the latest snapshot |

## 11.3 Settings (DataStore)
| Key | Default | Range |
|---|---|---|
| `autosaveMinutes` | 5 | 0 (only on leaving), 5, 15 |
| `heatLimits` | on | on, off |
| `frameCap` | 60 | 30, 60 |
| `keepScreenOn` | on | |
| `palette` | default | default, colour-blind safe |
| `theme` | system | system, light, dark |
| `reduceMotion` | follows system | |
| `newsLine` | on | |
| `pauseOnEvent` | first discoveries off, Perpetual death on, last person dies on | each on or off |
| `confirmEndLife` | on | |
| `tutorialDone` | no | |
| `tileEditing` | off | on, off. Offers the tile inspector's edit controls (8.1 `EditTile`) |

World settings (size, seed, latitude, richness) belong to the save, not here.

## 11.4 Logging
- `Log` interface in `:core` with levels ERROR, WARN, INFO, DEBUG. The app writes to logcat in debug builds, and in all builds to a ring file of 512 KB (`filesDir/logs/perpetual.log`) at WARN and above.
- Never logged: the player's file names or anything outside the app.
- "Export error report" in Help makes a text file through the system picker: app version, device model, Android version, world header, last 200 log lines. It is never sent automatically.
- The `debug` and `speed` builds also offer a "Debug file" with more in it, the open world included ([decision 0004](../decisions/0004-debug-file.md)). The release build does not.
