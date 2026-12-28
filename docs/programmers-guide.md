# Programmer's guide

No code exists yet. This is the intended shape.

- `core` is the simulation. It has no Android code and is tested on a computer.
- `app` shows the world and sends the player's commands to `core`.
- `tools` runs `core` from the command line. `benchmark` measures it on a phone.
- `assets` holds data and art.

Each folder has a README. The full layout is in [spec 14](spec/14-repository.md) and the shared types in [spec 13](spec/13-contracts.md).
