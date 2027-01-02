# tools

Command-line runs on a computer.

| | |
|---|---|
| Holds | Long runs, balance, tree check, desktop speed |
| May use | `core` |
| Spec | [12-testing](../docs/spec/12-testing.md) |
| Built by | A1, B9, J1, C3 |
| Test with | `./gradlew :tools:test` |

Run a command with `./gradlew :tools:run --args="soak --years 500"`. The commands are `speed`, `soak`, `balance` and `treecheck`, each
in its own package.

| Command | What it does |
|---|---|
| `speed` | The first speed gate (spec 12.5) on this computer |
| `treecheck` | Checks the shipped tech tree (spec 5.1, 6.2); runs in CI |
| `soak --years 500 --seeds 1..20 --side 128 --founders 30 --oxygen 7` | Long runs of worlds (spec 12.4), each after its five years of nature. Every night: with people, in air in which nothing burns, and without people |

**Status:** all but `balance` (C3) are built. `soak` fails a world on an exception, a value out of range, a passed cap, or a fire made
below oxygen 5. It tells how far the worlds are from the balance targets, but does not judge them (C3).
