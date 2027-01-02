# paint

Painting land, water and plants, the laws of land and water and those of the air, and undo (spec 2.12 and 8.1).

| | |
|---|---|
| Holds | `PaintHandler` |
| May use | `contracts`, `nature.setPlants` |
| Spec | [02-world](../../../../../../../../../docs/spec/02-world.md), [08-god-powers](../../../../../../../../../docs/spec/08-god-powers.md) |
| Built by | A4 |
| Test with | `./gradlew :core:test` |

The list of strokes to undo is not saved. Strokes of land, water and plants are in it together. Taking back a stroke of plants changes
nothing but the plants.
