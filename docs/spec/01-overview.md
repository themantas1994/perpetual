# 1. Overview

## 1.1 What it is
**Perpetual** (working title) is a native Android god-simulation. The player makes a small 2D world, fills it with life and people, then watches or changes anything. There is no win or lose state. Technology arises only from what people see, do and are taught.

## 1.2 Goals
| # | Goal | Proved by |
|---|---|---|
| G1 | Everything that can be inspected can be altered, at any time | Command coverage test (12, T-GOD-1) |
| G2 | Every property of land, water and air changes something visible | Consequence tests (12, T-CON) |
| G3 | Every human is unique | Gene uniqueness test (T-HUM-2) |
| G4 | Nothing beyond animal instinct happens without its tech node | Action-gate test (T-KNO-1) |
| G5 | Living humans plus unborn children never exceed 10,000 | Cap tests (T-HUM-5) |
| G6 | A tech node opens only where its resources really exist | Resource tests (T-KNO-3) |
| G7 | Perpetuals carry memory across lives; ordinary people do not | T-PER |
| G8 | Runs on a mid-range phone at 30 game days per second with 10,000 people (target, unmeasured) | Benchmark gate (12.5) |

## 1.3 Non-goals
Multiplayer; 3D; realistic chemistry; AI-written dialogue; quests or scoring; accounts, ads, purchases, analytics or any network use; iOS or desktop release (the desktop command-line runner is a test tool only); running the simulation while the app is in the background.

## 1.4 Rules that hold everywhere
1. **A property that affects nothing is not added.**
2. **Every human action is an instinct or is allowed by a tech node.** There is no third kind.
3. **A prerequisite or alternative enters the tech tree only if it is realistic**, never to open a blocked path. Some worlds never reach some nodes. That is correct.
4. Tech requirements name properties, deposits or tags, never material names, so player-made materials work.
5. One tick is one game day. One year is 365 days.
6. Numbers marked **(T)** are tunable starting values chosen for balance. They have not been tested. Each system keeps its tunables in one Kotlin object named `<System>Rates`.

## 1.5 The eleven instincts
`eat, drink, sleep, move, shelterNatural, flee, fightBody, mate, careForYoung, callOut, imitate`

## 1.6 Hard limits (`Limits`)
| Name | Value |
|---|---|
| `MAX_HUMANS` (living plus unborn) | 10,000 |
| `TAPER_FROM` | 8,000 |
| `MAX_ANIMALS` | 20,000 |
| World side | 128, 192 or 256 tiles (default 192) |
| `DAYS_PER_YEAR` | 365 |
| Maximum age | 108.0 to 132.0 years, set per person |
| Ordinary memories kept | 100 |
| Materials / water bodies | 200 / 200 |
| Plant species / animal species | 24 / 40 |
| Settlements | 512 |
| Written records | 4,000 |

## 1.7 Glossary
| Term | Meaning |
|---|---|
| Tile | One map square. Index = `y * width + x`. Distance is Chebyshev: `max(|dx|, |dy|)` |
| Block | 8×8 tiles |
| Material | A kind of land with properties. Every land tile has exactly one |
| Deposit | A mineral a material can contain, richness 0–10 |
| Water body | A named set of water tiles sharing one chemistry |
| Site | One building or works on a tile |
| Settlement | A group of people sharing a home tile and stores |
| Node | One entry in the tech tree |
| Exposure | Something a person has seen, handled or done. Kept for life |
| Phenomenon | A named event or sight that counts as an exposure |
| Experience | A counted exposure, such as years in a group |
| Resource tag | A named thing that can be within reach, such as `iron` |
| Reach | How far away, in tiles, a resource still counts as present |
| Skill | 0–100, per known node |
| Purpose | One of the twelve reasons for acting |
| Mode | The rule that turns an action into numbers |
| Perpetual | A human with a soul that is reborn |
| Soul | What survives a Perpetual's death: memories, nodes, skills, exposures |
| Command | A change made by the player |
| Core | The simulation module, with no Android code |
