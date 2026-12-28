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
- `MemorySystem` alone turns events into memories. Witnesses are people in the same block; for a disaster, people within its radius.
- Ordinary people keep 100 memories, and the lightest go first. A living Perpetual keeps all of them. A soul keeps 1,000.
- Bonds are kept in both directions. Each side changes its own entry by the same amount, so the two stay equal.
- Each tick looks up every living person's `Mind` once. The lookups go through `SimState.minds`, which boxes an Int each time.
