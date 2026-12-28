# tools

Command-line runs on a computer.

| | |
|---|---|
| Holds | Long runs, balance, tree check, desktop speed |
| May use | `core` |
| Spec | [12-testing](../docs/spec/12-testing.md) |
| Built by | A1, B9, C3 |
| Test with | the tools themselves |

Run a command with `./gradlew :tools:run --args="soak --years 500"`. The commands are `speed`, `soak`, `balance` and `treecheck`, each
in its own package.

**Status:** `speed` runs the first speed gate (spec 12.5) on the computer. The other commands only say who builds them.
