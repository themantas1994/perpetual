# behaviour/settlement

What a settlement does as a whole at the end of the day
([spec 4](../../../../../../../../../docs/spec/04-humans.md), 4.4, 4.8, 4.9 and 4.16).

| | |
|---|---|
| Owns | `SettlementSystem` |
| May use | `contracts`, figures from `world/rules`, `behaviour/choice` |
| Built by | B2 |
| Test with | `./gradlew :core:test --tests '*behaviour*'` |

| File | Holds |
|---|---|
| `SettlementSystem.kt` | The order of the day, languages, and jobs that are over |
| `Founding.kt`, `Families.kt` | Founding, joining, splitting, moving and ending. Who leaves together |
| `SiteSearch.kt` | What a place is worth, and the best one that can be walked to |
| `Stores.kt` | What spoils and ferments, tools, the hearth, days of hunger |
| `Homes.kt`, `Sites.kt` | Who sleeps where. Fields, homes and walls as they age |
| `SettlementRates.kt` | The tunable numbers |

Rules worth knowing before a change:
- It runs after `BehaviourSystem` and turns the help of the day (`Settlement.turnDay`), so what people work at counts tomorrow.
- A place is judged by what people can gather on foot from it, not by what grows there. Bands starved beside food across a river.
  What foragers leave standing does not count, a new home is at most 5 tiles on foot from its founders, and a place that takes more
  than 64 steps to walk to is passed over.
- A settlement without fields that has nothing in store and little around it leaves even its buildings: bands that had put up a store
  starved beside it. Those whom the heat harms leave too.
- More than 6 dry tiles on the way cost lives at each crossing, so what is behind them has to be twice as good.
- Most settlements look around or try to split on their own day of the month, so that no day has all the searches.
