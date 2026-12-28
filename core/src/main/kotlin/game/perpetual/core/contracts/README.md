# contracts

Shared types and signatures. Only the overseer changes them.

| | |
|---|---|
| Holds | Types used by every package |
| May use | nothing |
| Spec | [13-contracts](../../../../../../../../docs/spec/13-contracts.md) |
| Built by | W0 |
| Test with | `./gradlew :core:test` |

## Good to know
- Slots: `Humans` and `Animals` hold one person or animal per slot. `add` gives a cleared slot, `remove` moves the last one into the
  gap, so a slot number is only good until the next removal. Ids are never reused; `Humans.slotOf(id)` finds the slot.
- `-1` means none in every field that holds an id, a tile, an action, a purpose, a strain or a due date.
- `SimState` makes empty arrays of the right size. `generateWorld` and `makeState` (test fixtures) fill them.

**Status:** complete for stage 1. A change goes through the overseer, together with spec 13.
