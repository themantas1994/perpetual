# Perpetual: full specification

Version 1.0, 2026-12-28. For the agents who build the game and the overseer who checks them. It replaces the browser version of the build plan and turns the approved game plan into exact rules.

**Status:** written, not built. Nothing here has been run on a phone. See [16](16-decisions-and-open-items.md) for what the user should check.

| File | Contents |
|---|---|
| [01-overview](01-overview.md) | Goals, non-goals, limits, glossary |
| [02-world](02-world.md) | Grid, materials, deposits, water, air, fire, weather, generation, painting, resource tags |
| [03-life](03-life.md) | Plants, animals, adaptation, the 20,000 cap |
| [04-humans](04-humans.md) | People, needs, choices, the twelve purposes, families, birth, death, disease, memory, language |
| [05-knowledge](05-knowledge.md) | Node format, phenomena, discovery, teaching, skill, records, loss |
| [06-tech-tree-corrections](06-tech-tree-corrections.md) | Every change to the tree, with reasons and what was checked |
| [07-perpetuals](07-perpetuals.md) | Souls, rebirth, edge cases |
| [08-god-powers](08-god-powers.md) | Every command and refusal reason |
| [09-android](09-android.md) | Platform, modules, threads, drawing, saving, budgets, heat, Play |
| [10-ui](10-ui.md) | Screens, gestures, sizes, accessibility, first run, strings |
| [11-determinism-errors-settings](11-determinism-errors-settings.md) | Randomness, errors, settings, logging |
| [12-testing](12-testing.md) | Tests, long runs, speed gate, acceptance per stage |
| [13-contracts](13-contracts.md) | Shared Kotlin types and signatures |
| [14-repository](14-repository.md) | Folders, names, documents, labels, templates, CI, licence options |
| [15-build-plan](15-build-plan.md) | Assignments, models, efforts, review and escalation |
| [16-decisions-and-open-items](16-decisions-and-open-items.md) | Decisions to check, open questions, unverified items |
| [data/tech-tree.json](data/tech-tree.json) | The corrected tree: 323 nodes, 241 actions |

## How to read it
- `13` wins on names and types, `06` and the data file on tech requirements, `02`–`05` and `07` on behaviour. If two parts disagree, stop and tell the overseer.
- **(T)** marks a tunable starting value. In 02, 03, 04, 05 and 07, every rate, chance and amount that is not a limit in [1.6](01-overview.md) or a threshold in `Limits` is tunable, marked or not. Put it in that system's `Rates` object.
- "Default" means the player can change it.
