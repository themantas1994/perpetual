# behaviour/choice

One day of every person's life: they eat, drink, choose a purpose, go there and work
([spec 4](../../../../../../../../../docs/spec/04-humans.md), 4.3 to 4.7).

| | |
|---|---|
| Owns | `BehaviourSystem`, `ModeRule`, `canDo`, `effect`, `bestEffect`, `reachOf`, `needFor` |
| May use | `contracts`, figures from `world/rules`, and through `OtherParts` what other folders build |
| Built by | B2 |
| Test with | `./gradlew :core:test --tests '*behaviour*'` |

| File | Holds |
|---|---|
| `BehaviourSystem.kt` | The day of a person, and the work and instincts of it |
| `Chooser.kt`, `Journeys.kt` | A plan: purpose, action, target. Where to travel |
| `Needs.kt` | How much each purpose is needed |
| `Ability.kt` | Who can do what, and how well |
| `Day.kt`, `Neighbours.kt`, `Dangers.kt` | What a choice asks about everyone else, read once a day |
| `Walker.kt`, `WaysTo.kt`, `JoinedLand.kt`, `Shore.kt` | Movement, and the ways round obstacles |
| `Forage.kt`, `Gathering.kt`, `HomeGround.kt`, `Meals.kt`, `Drinking.kt`, `Upkeep.kt` | Food, water and mending |
| `TreeFacts.kt` | What is looked up in the tech tree all the time, as bit masks |
| `BehaviourRates.kt` | The tunable numbers |

Rules worth knowing before a change:
- Nothing is kept between ticks that `SimState` does not have. `Day`, the ways and the lists are read or searched anew each day.
- Everyone draws the same random numbers in the same order, whatever they need. Another order gives another history for a seed.
- `Humans.doing` holds yesterday's work until a person's turn comes. Nobody here calls `kill`; harm goes through `Humans.hurt`.
- A `ModeRule` must answer no in `canStart` when more of its work would be useless, or people do it for ever.
- A `ModeRule` leaves `foodDebt` alone: what a day of work adds to the store is noted here.
- 10,000 people have to fit in their share of a tick (spec 9.8). `PeopleSpeedTest` prints the time of a day and guards what it allocates.
