# 0002. Test phone and tile editing

**Date:** 2026-12-28. **Decided by:** the user.

## Decisions
- Speed tests run on a Samsung Galaxy S22 Ultra, European model. The `speed` build has a screen that runs the first gate, so no
  computer is needed.
- Tiles can be edited (moisture, soil fatigue, pollution) with a new command, `EditTile`. The player has to turn it on, so that it
  costs nothing when off. It is built in wave 2 (B13, B14).
- A value can be held. Held tiles are a list that `EnvironmentSystem` (A3) reapplies once a day; with no held tile it costs nothing.
