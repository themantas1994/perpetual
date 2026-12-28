# world/rules

One day of weather, water, air and fire, and the figures other parts read from the map ([spec 2](../../../../../../../../../docs/spec/02-world.md)).

| | |
|---|---|
| Holds | `EnvironmentSystem`, `canBreathe`, `canBurn`, `fuelAt`, `poisonAt`, `growthFactor`, `effectiveWarmth`, `waterHarm`, `ignite`, `WorldRates` |
| May use | `contracts`, `behaviour.reachOf` (assignment B2) |
| Test with | `./gradlew :core:test` |

- `fireDays`, `floodDays` and `droughtDaysLeft` are days **left**. A system that runs after this one reads 0 on the last day.
- `ignite(..., byPerson = true)` is for a person's fire only. Lightning and the player's fires are natural.
- `growthFactor` is the same for every species. A species' warmth range, and dry scrub's own wetness, are for `nature`.
