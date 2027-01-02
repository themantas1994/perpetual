# nature

Plants and animals ([spec 3](../../../../../../../../docs/spec/03-life.md)).

| | |
|---|---|
| Holds | `NatureSystem`, `NatureHandler`, `seedLife`, `setPlants`, `NatureRates`, the default species |
| May use | `contracts`, the functions of `world`, `behaviour.bestEffect` (assignment B2), `assets/data/species.json` |
| Built by | B1 |
| Test with | `./gradlew :core:test --tests '*nature*'` |

| File | Does |
|---|---|
| `PlantGrowth` | Growth, seeding, getting used to a region, extinction of plants |
| `AnimalLife` | A day of animals: energy, water, flight, food, breeding, death, herds |
| `Attacks` | Attacks on people |
| `DrinkMap` | Which water an animal on a tile drinks. Worked out again only when the water of the map changes |
| `SeedLife` | The life of a new world. Whoever makes the world runs the years of nature that follow |
| `NatureHandler` | The player's commands for species and animals |
| `SetPlants` | The rule of painting plants. `PaintHandler` calls it, so that undo can take it back |

- Nothing is kept between days that is not in `SimState`. The arrays in the classes are scratch space.
- Who is near whom is taken from where everybody stood in the morning. The dead leave their slots at the start and at the end of the
  system's day, never in the middle.
- Animals look for the tile with the best meal, but give up some of it for bearable warmth and for water. So they follow the seasons.
- `bestEffect` is asked only about people who know an ARM action and have an animal near them.
- A world without species gets them from `addDefaultSpecies`, called by `newSimulation`. A save of stage 1 has none.
