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
| `Chooser.kt`, `Journeys.kt` | A plan: purpose, action, target; for food what brings the most of it. Where to travel |
| `Needs.kt` | How much each purpose is needed |
| `Ability.kt` | Who can do what, and how well |
| `Day.kt`, `Neighbours.kt`, `Dangers.kt` | What a choice asks about everyone else, read once a day |
| `Walker.kt`, `WaysTo.kt`, `WaysHome.kt`, `StepMap.kt`, `JoinedLand.kt`, `Shore.kt` | Movement, and the ways round obstacles; home however far it is |
| `HomeSides.kt` | Which tiles by a home are on its side of the water |
| `Forage.kt`, `Gathering.kt`, `HomeGround.kt`, `Meals.kt`, `Drinking.kt`, `Upkeep.kt` | Food, water and mending |
| `TreeFacts.kt` | What is looked up in the tech tree all the time, as bit masks |
| `BehaviourRates.kt` | The tunable numbers |

Rules worth knowing before a change:
- Nothing is kept between ticks that `SimState` does not have, in effect: `Day`, the ways and the lists are read or searched anew each
  day, and the three things that stay (`StepMap`, `JoinedLand`, `HomeSides`) are compared with the land each morning and mended where
  that changed. `PeopleRunTest` checks that a fresh set of systems gives the same state.
- Everyone draws the same random numbers in the same order, whatever they need. Another order gives another history for a seed.
- `Humans.doing` holds yesterday's work until a person's turn comes. Nobody here calls `kill`; harm goes through `Humans.hurt`.
- A `ModeRule` must answer no in `canStart` when more of its work would be useless, or people do it for ever.
- A `ModeRule` leaves `foodDebt` alone: what a day of work adds to the store is noted here.
- 10,000 people have to fit in their share of a tick (spec 9.8). `PeopleSpeedTest` prints the time of a day in milliseconds and in steps
  of the speed gate, and guards against a time or an allocation of another order.

Rules that keep bands alive, each learnt from bands that died:
- Foragers leave 4 biomass of every plant on a tile, and nobody gets more food than half the biomass that can be taken.
- People drink at the start of their day and where their walk ends, whatever they walk for.
- Nobody is at home who could only reach it by going further than 5 tiles from it.
- The thirsty do not turn back if the way home comes to water about as soon, and a parched mother may go to water.
- Nobody who is driven by hunger or thirst avoids a place for what they remember of it.
- A known action for food is done only if it is expected to bring more than gathering (`ModeRule.food`). Beginners who hunted all day starved.
- The way home is never only "nearer": bands walked to and fro before a river until they died.
- Of ways of the same length the straighter one is taken, so `leadsOnFoot` checks the very way that a band walks.
- Whoever is on the way home eats of the store: a band takes it along.
- The parched see to water before anything but danger. With the gain for a trade, hunger weighed more, and whole bands ate beside a
  river until they died of thirst.
- Who is at the only shelter there is does other things, or nobody would ever make anything.
