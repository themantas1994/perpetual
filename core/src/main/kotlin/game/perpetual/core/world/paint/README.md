# paint

Painting land and water, their laws and those of the air, and undo (spec 2.12 and 8.1).

| | |
|---|---|
| Holds | `PaintHandler` |
| May use | `contracts` |
| Spec | [02-world](../../../../../../../../../docs/spec/02-world.md), [08-god-powers](../../../../../../../../../docs/spec/08-god-powers.md) |
| Built by | A4 |
| Test with | `./gradlew :core:test` |

The list of strokes to undo is not saved. Plant strokes belong to `NatureHandler` and are not in it.
