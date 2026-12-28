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
  gap, so a slot number is only good until the next removal. Ids are never reused; `slotOf(id)` finds the slot.
- `-1` means none in every field that holds an id, a tile, an action, a purpose, a strain or a due date.
- Harm goes through `Humans.hurt`, which keeps the cause. During a tick only `LifecycleSystem` lets people die.
- Help for a whole settlement goes through `Settlement.raise` and works from the next day (`Aid`).
- `SimState` makes empty arrays of the right size. `generateWorld` and `makeState` (test fixtures) fill them.

**Status:** complete for all stages, as far as the plan shows. A change goes through the overseer, together with spec 13.
