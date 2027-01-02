# core

The simulation, in plain Kotlin with no Android code.

| | |
|---|---|
| Holds | One package per part of the game, under `src/main/kotlin/game/perpetual/core/` |
| May use | Nothing from Android |
| Spec | [13-contracts](../docs/spec/13-contracts.md) |
| Built by | W0 and the assignments of each package |
| Test with | `./gradlew :core:test` |
| Test helpers | `src/testFixtures/`: `makeWorld`, `makeState`, `makeHuman`, `makeContext`, `fixtureTree`, `makeFullState`, `stateHash` |

A function belongs to the package that spec 13.1 names, also when its file is in a subfolder: `world/rules/` and `world/generate/` are
both `game.perpetual.core.world`.

Only calls that Java 8 has compile here, because Android 10 lacks many newer ones. The tests may use Java 17.

The files in `assets/data/` are packed into this module. Read one with `SimState::class.java.getResourceAsStream("/tech-tree.json")`.

**Status:** stages 1 and 2 work: `contracts`, `engine`, `world`, `nature`, `save`, `knowledge/tree`, and `inspect` for tiles.
`src/test/.../integration` runs them as the app does. `humans`, `behaviour/violence`,
`knowledge/phenomena` and `knowledge/discovery` are built and wait for J3. Everything else is a stub that throws `NotImplementedError` with the id of the assignment that builds it.
