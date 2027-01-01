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
- One pupil learns from one teacher a day, and nobody under 2, as no node is open before that. `TALK` weighs the teacher's bonds
  and 24 others near them: children first, then the strongest bond, and the first of these who has something to learn is taught.
  Those who listen have company. `CLASS` teaches up to 5 x E of them. The others looked at change with the teacher and the day, so
  that people who have nothing left to learn never hide one who has.
- A vehicle or vessel needs its materials within reach to set out. Whoever is on the water, and not on a bridge, goes on with
  what they know and are old enough for.
- A drawing is on stone, made paper is paper, and what is stamped, set, printed or photographed is print. Writing is digital only
  by one who knows computing while power is within reach of the home; else on paper if they know it, else on clay.
- `RECORD` keeps one job for each action in a settlement: 10 writer-days over E, then whoever finishes writes their best skill.
- A workshop or school appears with the first `smelt`, `fireClay`, `runFactory`, `school` or `archive`, and adds a fifth from the
  next day of work: workshops to `SMELT`, `FACTORY` and `fireClay`, schools to `CLASS` and `RECORD`.
- A road goes to the nearest neighbour, else 10 tiles out of the village each way. A settlement crosses one water and one ridge.
  A tile where somebody else has just begun to build is passed over.
- A `SPACE` crew are the last three who worked at the mission on the day it ends. A success is a kept `JOURNEY` whose tag is the
  action, because there is no event kind of its own.

## Asks of others
`CraftParts` is the one door to `effect`, `reachOf`, `canDo`, `learn`, `handle`, `nextLesson` and `teach`. The travel functions do
not ask `canDo`: they are called for many people every day, so they look up the tags once a call, with `tagsInReach` of
`core.knowledge` (spec 5.5), and test each action against them.
