# behaviour/modes/life

What a day of work does in the modes from `HARVEST_ANIMAL` to `FORESEE`
([spec 4.8](../../../../../../../../../../docs/spec/04-humans.md)): food, water, warmth, shelter, health and safety.

| | |
|---|---|
| Owns | `lifeModes`, `LifeModeRates` |
| May use | `contracts`, figures from `world/rules`, and through `LifeParts` what other folders build |
| Built by | B3 |
| Test with | `./gradlew :core:test --tests '*behaviour.life*'` |

| File | Holds |
|---|---|
| `LifeModes.kt`, `Parts.kt` | The set of rules, and what they ask of others |
| `LifeRule.kt` | What the rules share, and finding tiles and sites |
| `Tally.kt` | Members, animals and what was seen to, for one day |
| `HarvestRule.kt`, `FarmRule.kt`, `HerdRule.kt`, `Plants.kt` | Food from the land |
| `StoreRules.kt`, `TradeRule.kt` | Preparing, preserving, carrying, tracking and trading |
| `WaterRules.kt`, `WarmthRules.kt`, `ShelterRules.kt`, `Jobs.kt` | Water, fire, clothes and building |
| `HealthRules.kt`, `SafetyRules.kt` | Healing, guarding, order and foresight |
| `LifeModeRates.kt` | The numbers of spec 4.8 and the tunable ones |

Rules worth knowing before a change:
- `canStart` says no when another day of the work would do nothing. Help for one day is wanted until it covers everyone; work that
  keeps something going (the hearth, prevention, foresight, trade) is done by one person a day.
- Almost all work is done for a settlement. Materials come out of its store: `CARRY` and `EXTRACT` have to have brought them there.
- A pending building is a `Job`. A settlement has one of an action at a time, and everyone builds at it.
- Nothing is kept from one day to the next outside `SimState`. `Tally` starts anew each day.
- `lifeModes` makes new rules on each call, so two simulations share nothing.
