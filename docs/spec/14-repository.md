# 14. Repository

"Mimics" names the reference repository (see [research-review](../research/research-review.md)) whose **structure** is followed. No code or art is copied from any of them.

## 14.1 Folder tree
```
perpetual/                       The game. One repository, four Gradle modules
├── .github/                     GitHub settings
│   ├── ISSUE_TEMPLATE/          Forms: bug, feature, balance, tech-tree
│   ├── workflows/               CI: check, instrumented, nightly
│   ├── CODEOWNERS               Who reviews what
│   ├── labels.yml               The label set in 14.5
│   └── pull_request_template.md
├── app/                         Android shell: screens, map drawing, session
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/game/perpetual/app/
│       │   │   ├── session/     Simulation thread, saving, speed
│       │   │   ├── map/         OpenGL drawing and gestures
│       │   │   ├── screens/     One package per screen
│       │   │   │   ├── home/      Start screen and saved worlds
│       │   │   │   ├── newworld/  World set-up and preview
│       │   │   │   ├── world/     Main screen, speed bar, tools
│       │   │   │   ├── inspector/ Look at and edit anything
│       │   │   │   ├── chronicle/ History of the world
│       │   │   │   ├── people/    List and search of people
│       │   │   │   ├── tree/      Tech tree lists and node page
│       │   │   │   ├── laws/      Air, water, materials, species
│       │   │   │   ├── settings/  Options
│       │   │   │   └── help/      Help and first-run steps
│       │   │   ├── ui/          Theme and shared controls
│       │   │   ├── settings/    Stored options
│       │   │   └── logging/     Log file and error report
│       │   └── res/             Strings, icons, themes, backup rules
│       ├── test/                Unit tests on the computer
│       └── androidTest/         Tests on a phone or emulator
├── core/                        The simulation. Plain Kotlin, no Android
│   └── src/
│       ├── main/kotlin/game/perpetual/core/
│       │   ├── contracts/       Shared types (13). Overseer only
│       │   ├── engine/          Tick loop, randomness, snapshots
│       │   ├── save/            Save format and migrations
│       │   ├── world/           Land, water, air, fire, weather, generation, tags
│       │   ├── nature/          Plants and animals
│       │   ├── humans/          Genes, names, needs, birth, death, disease, memory
│       │   ├── behaviour/       Choosing, modes, settlements
│       │   ├── knowledge/       Tech tree and everything about knowing
│       │   │   ├── tree/        Loading and checking the tree
│       │   │   ├── phenomena/   What raises each sign
│       │   │   ├── discovery/   Finding things out
│       │   │   └── transfer/    Teaching, skill, records, loss
│       │   ├── perpetual/       Souls and rebirth
│       │   ├── god/             Player commands
│       │   └── inspect/         Descriptions for the inspector
│       ├── test/                Unit and integration tests
│       └── testFixtures/        Small worlds and people for tests
├── tools/                       Command-line runs: soak, balance, tree check, desktop speed
├── benchmark/                   Speed tests on a real phone
├── assets/                      Game data and art, outside the code
│   ├── data/                    tech-tree, materials, species, names (JSON)
│   └── sprites/                 Original art and its source files
├── docs/                        All documents
│   ├── spec/                    This specification
│   ├── research/                Research and its review
│   ├── archive/                 Earlier plans, kept for history
│   ├── decisions/               One short file per decision (0001-title.md)
│   ├── benchmarks/              Measured speed results
│   └── programmers-guide.md     How the code fits together
├── gradle/                      Wrapper and libs.versions.toml
├── scripts/                     Small helper scripts used by CI
├── .editorconfig  .gitattributes  .gitignore
├── build.gradle.kts  settings.gradle.kts  gradle.properties  gradlew  gradlew.bat
├── CHANGELOG.md  CONTRIBUTING.md  CODE_OF_CONDUCT.md  SECURITY.md  CLAUDE.md
├── LICENSE                      Added when the user chooses (14.7)
└── README.md
```

| Choice | Mimics |
|---|---|
| One package per game idea (`world`, `nature`, `humans`…) and one per screen | watabou/pixel-dungeon (`actors`, `levels`, `plants`, `scenes`, `windows`) |
| Simulation apart from the platform shell | dalerank/caesaria-game |
| `app/src/{main,test,androidTest}` | chiuki/friendspell |
| `assets/` at the root for data and art | google/pienoon, google/zooshi (4 of 10 do this) |
| `docs/` with a programmer's guide, `CONTRIBUTING` | google/pienoon, google/zooshi |
| README and licence at the root (10 of 10), `.gitignore` (9 of 10), Gradle wrapper (4 of 10), test folders (4 of 10) | Most of the ten |
| `.github/`, labels, templates, changelog, decisions, benchmarks, `tools/`, version catalogue | **None of the ten.** Our own design |
| Not copied: Ant and Eclipse files, committed libraries, IDE files or build output | |

`:core` packages `assets/data/*.json` as main resources, and the app, the tests and `:tools` read them from there, so there is one copy.

## 14.2 Names
- Kotlin official style, 4 spaces, lines to 140. Types `PascalCase`, functions `camelCase`, constants `UPPER_SNAKE`.
- Files are named after their main type. A file over 400 lines is split.
- Systems end in `System`, tunables in `Rates`, command handlers in `Handler`, screens in `Screen`, tests in `Test`.
- Data ids: lower case with hyphens for nodes, `camelCase` for actions, tags and phenomena.
- Android resources: `screen_part_meaning`, for example `inspector_button_heal`.
- British spelling in documents and screens; code names use `colour` too.

## 14.3 Documents
- **Root README:** what it is, screenshot, status, how to build, run and test, folder map, links to the spec, licence.
- **README in each of** `app`, `core`, `tools`, `benchmark`, `assets`, `docs`, and each `core` package folder: purpose in one sentence, what it owns, what it may use, main types, how to test it. At most one page.
- **CONTRIBUTING:** set-up (JDK 17, Android SDK 37), branch and commit rules, tests to run, how to propose a tech node (must give a realistic reason and source), rule on not copying others' code or art.
- **CHANGELOG:** Keep a Changelog layout: `Unreleased` then versions, with Added, Changed, Fixed, Removed, Balance.
- **SECURITY:** how to report a problem privately. **CODE_OF_CONDUCT:** Contributor Covenant, contact to be filled by the user.
- **CLAUDE.md:** short rules for agents: read the spec, own only your files, no `kotlin.random` in core, tests first.

## 14.4 .gitignore
```
.gradle/
build/
local.properties
.idea/
*.iml
.kotlin/
captures/
.externalNativeBuild/
.cxx/
*.apk
*.aab
*.jks
*.keystore
keystore.properties
*.log
*.ppw
!core/src/test/resources/saves/*.ppw
.DS_Store
Thumbs.db
/tools/out/
```

## 14.5 GitHub labels (exact set)
| Name | Colour | Meaning |
|---|---|---|
| `type: bug` | `D73A4A` | Something behaves wrongly |
| `type: feature` | `1D76DB` | New behaviour |
| `type: balance` | `FBCA04` | Numbers need tuning |
| `type: tech-tree` | `8E44AD` | A node, requirement or its realism |
| `type: performance` | `E67E22` | Speed, memory, heat |
| `type: docs` | `0075CA` | Documents only |
| `type: test` | `BFD4F2` | Tests only |
| `type: chore` | `CFD3D7` | Build, CI, tidying |
| `area: world` | `0E8A16` | Land, water, air, fire, weather, generation |
| `area: nature` | `2ECC71` | Plants and animals |
| `area: humans` | `C2A077` | Needs, behaviour, birth, death, memory |
| `area: knowledge` | `5319E7` | Discovery, teaching, records |
| `area: perpetual` | `D4AF37` | Souls and rebirth |
| `area: god` | `B60205` | Player powers |
| `area: ui` | `F9A8D4` | Screens, map, gestures, accessibility |
| `area: engine` | `34495E` | Ticks, randomness, saves |
| `area: android` | `3DDC84` | Lifecycle, build, Play |
| `priority: critical` | `7F0000` | Data loss, crash or a hard limit broken |
| `priority: high` | `E11D21` | Blocks a stage |
| `priority: medium` | `EB6420` | Should be in this stage |
| `priority: low` | `FEF2C0` | When there is time |
| `status: ready` | `C2E0C6` | Clear enough to start |
| `status: in progress` | `FFD966` | Someone is on it |
| `status: in review` | `A2C4C9` | Waiting for a verdict |
| `status: blocked` | `000000` | Cannot go on; reason in the issue |
| `status: needs user` | `FF00FF` | Only the user can decide |
| `review: opus` | `6A0DAD` | Escalated to an Opus 5.6 reviewer |
| `stage: 1` | `D0E8FF` | World |
| `stage: 2` | `B3D9FF` | Nature |
| `stage: 3` | `96CAFF` | People and knowledge |
| `stage: 4` | `79BBFF` | Perpetuals |
| `stage: 5` | `5CACFF` | Later eras |
| `stage: 6` | `3F9DFF` | Release |
| `good first issue` | `7057FF` | Small and well described |
| `duplicate` | `C5C5C5` | Already reported |
| `wontfix` | `FFFFFF` | Will not be done; reason given |

Every issue has one `type`, one `area`, one `priority`, one `stage` and one `status`. Every pull request has at least `type` and `area`. Milestones: one per stage. GitHub's other default labels are deleted.

## 14.6 Templates, branches, commits, CI
- **Issue forms:** *Bug* (what happened, expected, steps, seed and year, phone, Android version, app version, save attached or not). *Feature* (need, idea, which goal it serves). *Balance* (seed, years, what looks wrong, numbers). *Tech tree* (node, current rule, proposed rule, historical reason, source; a tick box "This is not only to open a path").
- **Pull request template:** assignment id, what changed, spec sections, owned files only (tick), tests listed and passing (paste), departures from the spec, screenshots for screens, changelog updated.
- **Branches:** `main` is always working and protected: a pull request, passing checks and one approval are needed. Work: `work/<assignment id>-short-name`. Fixes: `fix/<issue>-short-name`. Squash merge. Delete the branch after.
- **Commits:** `type(area): summary` in the present tense, at most 72 letters. Types: `feat, fix, perf, balance, docs, test, chore, refactor`. Example: `feat(world): add river floods`. The body says why.
- **Tags:** `v0.1.0`; stage ends are `stage-1` … `stage-6`.
- **CI:** `check.yml` on each push and pull request: build, `:core:test`, `:app:testDebugUnitTest`, `:tools` tree check, Android lint, ktlint, search for banned calls in `:core`. `instrumented.yml` on pull requests to `main`: emulator API 29 and 36. `nightly.yml`: soak of 20 seeds, results kept as an artifact. Actions are pinned to a commit. CI holds no signing keys.

## 14.7 Licence options
**The user has not chosen a licence. Agents must not add one.** Until then the README says "No licence yet: all rights reserved", which means others may not reuse the code.

| Option | In short | Used by (reference) |
|---|---|---|
| All rights reserved | Others may look (if public) but not use | |
| MIT | Anyone may use, sell and change; keep the notice | mediamonks/tilt-game-android |
| Apache-2.0 | As MIT, with a patent grant and stated changes | google/pienoon, google/zooshi, chiuki/friendspell |
| GPL-3.0 | Anyone may use; shared versions must be open under the same licence | watabou/pixel-dungeon, dalerank/caesaria-game |
| MPL-2.0 | Changes to these files stay open; can be mixed with closed code | |

Art and data can have their own licence, for example CC BY 4.0 or CC BY-SA 4.0. This is not legal advice.
