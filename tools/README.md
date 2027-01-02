# tools

Command-line runs on a computer.

| | |
|---|---|
| Holds | Long runs, balance, tree check, desktop speed |
| May use | `core` |
| Spec | [12-testing](../docs/spec/12-testing.md) |
| Built by | A1, B9, J1, J2, J3, J4, C3 |
| Test with | `./gradlew :tools:test` |

Run a command with `./gradlew :tools:run --args="soak --years 500"`. The commands are `speed`, `soak`, `balance` and `treecheck`, each
in its own package.

| Command | What it does |
|---|---|
| `speed` | The first speed gate (spec 12.5) on this computer |
| `treecheck` | Checks the shipped tech tree (spec 5.1, 6.2); runs in CI |
| `soak --years 500 --seeds 1..20 --side 128 --founders 30 --perpetuals 2 --oxygen 7` | Long runs of worlds (spec 12.4), each after its five years of nature. Every night: with people, in air in which nothing burns, and without people |

**Status:** all but `balance` (C3) are built. `soak` fails a world on an exception, a value out of range, a passed cap, a fire made
below oxygen 5, or a soul that is not in exactly one body, womb or place of the queue. It tells how far the worlds are from the balance
targets, but does not judge them (C3), and of each world the Perpetuals, the most memories one holds and the size of the save.
