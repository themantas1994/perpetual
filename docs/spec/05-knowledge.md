# 5. Knowledge

Owner packages: `core.knowledge.tree`, `.discovery`, `.phenomena`, `.transfer`. Tunables: `KnowledgeRates`. The tree's data is [data/tech-tree.json](data/tech-tree.json) (323 nodes, 241 actions, version 2, already corrected). The list of corrections is in [06](06-tech-tree-corrections.md).

## 5.1 Node format
| Field | Type | Meaning |
|---|---|---|
| `id` | text | Stable key, lower case with hyphens. Never renamed once released |
| `name`, `era` | text | For display. Era has no effect except action tier |
| `knowledge` | list of ids | All are needed |
| `knowledgeAny` | list of lists | From each inner list, any one is needed. Used only for real alternatives, such as copper or iron tools |
| `exposure` | list | All are needed (5.2) |
| `needs` | list of lists of tags | From each inner list, any one tag must be within reach (2.13) |
| `allows` | list | `x` gives a new action; `+x` makes action `x` better |
| `visible` | true/false | Can be copied by watching, without speech |
| `minAge` | years | Youngest age to discover, learn or use it |
| `dailyChance` | 0–1 | Base chance per day once everything is met |

Actions: `id`, `serves` (one of the twelve purposes), `mode` (4.8), `tier` (0–9).

**The loader refuses the file** if: ids repeat; a referenced id is missing; there is a cycle; a tag, mode, purpose or phenomenon is unknown; there are under 300 nodes; a node has no exposure or allows nothing; an action is given by no node or two nodes; a `did:` exposure names an action that no certain earlier node gives. (A certain earlier node is one reached through `knowledge`, or through every choice in a `knowledgeAny` list.) The format has no field for a material name, so requirements cannot name one.

## 5.2 Exposures
| Kind | Met when |
|---|---|
| `material` | The person has `seen` (within 3 tiles) or `handled` (stood on, dug, carried or worked) land with at least the listed properties |
| `deposit` | The same, for any listed deposit at effective richness `min` or more |
| `phenomenon` | The person was in the same or a neighbouring block when it happened (5.3) |
| `experience` | A lifetime counter has reached `atLeast` (5.4) |

Material and deposit exposures are stored as the **highest value ever** seen and handled, per property and deposit . For `sharp-stone`, which needs two properties in one material, a separate best value `min(hardness, edge)` is kept, making 18 bytes seen and 18 handled.
Exposures last a lifetime. They can happen years apart. A gift does not add them.

## 5.3 Phenomena
There are 56. Systems raise a **sign** at a tile when the event happens. Signs are kept as one 64-bit mask per block for the current and previous 30-day window. A person collects the signs of their own and the 8 neighbouring blocks every 30 days, when their discovery check runs. Chances are per day and per person or tile doing the thing (T).

| Id | Raised when |
|---|---|
| `naturalFire` | A tile burns that no person lit |
| `cookedByFire` | A fire burns a tile with a corpse or edible biomass ≥ 20; or 2% at a tended hearth with food in stock |
| `sparks` | 0.2% each time someone does `crack`, `cut` or `throw` with `stone` within reach, or `dig`, `chop` or `carve` with `wood` (heat and smoke from rubbing) |
| `nightSky` | Any night with rain under 9: 3% |
| `animalTracks` | A land animal is in the block and moisture ≥ 20 |
| `deadAnimal` | A land animal died here in the window |
| `coldNight` | Effective warmth − 1 is below 4 |
| `fishSeen` | Fish are in water in the block |
| `illnessSeen` | A person here is sick |
| `woundSeen` | A person here is wounded |
| `birthSeen` | A person or land animal is born here |
| `drought` | A drought is on, or tile moisture is under 15 |
| `driedFood` | 2% where a corpse or edible biomass ≥ 20 lies with moisture < 25 and warmth ≥ 6 |
| `bentBranch` | 0.5% where `wood` biomass ≥ 30 |
| `floatingLog` | 1% at water beside `wood` biomass ≥ 30 |
| `coloredEarth` | The tile supplies `clay`, or has iron or copper richness ≥ 2 |
| `seedSprouting` | An edible plant takes hold on a new tile |
| `youngAnimal` | A land animal is born here |
| `clayHardened` | A `clay` tile burned, dried below moisture 20, or a hearth stands on or beside one |
| `spoiledFood` | A store here lost 1 or more food to spoilage in the window |
| `flood` | A tile here is flooded |
| `soilTired` | A field here has fatigue ≥ 50 |
| `richGrowth` | Tame animals and total plant biomass ≥ 70 on the same tile |
| `tannedHide` | 1% when `scrape` is done within 2 tiles of water and `wood` |
| `fermentedFood` | 1% where a store at warmth ≥ 6 has held food for 5 days; 0.2% where edible biomass ≥ 80 at warmth ≥ 6 |
| `saltCrust` | Land beside water of salt ≥ 6 with moisture < 50 |
| `heavyLoad` | 2% when `dig`, `carry`, `buildHut` or `chop` is done |
| `oreChanged` | 2% at a tended hearth or `fireClay`, with `hotFire` within reach and copper, tin or lead richness ≥ 3 within 1 tile or in store |
| `violenceSeen` | A fight happens here |
| `charredWood` | A burnt-out fire on a tile that had `wood`; or 1% at a tended hearth |
| `windFire` | A fire or lit hearth on a windy day |
| `rollingLog` | 1% when `chop` or `drag` is done; 0.1% where `wood` biomass ≥ 60 |
| `windPush` | A windy day with water, or `weave` done, in the block |
| `meltedSand` | 1% when `fireClay` is done with `sand` and `hotFire` within reach; or lightning strikes `sand` |
| `hotFurnace` | 5% when `fireClay`, `burnCharcoal` or `smelt` is done by someone who knows `bellows` |
| `flowingWater` | A tile in the block supplies `river` |
| `hardenedPowder` | 0.5% when a hearth or kiln burns on or beside land of hardness 4–6 and it rains (rain ≥ 2) |
| `epidemic` | A settlement here has an epidemic (4.13) |
| `pulpDried` | 0.5% when `weave` or `scrape` is done with `freshWater` within 2 |
| `smokeIllness` | 0.1% in a home with a lit hearth, if nobody there knows `chimney`; it costs the person 10 health at once, cause `POISON` |
| `lightBent` | 1% beside fresh water in daylight; 5% when `makeGlass` is done |
| `ashAndFat` | 0.5% when `cook` is done with animal food in store |
| `steam` | 1% when `cook`, `distil` or `fireClay` is done with water within 2 |
| `lodestonePull` | 1% on or beside land with lodestone richness ≥ 3 |
| `flashBurn` | 1% when a fire or hearth is within 1 tile of saltpetre ≥ 3, or saltpetre or oil is in a store with a lit hearth; always when `makePowder` or `refine` has an accident |
| `floodedShaft` | 2% when `mine` is done with moisture ≥ 60 or water within 3 |
| `milkerImmunity` | The epidemic has lasted 10 days, its commonest strain is ANIMAL, and a person doing `milk` is neither sick nor immune |
| `staticSpark` | 0.5% when `wearHides`, `sew` or `weave` is done with moisture < 30; or lightning strikes |
| `oilSeep` | A tile with oil richness ≥ 3 in the block |
| `elasticSap` | 1% when `cut` or `chop` is done with `sap` within 1 tile |
| `lightDarkens` | 1% when `analyse` or `smelt` is done with `preciousMetal` within reach |
| `birdFlight` | An animal of a species that `flies` is in the block |
| `iceFormed` | Water in the block with effective warmth < 4.3 |
| `mouldKills` | 0.3% when `observeSmall` is done with spoiled food in store |
| `pestSwarm` | 0.2% where over 30% of a block is fields; that block's harvest is halved this year (`tended` is halved) |
| `pollution` | Tile taint ≥ 10, or air poison 0.5 above its base |

`wearHides` is not a day's work: `did:wearHides` counts once a day for anyone clothed.

**Who raises them.** The letters are the assignments of [15](15-build-plan.md).
- A3: `naturalFire`, `charredWood`, `meltedSand`, `staticSpark`, each entirely, also where a hearth or an action causes it.
- B1: `deadAnimal`, `youngAnimal`, `seedSprouting`, and `birthSeen` for animals.
- B2: `spoiledFood`, and `fermentedFood` for stores.
- B3: `deadAnimal` for a hunted animal.
- B5: `birthSeen` for people, and `flashBurn` when an accident hits someone doing `makePowder` or `refine`.
- B6: `violenceSeen`.
- B10: all others, from the state and `Humans.doing`.

## 5.4 Experience counters
| Id | Counts |
|---|---|
| `groupYears` | Years lived with at least 3 others (kept in days) |
| `birthsAttended` | Human births in the same settlement within 3 tiles |
| `storesKept` | 30-day checks on which the settlement holds 5+ days of food per member. A camp's dried food counts, so it does not need `storage-pits` |
| `deathsSeen` | Human deaths in the same block |
| `strangersMet` | First meetings with people of another settlement |
| `debtsHeld` | 30-day checks on which the person, aged 6 or more, has eaten food found by others and not repaid it (`foodDebt` > 0) |
| `landDisputes` | Disputes where either side works a field |
| `disputesSeen` | Disputes in the same block |
| `pupilsTaught` | Successful lessons given |
| `crowdedLiving` | Years lived in a block with 60 or more people (kept in days) |
| `did:<action>` | Days on which the action was done. Instincts count too. Capped at 32,767 |

**Who counts them.**
- B10 at the 30-day check: `groupYears` and `crowdedLiving` (+30 days), `storesKept`, `debtsHeld`, and `strangersMet` for people of another settlement in the block.
- B5: `birthsAttended`, `deathsSeen`. B6: both disputes. B11: `pupilsTaught`. B2: `did`, except `mate` (B5).

## 5.5 Resources within reach
`meetsNeeds(person, node)` is true when, for each inner list in `needs`, any tag is within the person's reach (4.5) of their tile **or of their settlement's home tile when they are within 5 tiles of it**. It is checked:
| To | Checked? |
|---|---|
| Discover | Yes |
| Be taught, or learn from a record | Yes, for the learner |
| Do the action | Yes, every time |
| Practise | Yes (by doing) |
| Keep knowing it | No. Knowledge stays when resources run out |
| Receive it from the player | No. But it cannot be used until they are present |

Example: someone who once saw a fire and saw sparks, but lives with no fuel within reach, cannot learn to make fire by any route except a gift, and with the gift still cannot light one.

## 5.6 Discovery
Each person over 2 is checked once every 30 ticks (`slot % 30 == tick % 30`). For each node they do not know whose earlier nodes they know, whose age limit is met, whose exposures are met and whose needs are within reach:
```
d = dailyChance * (0.5 + curiosity) * (1 + 0.5*need(purpose)/100) * (1 + 0.5*study) * (1 + avgSkill/200)
chance this check = 1 − (1 − min(1, d))^30
```
- `need(purpose)`: 4.5, for the purpose of the node's first allowed action.
- `study`: `min(4, studyDays/50)`, where `studyDays` is the person's STUDY and COMPUTE output. `studyDays` loses 1/365 of its value a day (`DiscoverySystem`), which stands for the last 365 days.
- `avgSkill`: mean skill in the node's earlier nodes, 0 if none.

At most one discovery per person per check, chosen at random from those that passed. The discoverer gets skill 10 and a DISCOVERY memory. The first person ever in this world to know it makes a chronicle entry.

**Speed:** each person's known nodes are a 6-word bit set. Each node has bit masks for its earlier nodes. Candidates are found by comparing masks, then exposures, then needs.

## 5.7 Teaching and imitation
- **Imitation (instinct):** each 30-day check, a person who shares a block with someone doing a `visible` node's action learns it with chance `0.05 × (0.5 + memory) × practitionersFactor (1 to 2)`, if they know the earlier nodes, are old enough and have its needs within reach. No speech needed.
- **Teaching:** a person choosing `teach` picks the pupil within 3 tiles with the strongest bond (children first), and the lowest-era node they know, the pupil lacks and could learn now. Nodes that are not `visible` need `speech` known by both. If the pupil lacks an earlier node the teacher knows, that one is taught first.
  Chance per teaching day: `0.05 × TIER × (0.5 + skill/100) × (0.5 + pupil memory) × understanding`, where TIER is that of the teaching action (`signal` allows visible nodes only).
- **Records:** a person who knows `writing` and works within 3 tiles of a readable record they can understand learns its node with chance 1% per day, under the same conditions.
- Learned nodes start at skill 5. **Taught nodes do not need the exposures**, only the earlier nodes and the resources.

## 5.8 Skill
0–100, separate from knowing.
- Doing an action practises the node that gives it: `+0.5 × (1 − skill/100) × (0.5 + memory)` per day; nodes that improve it get half.
- Each 30-day check, nodes not used for a year lose `0.3 × (1.5 − memory)`, never below 5. A Perpetual's skills never fade.
- Skill has no effect on whether an action is possible, only on `E` (4.6).

## 5.9 Gifts
The player gives any node to anyone. All missing earlier nodes come with it; from a `knowledgeAny` list with none known, the first listed is given. New skills start at 5. The person is limited by age and resources as usual.

## 5.10 Records
A record is an object on a tile: node id, language id, material (`clay, stone, hide, paper, print, digital`), condition 0–100, tick, author.
- `draw` can record only `visible` nodes and needs no reading. `write` and later need `writing`.
- `draw` makes stone; `makePaper` paper; `stamp`, `typeset`, `print` and `photograph` print. `write` makes a digital record for someone who knows a `COMPUTE` node while `power` is within reach of the settlement's home, else paper if they know it, else clay.
- Wear per year: clay 0.2, stone 0.05, hide 1, paper 0.8, print 0.8, digital 5. Fire −50 a day (clay and stone −5), flood −30, acid water beside it −`acid × 0.05` a day. Within 5 tiles of the home of a warned settlement (4.8 `FORESEE`) half of all this. In a library site ×0.3 wear.
- `print` makes 5 copies; `archive` and `compile` recopy the settlement's most worn record to 100. Digital records can be read only where `power` is within reach.
- At 0 it is destroyed: `RECORD_LOST`.
- Records wear after the world has had its turn, which has counted the fire down by then: a fire wears a record one day less than it burns, and a flood takes its −30 once, on the first day.
- At 4,000 records the most worn is dropped, never the last one of a node.

## 5.11 Losing knowledge
A counter of holders is kept per node: living holders, waiting souls and readable records. When the last living holder dies:
- no soul and no record: `KNOWLEDGE_LOST`, shown in the chronicle. It must be discovered again.
- a record or waiting soul remains: `KNOWLEDGE_DORMANT`, shown as "remembered only by…".
