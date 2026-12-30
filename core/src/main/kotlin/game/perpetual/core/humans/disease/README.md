# humans/disease

Sickness that passes between people, the lung illness of bad air, and epidemics ([spec 4.13](../../../../../../../../../docs/spec/04-humans.md)).

| | |
|---|---|
| Holds | `DiseaseSystem`, `startStrain`, `infect`, `DiseaseRates` |
| May use | `contracts`, `world.waterHarm` |
| Test with | `./gradlew :core:test` |

- Death is `hurt(slot, DISEASE, 1000f)`; `LifecycleSystem` ends the life.
- A strain that nobody carries at the end of the day is removed, so `startStrain` must be followed by `infect` in the same tick.
- Output of the sick (x 0.5) belongs to `behaviour`; the health that does not come back while sick belongs to `humans.life`.
- A person who is away neither catches nor passes on anything.
