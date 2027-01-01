# knowledge/phenomena

What happens that people can see and learn from: the 56 phenomena and their signs ([spec 5.3](../../../../../../../../../docs/spec/05-knowledge.md)).

| | |
|---|---|
| Holds | `PhenomenonSigns` (made for one state; reads and writes `SimState.signs`), `PhenomenaRates`; for `DiscoverySystem`: `LandSigns`, `PeopleSigns`, `DaySigns`, `Deeds` |
| May use | `contracts`, `world` (`effectiveWarmth`, `effective`, `materialAt`, `WorldRates`), `behaviour.reachOf` (B2) through `DiscoveryParts` |
| Test with | `./gradlew :core:test`. `ScenesTest` has a scene for every sign raised here, with its frequency and each of its conditions taken away |

- `DiscoverySystem` runs these after people have worked, so `Humans.doing` is what they did today.
- Fire, flood, wind and cold are looked at every day. The rest of the land has its turn every 10 days, block by block, with the chance of
  all 10 days at once.
- A block that shows a sign already is not looked at again for it in the same window of 30 days. `pestSwarm` and `smokeIllness` also do
  harm, so they go on.
- `fireDays` is 0 on a fire's last day, and plants burn before this runs. So `cookedByFire` mostly shows on the evening a tile catches
  fire. A tile that lightning lights burns on the same day, and is judged by what is left on it.
- "Beside" (`lightBent`, `lodestonePull`) is where a person stands. "In store" is the store of the person's settlement while they are within
  5 tiles of its home.
- The store holds one kind of food. `ashAndFat` takes hides in the store, or a member who hunted or herded today, as the sign that some
  of it comes from animals.
