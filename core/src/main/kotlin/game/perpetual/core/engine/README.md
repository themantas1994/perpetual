# engine

The tick loop, randomness and snapshots.

| | |
|---|---|
| Holds | `Simulation`, random numbers, the list of systems |
| May use | `contracts`; `Systems.kt` every package that it joins |
| Spec | [11-determinism-errors-settings](../../../../../../../../docs/spec/11-determinism-errors-settings.md) |
| Built by | A1, J1 |
| Test with | `./gradlew :core:test` |

`Simulation` runs the systems it is given in that order, so the list in spec 13.2 is its caller's job: `newSimulation`.

| File | Holds |
|---|---|
| `Systems.kt` | `newSimulation`: the systems and handlers of the stages that are built. `growLife`: the five years of nature of a new world |
| `Simulation.kt` | The tick: signs, systems, state check, events to the chronicle and the yearly counts |
| `StateCheck.kt` | The ranges of spec 11.2. Every system leaves its values in range by the end of a tick |
| `SnapshotPainter.kt` | `Simulation.fill`: the colours of spec 9.5 and the map modes |
| `SpeedGate.kt` | Stand-in people and the world of the first speed gate (spec 12.5), run by `tools` and the app |

**Status:** built. `newSimulation` has the systems of stages 1 and 2: `EnvironmentSystem` and `NatureSystem`, `PaintHandler` and `NatureHandler`, and no signs. The speed gate [passed on a phone](../../../../../../../../docs/benchmarks/README.md).
