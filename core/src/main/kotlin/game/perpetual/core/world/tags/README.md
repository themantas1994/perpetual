# world/tags

Which tiles supply each resource tag, and how far the nearest one is ([spec 2.13](../../../../../../../../../docs/spec/02-world.md)).

| | |
|---|---|
| Holds | `DistanceResourceIndex` |
| May use | `contracts`, `world/rules` |
| Test with | `./gradlew :core:test` |

- Ask `mask(tile, reach)` whether something is within reach. `distance` is capped at 255, which on a 256-side map is also a real
  distance, so it cannot tell a far source from none.
- The supply is kept in `SimState.supply`, and `restore` works out the distances from that alone.
