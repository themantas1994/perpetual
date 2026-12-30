# Mode rules: travel, making, records, teaching, study and power

`craftModes` holds one `ModeRule` for each mode from `CROSS_WATER` to `ELECTRIC` (spec 4.8). `landSpeedFactor`, `waterSpeed` and
`waterRange` tell the walker how far people get. The files stand in `behaviour/modes/craft/` in package `behaviour.craft`, so that
nothing here can clash with the rules of the other half. Every number is in `CraftRates`; those marked (T) are not in the spec.

## How the rules behave
- `canStart` and `target` change nothing. What costs a search is looked up once a day and kept in `CraftDay`, in arrays that are
  used again. A run with every answer looked up anew comes out the same (`KeptAnswersTest`).
- Work for a settlement needs one. Study, teaching and travel do not.
- Materials come from the store. Wood, stone, fibre, hide and clay that it lacks are gathered by hand within reach, as wood for a
  hearth is. Metals, coal and oil come from the store alone.
- `EXTRACT` picks the good that the store has least of. Past 5 units a member only one a day goes on with each action. Only
  minerals raise `mined`. Deposits are taken until the tile is empty.
- One a day in each settlement: each `LEDGER`, `LINK` and `BROADCAST` action, running the power works with each action, and the
  compass and the map. So one of each goes on for good, and the others do something else.
- One pupil learns from one teacher a day. `TALK` takes children first, then the strongest bond; those who listen have company.
- `RECORD` keeps one job for each action in a settlement: 10 writer-days over E, then whoever finishes writes their best skill.
- A workshop or school appears with the first `smelt`, `fireClay`, `runFactory`, `school` or `archive`, and adds a fifth from the
  next day of work: workshops to `SMELT`, `FACTORY` and `fireClay`, schools to `CLASS` and `RECORD`.
- A road goes to the nearest neighbour, else 10 tiles out of the village each way. A settlement crosses one water and one ridge.
- A `SPACE` crew are the last three who worked at the mission on the day it ends. A success is a kept `JOURNEY` whose tag is the
  action, because there is no event kind of its own.

## Asks of others
`CraftParts` is the one door to `effect`, `reachOf`, `canDo`, `bestEffect`, `learn`, `handle`, `nextLesson` and `teach`.
