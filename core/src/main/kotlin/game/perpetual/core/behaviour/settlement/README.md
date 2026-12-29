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
- Nomads leave sooner than spec 4.4 says when their store runs out. At 30 in 100 of the plants a day of foraging feeds nobody.
- Most settlements look around or try to split on their own day of the month, so that no day has all the searches.
