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
| `soak --years 500 --seeds 1..20 --side 128` | Long runs of worlds (spec 12.4), each after its five years of nature; runs every night, and once more for 200 years at side 192 |

**Status:** all but `balance` (C3) are built. `soak` fails a world on an exception, a value out of range or a passed cap. It names the
species that died out, but does not judge them (C3). The other balance targets and the contrast check need people.
