# god

The player's commands.

| | |
|---|---|
| Holds | `GodHandler`, `GodRates` |
| May use | `contracts`; `humans` (`createHuman`, `kill`, genes, `startStrain`, `infect`); `perpetual.setPerpetual`; `knowledge.grant` and `forget`, through `GodParts`; `world.ignite` and `putAshore` |
| Spec | [08-god-powers](../../../../../../../../docs/spec/08-god-powers.md) |
| Built by | B13 |
| Test with | `./gradlew :core:test` |

`GodHandler` takes every command of spec 8.1 that `PaintHandler` and `NatureHandler` do not, and returns null for theirs. A
command checks everything it was given before it changes anything.

Where the specification leaves something open:
- A placed Perpetual is 20 whatever age was asked for (7.5); the age must still be in range.
- A radius is a square, as a storm's is. `CALM` ends the drought wherever it is, and the storms that reach into its square.
- `LIMIT_REACHED` refuses `DISEASE` while all 8 strains are in use.
- `EditSite` with condition 0 removes the site. Removing a bridge moves whoever was on it ashore, or drowns them (2.12).
- `EditSettlement` refuses an empty name, and `EditHuman` numbers a name that another living person has (4.1).
- `RemoveRecord` raises `RECORD_LOST` itself, as `TransferSystem` does not see a record that is already gone.
