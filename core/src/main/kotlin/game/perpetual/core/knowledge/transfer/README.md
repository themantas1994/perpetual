# knowledge/transfer

How knowledge passes on, is kept and is lost ([spec 5.7 to 5.11](../../../../../../../../../docs/spec/05-knowledge.md), and understanding
of [4.16](../../../../../../../../../docs/spec/04-humans.md)).

| | |
|---|---|
| Holds | `TransferSystem`, `teach`, `grant`, `forget`, `practise`, `nextLesson`, `learn`, `KnowledgeRates` |
| May use | `contracts`, `discovery` (`NodeRules`, `tagsInReach`), `world.WorldRates`, `humans.changeBond`, `behaviour.reachOf` (B2) through `DiscoveryParts` |
| Test with | `./gradlew :core:test`. `LossTest` is T-KNO-8; `TransferRunsTest` prints the time and the bytes of a tick |

## Who calls what
- `teach`, `nextLesson`, `practise` and `learn` take slots; `grant` and `forget` take a person's id.
- `teach` rolls one day's chance, and takes the tier from `Humans.action` of the teacher. `learn` rolls nothing: the caller does.
- `TransferSystem` runs after the people have worked. Imitation and reading are looked at on the day of a person's discovery check,
  the chance of reading being that of all 30 days at once.

## Rules where the specification leaves room
- A drawing is a record on stone of a node that can be seen. It is read without `writing` or a language.
- A flood takes 30 from a record once, on its first day. Fire, acid water and age are taken day by day.
- A soul holds its nodes while `waitingSince` is set: in the queue or in a womb.
- A digital record counts as holding its node only while power is within 5 tiles of it.
- A node that cannot be seen is never picked up without `speech`, by any path but discovery and a gift.
- Skills are whole numbers. A gain or loss below a point becomes a point by chance, from a number made of the day, the person and
  the node, so that a saved world goes on the same.

## Limits
- `EnvironmentSystem` has counted a fire down before this runs, so on the last day of a fire `fireDays` reads 0. A fire lit by
  lightning or by the player wears records one day less than it burns.
- The limit of 4,000 records is kept where records are written (`behaviour/modes/craft`).
- A record taken away by a command is not told of here. One whose condition is set to 0 is removed and told of on the next day.
