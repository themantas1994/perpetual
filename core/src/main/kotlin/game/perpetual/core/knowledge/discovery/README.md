# knowledge/discovery

What people have seen, handled and lived through, and what they find out from it ([spec 5.2, 5.4 to 5.6](../../../../../../../../../docs/spec/05-knowledge.md)).

| | |
|---|---|
| Holds | `DiscoverySystem`, `meetsNeeds`, `lookAround`, `handle`, `meet`, `DiscoveryRates`; inside: `NodeRules` (the tree in arrays), `Company` (who lives and stands where today) |
| May use | `contracts`, `phenomena`, `world.effective` and `materialAt`, `behaviour.reachOf` and `needFor` (B2) through `DiscoveryParts` |
| Test with | `./gradlew :core:test`. `DiscoveryRunsTest` prints the time and the bytes of a tick |

- Each day: the signs of `phenomena`, the fading of study, then the 30-day check of a thirtieth of the people (`slot % 30`). Someone away
  from the world, or with health 0, is passed over until their next turn.
- The check also calls `lookAround`, so that land painted around someone who never moves is seen.
- `bestSeen` and `bestHandled` are tenths, rounded down: 5.99 is not 6. What was handled counts as seen.
- `meetsNeeds` does not ask whether the person knows the node.
- `groupYears` counts those who live in a settlement of 4 or more, or stand in a block with 3 others.
- Whoever teaches or grants a node (`transfer`) sets `firstKnown` for it as well.
