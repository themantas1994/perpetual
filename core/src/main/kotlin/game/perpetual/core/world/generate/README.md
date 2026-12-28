# generate

Makes the land and water of a new world: steps 1 to 5 of spec 2.11.

| | |
|---|---|
| Holds | `generateWorld`, the default materials, the numbers in `GenerationRates` |
| May use | `contracts`, `createRng`, `assets/data/materials.json` |
| Spec | [02-world](../../../../../../../../../docs/spec/02-world.md) |
| Built by | A4 |
| Test with | `./gradlew :core:test` |

Seeding life (step 6) and placing founders (step 7) are done by others.
