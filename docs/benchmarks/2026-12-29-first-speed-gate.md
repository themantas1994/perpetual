# First speed gate on a phone, 2026-12-29

The gate of [spec 12.5](../spec/12-testing.md) that stage 1 had to pass: 10,000 stand-in people on a map of side 256, with nothing drawn.

| | |
|---|---|
| Phone | Samsung Galaxy S22 Ultra, SM-S908B |
| Android | 16 |
| Build | `speed` 0.1.0, commit a95d8a2 |
| **Result** | **700.2 ticks a second. 60 are needed: passed** |
| Slowest tick | 11.1 ms |
| Measured | 42,016 ticks in 60.0 s, after 10 s of warm-up |
| Heat | Thermal status 0 before and after, headroom 0.713 |
| Battery | 78%, battery saver off |

What it does not show: real people, who do far more in a day, plants and animals, drawing, twenty minutes of heat, or the Pixel 6a that the
targets of spec 9.8 are written for. The room temperature was not noted. The full gate comes with C2.
