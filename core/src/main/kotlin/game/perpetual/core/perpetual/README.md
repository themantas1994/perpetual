# perpetual

Souls and rebirth.

| | |
|---|---|
| Holds | `PerpetualSystem`, `onDeath`, `claimSoul`, `releaseSoul`, `inhabit`, `bodyCan`, `setPerpetual`, `dreamHome`, `PerpetualRates` |
| May use | `contracts`, `changeBond` of `humans` |
| Spec | [07-perpetuals](../../../../../../../../docs/spec/07-perpetuals.md) |
| Built by | B12 |
| Test with | `./gradlew :core:test` |

A soul is in `SimState.souls` from the day someone is made a Perpetual. While it is in a body, the body holds the live data and
the soul keeps only its id, first name and past lives. At death the body is copied into the soul; at rebirth it is moved into the
child and the soul is emptied again. A soul is waiting only if its id is in `soulQueue`.

`PerpetualSystem.update` does nothing: a soul moves only at a death, a conception, a birth or a command. The joined game is tested by
`core/integration/StageFourTest`.
