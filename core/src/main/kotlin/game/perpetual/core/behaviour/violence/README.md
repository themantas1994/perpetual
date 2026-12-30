# behaviour/violence

Disputes, fights and food raids ([spec 4.14](../../../../../../../../../docs/spec/04-humans.md)). There is no larger war system.

| | |
|---|---|
| Holds | `ViolenceSystem`, `ViolenceRates` |
| May use | `contracts`, `humans.bondBetween` and `changeBond` (B8), `behaviour.bestEffect` (B2), through `ViolenceParts` |
| Test with | `./gradlew :core:test` |

- A fight hurts through `hurt(…, VIOLENCE, …)` and raises an `INJURY` event for each of the two. `MemorySystem` makes the memories.
- A dispute is between an adult of the settlement and another adult in the same block, of any settlement.
- A raid pairs up to 20 of the strongest adults on each side, one against one, at the home of the raided. The side with more total
  power takes the food.
