# help

Help, and the first run (spec 10.12).

| | |
|---|---|
| May use | `session` (the interface), `ui`, `screens/newworld` to make the first world |
| Test with | `./gradlew :app:testDebugUnitTest`; `HelpScreenTest` needs a phone or emulator |

| File | What it does |
|---|---|
| `HelpScreen` | The help text, the first steps again, the error report |
| `ErrorExport` | Asks for a file and writes the report of spec 11.4 into it; used after a fault too |
| `Tour` | The six steps and when each is done. No Android |
| `TourCard` | The step beside the map, and the offer on the start screen |
| `FirstWorldScreen` | Makes the world of seed 20260101, side 128 |

The steps show in a world of that seed and size while the setting `tutorialDone` is off. What was dragged and zoomed is measured
anew after a rotation or a look at another screen; the step itself is kept.
