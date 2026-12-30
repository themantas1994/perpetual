# humans/life

Needs, birth, ageing, death and the cap of 10,000 (B5).

| File | Holds |
|---|---|
| `LifecycleSystem.kt` | The daily system: needs, harm, accidents, health, old age, deaths, births, conceptions |
| `Life.kt` | `createHuman`, `kill`, `PopulationCap`, `conceptionFactor` |
| `Birth.kt` | Conception, the day of birth, the unborn of a mother who dies |
| `PlaceFounders.kt` | `placeFounders` (spec 2.11, step 7) |
| `LifeCalls.kt` | The functions of other modules used here, so that tests can stand in |
| `LifecycleRates.kt` | The tunable numbers |

Spec: [04-humans](../../../../../../../../../docs/spec/04-humans.md), 4.3 and 4.11 to 4.12.

Rules worth knowing before a change:
- During a tick only `LifecycleSystem` calls `kill`, which moves slots. Everyone else calls `Humans.hurt`.
- Every new person takes a place reserved with `PopulationCap.tryReserve` first.
- A death by old age happens only here; a Perpetual (with a soul) never dies of it.

Read where the spec is silent or short (change these in one place if the answer is another):
- At home means within 5 tiles of one's home site or settlement home. Sleep also comes to someone who did nothing that day or has
  no home.
- Harm from a full fatigue or social need is recorded as `ACCIDENT`, as no cause of death is named after them.
- A bonded pair without a partnership: a bond above 40, not family, the man without a partner.
- At childbirth the healer's factor is `1/(1 + 0.3 x E)`, as for the sick.
- Heavy work: hunting, farming, carrying, wells and channels, building homes and roads, reshaping, extracting and smelting.

Test with `./gradlew :core:test`.
