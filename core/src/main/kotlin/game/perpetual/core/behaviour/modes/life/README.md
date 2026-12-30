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
| `Tally.kt` | The day: members, what was done, and where in the tree things are |
| `Kept.kt` | Answers kept by settlement, and the lists of members in order |
| `AnimalMap.kt`, `Fields.kt`, `Places.kt`, `FarSupply.kt`, `JobMap.kt` | Where animals, fields, sites, far goods and jobs are |
| `HarvestRule.kt`, `FarmRule.kt`, `HerdRule.kt`, `Plants.kt` | Food from the land |
| `StoreRules.kt`, `TradeRule.kt` | Preparing, preserving, carrying, tracking and trading |
| `WaterRules.kt`, `WarmthRules.kt`, `ShelterRules.kt` | Water, fire, clothes and building |
| `HealthRules.kt`, `SafetyRules.kt` | Healing, guarding, order and foresight |
| `LifeModeRates.kt` | The numbers of spec 4.8 and the tunable ones |

Rules worth knowing before a change:
- `canStart` says no when another day of the work would do nothing. Help for one day is wanted until it covers everyone.
- Some work is done by one person a day, for each action and settlement: tending the fire, prevention, foresight, trade,
  fortifying and keeping up wells and channels. Keeping them up restores their condition and never lowers their level; it starts
  once a kind of water work serves everyone, or has no place left. One in 20 of a settlement may track on a day, at least one.
- Wells and channels are counted apart, each against all who live there, whatever water nature gives. A well counts, and is
  dug, only in ground with moisture 10 or more.
- People fetch up to 10 tiles for fields, seeds, fertilising and tracking, and 20 for reshaping (T). Only `carry` goes further,
  to the whole of the reach, and then the carrier works at home.
- Almost all work is done for a settlement. Materials come out of its store: `CARRY` and `EXTRACT` have to have brought them there.
- A pending building is a `Job`. A settlement has one of an action at a time, and everyone builds at it.

## Speed
`canStart` and `target` are asked far more often than work is done, so they cost the same however large a settlement is, after the
first question of the day, and they allocate nothing.
- Nothing is kept from one day to the next outside `SimState`. What is found out is kept until the day ends (`Tally.stamp`), and
  changed at once by whatever these rules do to it. What other systems change in the middle of a day, such as a field of another
  kind of work, may be seen only the next day. The order of the patients is taken once a day.
- A new kept answer needs a place where it is forgotten or brought up to date. `SameAnswersTest` runs a month against a
  `Tally` that keeps nothing and must get the same; `LifeSpeedTest` prints time by mode and bytes.
- `lifeModes` makes new rules on each call, so two simulations share nothing.
