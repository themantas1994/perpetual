# memory

Memories and bonds: what people remember, who they are bonded to, partners, and how bonds drift.

| | |
|---|---|
| Holds | `MemorySystem`, `remember`, `feelingAt`, `changeBond`, `bondBetween`, `MemoryRates`, the starting weights of 4.15 |
| May use | `contracts` |
| Spec | [04-humans](../../../../../../../../../docs/spec/04-humans.md) 4.10, 4.15, 4.17; [07-perpetuals](../../../../../../../../../docs/spec/07-perpetuals.md) 7.1, 7.4 |
| Built by | B8 |
| Test with | `./gradlew :core:test` |

## Good to know
- `MemorySystem` alone turns events into memories. Witnesses, and those who remember a lost record or lost knowledge, are the people in the same block; for a disaster, the people within its radius.
- Ordinary people keep 100 memories, and the lightest go first; they fade once a year, on a day counted from their birth. A Perpetual, living or as a soul, keeps every memory with its weight.
- A bond is held by both people with the same strength. Whatever adds, changes or drops one does it on both sides: use `changeBond`, never one list alone.
- Drift, chance encounters and partnerships come in turns, every 8th tick with 8 days of effect: a whole settlement together, or one person with no settlement.
- `kill` leaves the dead person's `Mind` in `SimState.minds`. `MemorySystem` reads their bonds, ends each one on the other side and then removes the mind. To ask whether someone is alive, use `humans.slotOf(id)`, never `minds`.
