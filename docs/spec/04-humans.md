# 4. Humans

Owner packages: `core.humans` (genes, needs, lifecycle, memory), `core.behaviour` (choice, purposes, settlements). Tunables: `HumanRates`, `BehaviourRates`, `LifecycleRates`. All rates are (T) unless they repeat a rule approved by the user.

## 4.1 What a human holds
| Group | Fields |
|---|---|
| Identity | `id` (never reused), name, sex (F or M), mother id, father id, birth tick, tile, settlement id, soul id or none |
| Genes | 8 traits 0–1: `strength, endurance, dexterity, curiosity, memory, sociability, temper, fertility`; `maxAgeYears` 108–132; 5 tolerances; 6 appearance genes 0–1 (skin, hair colour, hair curl, eye colour, height, build) |
| Body | health 0–100, needs 0–100 each (`hunger, thirst, fatigue, cold, social`), infection, immunities, pregnancy, wound level 0–100 |
| Mind | skill per known node, exposures, experience counters, memories, relationships, languages |
| Work | current purpose, action, target tile, days left |

**Uniqueness:** no two people share an id or a full gene set (19 random floats; on an exact match the genes are drawn again). Displayed names are unique among the living.

Names: 2–3 syllables from `assets/data/names.json` (40 openings, 30 middles, 30 endings). If a living person has the name, add a parent's name ("Tamu of Ireka"), then a number.

Appearance text comes from the six genes in fixed bands, for example "tall, slight, dark curly hair, green eyes".

## 4.2 Traits and inheritance
- Founders: traits normal(0.5, 0.15) clamped 0–1; maximum age normal(120, 5) clamped 108–132; tolerances start at `warmthMin 3.5, warmthMax 8.5, oxygenMin 3, poisonMax 3, saltMax 3`, each ± normal(0, 0.1).
- Child trait = `parents' average + normal(0, 0.08)`, clamped 0–1. Maximum age = parents' average + normal(0, 3), clamped 108–132. Tolerances as animals (3.4), except `oxygenMin`, which stays 3.

| Trait | What it changes |
|---|---|
| strength | Fight power, carrying, digging and building speed × (0.7 + 0.6s) |
| endurance | Fatigue and starvation damage × (1.3 − 0.6e); travel range |
| dexterity | Craft, hunt and surgery effect × (0.7 + 0.6d) |
| curiosity | Discovery chance; share of free time spent on study |
| memory | Learning speed; slows skill fading; ordinary memories last longer |
| sociability | Teaching chance; how fast bonds grow; group loyalty |
| temper | Chance of violence |
| fertility | Chance of conception |

## 4.3 Needs, per day
| Need | Rise per day | Satisfied by | At 100 |
|---|---|---|---|
| hunger | 14 | 1 food = −14 (up to 3 a day) | −3 health a day |
| thirst | 34 | drink = to 0 (salt 3 or less) | −30 health a day |
| fatigue | 25 (+10 for heavy work) | sleep −35 a day, automatic when home | −2 health a day, output halved |
| cold | `max(0, warmthMin − felt) × 15`; falls 40 when warm | clothes, home, hearth | −8 health a day |
| social | 5 × (0.5 + sociability) | company in same block −15 | −0.2 health a day, more likely to leave |

Drinking takes no working time. People drink at the start of their day and again where their walk of that day ends, whatever they walk for, if fresh water is within 5 tiles of them, or of their home while they are near it. Children do the same.

`felt = effectiveWarmth + clothing + homeWarmth + (hearth ? 1.5 : 0)`. Clothing is 0 to 3; home warmth is 0 to 4. Heat: if `effectiveWarmth − warmthMax − cooling > 0`, −6 health per point per day (cooling: 0.5 in any home, 2 with `chill`). Health regains `1 + 2 × endurance` per day if no need is above 70 and there is no infection.

One **food** feeds one adult for one day. Children under 12 eat `0.4 + 0.05 × age`.

Foraging (instinct `eat`): `1.5 × min(1, edibleBiomass/50) × (edible value/5)` food per adult-day, from tiles within 3, removing 2 biomass per food. All that grows within 3 tiles counts, the best 50 biomass first. Foragers leave 4 biomass (T) of every plant on a tile, so that it grows again. What stands below that counts in the formula but cannot be taken, and nobody gets more food than half the biomass that can be taken. Eating takes no working time while the store is near. Infants under 2 are fed by their mother (+0.3 food), or by any adult woman in the settlement if she dies, at 50% survival per year.

## 4.4 Settlements
A settlement is a group with a shared home tile. Fields: id, name, home tile, language id, language split tick, `stock` (amount per good), `hearthLit`, `toolLevel`, `order` 0–100, founders, founded tick, trust in other settlements, and the help that its people's work gives (`Aid` in [13](13-contracts.md); `machinePower` is `Aid.MACHINES`).

**Goods:** `food, water, wood, stone, fibre, hide, clay, sand, copper, tin, lead, iron, preciousMetal, lodestone, sulfur, saltpetre, coal, oil, bauxite, uranium, tools, medicine`.

- **Join or found:** people without a settlement within 5 tiles of each other form one at 3 or more adults. A lone person joins the nearest settlement within 15 tiles.
- **Split:** above the size limit, or when hunger averages over 60 for 60 days, 20–40% of members (by family) leave for the best tile 8–40 tiles away.
- **Size limit:** 60; with `talk` known by a third of adults 150; with `planVillage` 600; with `keepLaw` 2,000; with `drain` 10,000.
- **Nomads:** a settlement with no site at home moves when local edible biomass within 5 tiles falls below 30% of its yearly average. Local edible biomass is what its people could gather there. A settlement without fresh water within 5 tiles moves too, whether it has buildings or not, and so does one whose members have lost 15 health each (T) to the heat. A band with fresh water within 5 tiles of its home moves only where its people, on the way that they will walk, spend on end away from water no more than the time that 12 tiles of plain ground take; one without water goes where it can. It crosses more than 6 only if there is no better place nearer, and only for one that is twice as good (T): each such crossing costs it its weak and its sick. A settlement tries to split at most once in 30 days, and at most 4 settlements look for a place in one day; the others wait for their next turn.
- **Leaving for hunger:** a settlement without fields that has less than a day's food in store, and around whose home grows less than 10 days' (T), leaves even its buildings for a place at least twice as good (T).
- **Home:** the home of a new settlement is at most 5 tiles on foot from its founders. Places that need more than 64 steps (T) to walk to are passed over. Of two places the one where heat harms people counts for much less.
- **Sharing:** food is shared by need: children first, then adults in order of bond with the finder. A band that moves takes its store along: whoever is on the way home eats of it wherever they are.
- **End:** no members for one day. Sites and records remain.

**Spoilage:** food in stock loses 8% per day, lowered by PRESERVE (4.8).

## 4.5 Choosing what to do
Each living person plans every third tick (`slot % 3`), or at once if a need passes 70 (thirst 66), they are in danger or hurt, or their action ends. Someone on a journey does not plan again only because their day has come round. The plan is one purpose, one action, one target.

```
utility(purpose) = need(purpose) * worth(purpose) + noise(0..5)
```
| Purpose | `need` 0–100 | `worth` |
|---|---|---|
| food | max(hunger, 100 − 10 × days of food in stock) | 1.2 |
| water | max(thirst, 60 if no fresh water within 5, 10 (T) if the person is in a settlement and knows a `SUPPLY_WATER` or `CLEAN_WATER` action); 100 if thirst is 66 or more and no fresh water is within 5 | 1.3 |
| warmth | cold; +20 when night warmth < 4 | 1.2 |
| shelter | 60 if no home, but only 15 (T) for a choice by someone who knows nothing better and is among their people already; 100 − home condition otherwise | 0.6 |
| health | 100 − health, or that of a bonded person or patient in the settlement | 0.9 |
| safety | 90 if a dangerous wild animal (3.4) with energy below 40, or a human attacker, is within 3 tiles and the person is not on their own home tile; else 100 × `violenceRate` (4.14) | 1.0 |
| travel | 40 if home is starving; 15 × curiosity otherwise | 0.5 |
| make | 50 if tools < 1 per adult; else 25 | 0.5 |
| record | 20 + 10 × scribes' share | 0.4 |
| teach | 30 × sociability × (pupils within 3 who could learn) | 0.6 |
| study | 40 × curiosity | 0.5 |
| power | 40 if any power user in the settlement lacks `power` | 0.5 |

Then, among actions that serve the purpose, are known, are allowed by age (4.7) and have their resources within reach, pick the highest effect `E`. Skilled people stay with their trade: utility × (1 + skill/200) for the purpose of their best skill. If no known action fits, use the instinct for that purpose (eat, drink, shelterNatural, flee, fightBody, callOut, imitate, move) or rest. A purpose with nothing to do today is passed over for the next one. For `teach` at most 12 people nearby are looked at and at most 4 pupils count. With danger beside them people arm themselves, flee or fight, and do nothing else.

**For food** people do what is expected to bring the most of it, and gathering (the instinct `eat`) is compared with the actions. What counts is the food that a day of the action brings or saves on that same day: a catch times its chance, the harvest, what a prepared meal saves. With food for 3 days (T) in store, what it brings later counts too: tending and sowing, taming, keeping food from spoiling. Then one plan in five (T) is also the known action of the highest `E`, whatever it brings, which is how people get practice in what feeds them badly at first.

**Going home:** whoever is further from home than they can fetch from, or worn out and away from home, goes home. Someone who finds no way home leaves the settlement with a chance of 30% at each plan, 90% if lonely.

The instinct `flee` goes to the person's own home if they can reach it that day, else straight away from the danger. Someone hurt by an animal plans again the same day, because `hurt` clears their purpose. The blocks near hungry dangerous animals are marked once a tick, distance is measured only there, and nothing of it is saved.

Whoever is parched (thirst 66 or more) with no fresh water within 5 tiles sees to water before anything but danger, whatever their trade: thirst kills in three days.
Children of 2 to 5 stay within 2 tiles of their mother, or of home without one, and beside her when they are parched. Going there comes before teaching what they can say (4.7).
A due pregnancy or a child under 5 keeps the mother within 5 tiles of home, except to go to water when her thirst is 66 or more.

**Moving:** 4 tiles per day on foot (T); 0.5 × on hardness ≥ 7; water blocks movement unless a `CROSS_WATER` action is known. Path: greedy step towards the target with a 24-step detour search; if it fails, drop the target. The way home is found however long it is: straight if nothing is in it, else by boat if the search finds such a way, else on foot. Of ways of the same length on foot the straighter one is taken.
People are at home when they are within 5 tiles of it and could walk there without going further than 5 tiles from it. Whoever is cut off goes home like someone further away. A thirsty person on the way home goes on, if that way comes within 5 tiles of fresh water at most one day's walk later than they could be at the nearest water.

**Reach** for resources: 5 on foot; 10 knowing `wheel`; 25 `keel-ship`; 60 `railway`; whole world `jet-engine`. The best one known by the person counts.

## 4.6 Effect of an action
```
E(action) = TIER[tier] * (0.5 + skill/100) * (1 + 0.25*min(8, better)) * trait * tools * machine
TIER      = [1, 1.5, 2, 2.5, 3, 3.5, 4.5, 6, 8, 10]          era of the node that gives the action
better    = how many nodes the person knows that list "+action"
trait     = the strength or dexterity factor from 4.2, by mode
tools     = 1 + 0.1*toolLevel (toolLevel 0..10)
machine   = 1 + 0.1*log2(1 + machinePower)      for FARM, CRAFT, SMELT, EXTRACT, FACTORY, BUILD_HOME
```
Doing an action raises `did:<action>` by 1 per day of work and practises its node (5.8). `effect` is this formula alone. Tiredness, sickness, age and light change what a day of work brings (4.7), not the effect.

## 4.7 Age and ability
Body strength factor: 0 at birth, rising in a line to 1 at 18; 1 to 40; falling in a line to 0.5 at 90 and 0.3 at 110. It multiplies output of physical modes. A node's `minAge` must be reached before its actions can be done (2, 6 or 12 in the data). Work starts at 6 at the body factor.

## 4.8 The twelve purposes in numbers
`serves` in the tree says **when** an action is chosen; `mode` says **what it does**. A person-day of each mode does the following. `E` is from 4.6. Help for a whole settlement is gathered during the day and works from the next day on, for as long as `Aid` says.

| Mode | Effect per person-day |
|---|---|
| `HARVEST_ANIMAL` | Needs a target within `speed` 4 (fish: water within 3). Success `min(0.9, 0.12 × E × (1 + tracking bonus))`. Yields `size × 8` food (butcher known; ×0.4 if not) and `size/2` hide. Injury chance `0.02 × temper/5` |
| `FARM` | Works a field site (made by `sowField`, needs `soil`). Tending and harvest: below this table. `gatherSeed` alone gives `1.2 × E` food from wild plants. `fertilise` takes 20 fatigue off `2 × E` fields. |
| `HERD` | One herder keeps `15 × E` tame animals and tames more while there are fewer (3.6). Yields 0.15 food per size point per animal per day as milk or meat |
| `PREPARE` | Food prepared for `10 × E` people that day feeds ×1.2 (cook ×1.3) and cooked or pasteurised food halves food illness. Best one counts |
| `PRESERVE` | Treats `20 × E` food: spoilage of treated food = `8% / (1 + E)` per day |
| `CARRY` | Moves `10 × E` units of any good within reach to the store; carries water for `10 × E` people, so the settlement can live up to `5 + 2E` tiles from fresh water |
| `TRACK` | Raises the settlement's hunting success by `0.05 × E` that day (tracking bonus) |
| `TRADE` | Meets a settlement within reach × 3. Swaps up to `5 × E` units: each side gives the good it has most days of and gets the one it lacks most, minerals first when neither lacks food. +2 trust; trust never falls. The trader and one person there each try `learn` once, with the imitation chance (5.7), on one visible node the other settlement knows |
| `SUPPLY_WATER` | Builds a well (10 days / E, needs moisture ≥ 20 or water within 5) or channel (3 days / E per tile, joined to fresh water; `desalt` accepts salt water). Fresh water for 200 × E people |
| `CLEAN_WATER` | Cuts `waterHarm` and water-borne disease for `100 × E` people by `1 − 1/(1 + E)` |
| `FIRE` | Keeps the hearth lit (+1.5 warmth; `light` also adds 10% work time). `lightFire` starts one in 1 day; without it a hearth must be fetched from a burning tile. `carryFire` moves a lit hearth up to 20 tiles |
| `INSULATE` | Clothes for 3 people per E: warmth `min(3, 0.8 × E^0.6)`, needing 2 hide or fibre each; wears out in 2 years |
| `BUILD_HOME` | Builds a home site: hut 10, house 40, stone 120, concrete 80, tower 400 worker-days / E. Beds 6, 10, 12, 30, 200. Home warmth 1, 2, 2.5, 3, 4. Uses 20 wood, clay, brick or stone per 10 beds |
| `BUILD_AID` | Building speed ×(1 + 0.2 × E) for the settlement that day |
| `HABITAT` | Sends up to 10 × E people off-world for 100 days: they need no local air, water or warmth but use 3 food a day. They still count towards 10,000 |
| `RESHAPE` | Turns the least fertile land tile within reach into Loam, 200 worker-days / E |
| `TREAT` | One patient per day: health +`4 × E`; lethality of their infection × `1/(1 + 0.3E)`; wound −`10 × E`. Uses 0.2 medicine from `edible` plants. `operate` without `sterilise` risks infection 10%, which costs 20 health, cause `DISEASE` (T) |
| `PREVENT` | Transmission in the settlement × `1/(1 + 0.15 × E)` that month. `vaccinate` makes `5 × E` people immune to one strain |
| `MIDWIFE` | Childbirth death chance × `1/(1 + E)` (4.11). The work itself only practises |
| `CLEAN_AIR` | Taint −`E` on 9 tiles; air poison and carbon dioxide move back to base by `0.00005 × E` |
| `SLOW_AGEING` | Old-age hazard × 0.5 for `5 × E` people for a year. **Never raises the maximum age** |
| `ARM` | Fight power of the user = `1 + E`. Needs its materials in store |
| `GUARD` | Animal attacks (3.4) and raids (4.14) on the settlement × `1/(1 + 0.3 × G)`, where `G` is the larger of the day's best GUARD `E` and the highest `siteLevel` of a wall site within 5 tiles of home. `fortify` makes that wall site, which needs no further labour |
| `ORDER` | `order` +E, up to 100. Dispute violence × `(1 − order/125)` |
| `FORESEE` | Warned settlements lose half as much to drought (see tending, below) and flood: for 30 days, tiles within 5 of the settlement's home take half the flood damage, and records there half the wear. `keepSeasons` +10% harvest. `steerWeather` ends or starts a drought or storm within reach |
| `CROSS_WATER` | Allows water travel: `raft`, `paddle` 3 tiles from land; `sail`, `buildBoat` 15; `buildShip` 60; others unlimited. Speed `6 × E^0.5` tiles a day. Drowning chance per day `0.004 / E`. The materials are needed to set out. Whoever is on the water goes on with what they know |
| `MOVE_FAST` | Travel speed × `(1 + E/2)`; `navigate` and `map` stop lost targets and add 50% to travel range |
| `BUILD_WAY` | Road site: 5 worker-days / E per tile; movement ×2 on it. Bridge or tunnel: 30 / E per tile; crosses water or hardness ≥ 7 |
| `SPACE` | A mission: 50 people-days, 20 oil, 20 bauxite. Success `min(0.98, 0.5 + 0.05 × E)`. Success is a chronicle event and +20 study days for each of the crew; `mineSpace` returns 50 iron and 5 preciousMetal; failure kills the crew of up to 3 when crewed |
| `EXTRACT` | `2 × E × 2/(1 + hardness/2)` units per day of stone, clay, sand or a mineral from tiles within reach, raising `mined`. Accidents follow 4.12, with × 5 for `mine` and `mineCoal` |
| `CRAFT` | `0.5 × E` tools from 0.2 wood, stone, fibre, hide or clay |
| `SMELT` | `1.0 × E` tools from 0.2 metal and 0.5 fuel (wood or coal) |
| `FACTORY` | `2.0 × E` tools from 0.2 iron and `power` or `machinePower`; adds pollution (2.10) |
| `RECORD` | One record per `10 / E` days of the writer's best-skilled node (5.10) |
| `LEDGER` | Sharing and trade +5% × E (max +50%); `lend` and `invest` speed the settlement's current building ×1.2 |
| `LINK` | Settlements within `20 × E` tiles act as neighbours for teaching and trade that month |
| `TALK` | Teaches one pupil (5.7); company need −30 for listeners |
| `CLASS` | Teaches up to `5 × E` pupils at once |
| `BROADCAST` | Every literate or linked person in the settlement gets a 0.2% × E chance per day to learn one node the sender knows |
| `STUDY` | +E study days for the person (5.6). They raise that person's discovery chance for every node |
| `COMPUTE` | As STUDY × 2, and `machinePower` +E |
| `FUEL_MAKE` | 1 wood or coal → `1.5 × E` fuel units as coal; oil refined ×E |
| `MACHINE` | `machinePower` +`E` while its driver is present (animals, river, wind, or fuel 0.5 a day) |
| `ELECTRIC` | Builds and runs a power works (200 worker-days / E). While fed it supplies the `power` tag and `machinePower` +`3 × E` |

**Tending and harvest (`FARM`).** The harvest window is days 240–269 of the year in the north half and 58–87 in the south half (halves as in 2.4).
- Outside the window each person-day of `FARM` adds 1 to `tended` on up to `2 × E` fields and sets their `siteLevel` to the worker's rounded `E`, at most 10.
- Inside the window `FARM` adds nothing to `tended`. It harvests up to `2 × E` fields with `tended` ≥ 30 a day, each giving `365 × 3 × growthFactor × (0.6 + 0.1 × siteLevel) × min(1, tended/180)` food (T), adding 25 fatigue and setting `tended` to 0. So a field yields at most once a year.
- On the last day of the window, after the day's work, `SettlementSystem` sets `tended` to 0 on every field in that half: a crop not harvested by then is lost.
- On the day before the window (day 239, or 57 in the south half), a field with `tended` 0 has had no work since the last window: it counts as rested and loses 20 fatigue. No other day gives rest.
- For a warned settlement in a drought, moisture counts as halfway between its value and 50.

`toolLevel = min(10, 4 × log10(1 + 10 × tools/adults))`. Tools wear 0.2% per day. `machinePower` is summed anew each day and holds for the next.

**Settlement decay:** home and wall sites lose 0.02 condition per day, ×3 with acid water beside them; `make` or `shelter` work restores 5 × E.

**Limits of the craft modes (T).**
- Wood, stone, fibre, hide and clay that the store lacks are gathered by hand within reach, as wood for a hearth is. Metals, coal and oil come from the store only.
- Past 5 units of a good for each member, only one day a day goes on with each `EXTRACT` and `FUEL_MAKE` action, so that `did:` counts can still be reached. So does each `LEDGER`, `LINK` and `BROADCAST` action, the running of a power works, `navigate` and `map`.
- A deposit is taken until the tile is empty. Only minerals raise `mined`.
- A road goes to the nearest neighbour, else 10 tiles out each way, with one water crossing and one ridge a settlement, at most 4 tiles wide. A tile where somebody else has just begun to build is passed over.

### Every action, its mode and tier
Tier 0 = Stone … 9 = Frontier. The data file holds the same values.

| Mode | Actions (tier) |
|---|---|
| `HARVEST_ANIMAL` | hunt (0), shoot (0), trap (0), fish (0), butcher (0) |
| `FARM` | gatherSeed (1), sowField (1), fertilise (1), plough (1), drillSeed (5), reap (6), crossBreed (6), driveTractor (7), spray (7), editGenes (8), plantHybrid (8), autoFarm (9), growIndoors (9) |
| `HERD` | herd (1), milk (1), growMeat (9) |
| `PREPARE` | crack (0), cook (0), grind (1), ferment (1), pasteurise (7) |
| `PRESERVE` | dry (0), storeFood (1), salt (1), can (6), chill (7) |
| `CARRY` | carry (0), carryWater (0), drag (1), roll (2) |
| `TRACK` | track (0) |
| `TRADE` | trade (1), weigh (2), mint (2) |
| `SUPPLY_WATER` | channelWater (1), digWell (1), pump (5), desalt (9) |
| `CLEAN_WATER` | purify (6), reclaim (9) |
| `FIRE` | tendFire (0), lightFire (0), carryFire (0), light (7) |
| `INSULATE` | wearHides (0) |
| `BUILD_HOME` | buildHut (0), buildHouse (1), buildStone (2), pourConcrete (3), buildTower (7) |
| `BUILD_AID` | makeBrick (1), planVillage (1), hoist (3) |
| `HABITAT` | liveInOrbit (9), sealHabitat (9), liveOnMoon (9) |
| `RESHAPE` | reshapeWorld (9) |
| `TREAT` | treatHerbs (0), bind (0), operate (2), diagnose (3), ward (4), sterilise (6), sedate (6), scanXray (7), giveAntibiotic (7), transfuse (7), transplant (8), treatGenes (8), tailorCure (9), fitLimb (9) |
| `PREVENT` | drain (3), bathe (3), isolate (3), washSoap (4), vaccinate (5), campaign (7) |
| `MIDWIFE` | assistBirth (0) |
| `CLEAN_AIR` | cleanAir (9), recycle (8) |
| `SLOW_AGEING` | slowAgeing (9) |
| `ARM` | throw (0), shootBolt (3), batter (3), fireCannon (4), fireMusket (5) |
| `GUARD` | guardDog (1), fortify (2), scanSky (8) |
| `ORDER` | keepLaw (2), organise (6) |
| `FORESEE` | forecast (5), steerWeather (9), modelClimate (8), keepSeasons (1) |
| `CROSS_WATER` | raft (0), paddle (1), sail (2), buildBoat (2), buildShip (3), crossOcean (5), steamShip (6), sound (7), shipContainers (8) |
| `MOVE_FAST` | driveCart (2), shoe (4), ride (1), driveTrain (6), driveCar (7), fly (7), flyJet (8), floatTrain (9), navigate (4), map (3) |
| `BUILD_WAY` | buildRoad (2), buildBridge (3), boreTunnel (6) |
| `SPACE` | launchRocket (8), orbit (8), crewOrbit (8), voyage (9), sendProbe (9), mineSpace (9) |
| `EXTRACT` | dig (0), prospect (2), mine (2), mineCoal (6) |
| `CRAFT` | cut (0), scrape (0), twist (0), tie (0), sew (0), chop (1), carve (1), weave (1), tan (1), dye (2), spin (4), saw (3), makeGlass (2), cutGear (3), grindLens (4), cureRubber (6), mouldPlastic (7), layComposite (8), buildAtoms (9), printObject (9), makeChip (8), fireClay (1) |
| `SMELT` | smelt (2), cast (2), smeltIron (3), forgeSteel (3), pourSteel (6), makeAluminium (7), weld (7) |
| `FACTORY` | turnLathe (5), millMetal (6), standardise (6), runFactory (6), runRobot (8), commandSwarm (9) |
| `RECORD` | draw (0), write (2), makePaper (3), archive (3), stamp (4), typeset (5), print (5), compile (5), photograph (6) |
| `LEDGER` | count (0), audit (3), lend (4), invest (5), tabulate (5) |
| `LINK` | flash (5), sendWire (6), phone (7), sendLight (8), network (8), callMobile (8) |
| `TALK` | signal (0), talk (0), tellStory (0) |
| `CLASS` | school (2), lecture (4), apprentice (4) |
| `BROADCAST` | publish (5), broadcast (7), film (7), shareOnline (8), askMachine (9), linkMind (9) |
| `STUDY` | calculate (2), measure (2), survey (2), watchSky (2), debate (3), reason (3), classify (3), dissect (3), makeAcid (4), distil (4), keepTime (4), solve (4), experiment (5), observeSmall (5), analyse (5), measureHeat (5), amplify (7), measureRays (7), readGenes (8) |
| `COMPUTE` | compute (8), program (8), trainModel (9), emulateMind (9) |
| `FUEL_MAKE` | burnCharcoal (2), bakeCoke (5), refine (6), makePowder (4) |
| `MACHINE` | yoke (1), turnMill (3), turnWindmill (4), crankDrive (4), runSteam (6), runMotor (7), runEngine (7) |
| `ELECTRIC` | storeCharge (6), generate (7), wireTown (7), splitAtom (8), runReactor (8), catchSun (8), turnTurbine (8), runFusion (9) |

## 4.9 Sites
One per tile. `siteType`: 0 none, 1 hut, 2 house, 3 stone house, 4 concrete house, 5 tower, 6 field, 7 store, 8 well, 9 channel, 10 road, 11 bridge or tunnel, 12 wall, 13 workshop (smelter, kiln, factory), 14 power works, 15 school or library, 16 hospital. `siteLevel` 0–10 = rounded E when built. `siteCondition` 0–100; at 0 the site is gone. Stores, workshops, schools and hospitals appear when their first action (`storeFood`; `smelt`, `fireClay` or `runFactory`; `school` or `archive`; `ward`) is done at a settlement, and give +20% to that mode there.

## 4.10 Relationships and families
Each person keeps up to 16 bonds: other id, kind (`PARENT, CHILD, PARTNER, FRIEND, RIVAL`), strength −100 to 100. Family bonds start at 60 and are never dropped for weaker ones. Living in the same settlement moves a bond by `+0.1 × sociability` a day with chance encounters; a dispute −15; teaching +5; healing +10; sharing in famine +8.

A bond is held by both people with the same strength. When one loses it, both lose it. When all 16 bonds of a parent are family or partner bonds, a newborn gets no bond with that parent.

**Turns.** Drift, chance encounters and partnerships are worked out every 8th tick, with 8 days of effect. A settlement has its turn when `settlement id % 8 == tick % 8`, all its members together; a person without a settlement when `human id % 8 == tick % 8`. On a turn, in this order:
1. each member has one chance encounter with another member, with chance 0.8 (T); it makes a friend bond of strength 0 if there is none and there is room;
2. each bond between two members moves by `0.8 × the average sociability of the two`;
3. each woman who may take a partner rolls once, with chance `1 − 0.99^8 = 0.0772553`, for each man she may partner with, in the order of her bonds, until one succeeds. Only the woman's turn rolls.

**Partners:** two adults (18+), opposite sex, not parent and child, nor siblings, nor half-siblings; bond above 40; neither partnered. Chance 1% per day. Death ends it; a change that takes the bond below −20 ends it at once, and it becomes a friend bond. The model covers couples who can have children; other relationships are friend bonds.

## 4.11 Birth
- **Who:** partnered or bonded pairs in the same settlement; both at least 18, the woman at most 45; not pregnant; youngest child over 2, or chance × 0.1.
- **Chance per day:** `0.004 × (2 × average fertility) × foodFactor × conceptionFactor(living + unborn)`.
  `foodFactor = clamp((80 − hunger)/50, 0, 1)`; `conceptionFactor(n) = clamp((10,000 − n)/2,000, 0, 1)`, so 8,000 → 1, 9,000 → 0.5, 10,000 → 0.
- **Pregnancy** lasts 270 days. Each counts as one person at once. Twins (1.2%) are decided at conception and count as two; at 9,999 only one is allowed.
- **Childbirth death** of the mother: 1.2% × MIDWIFE factor × TREAT factor, each from the best `bestEffect` among living members on that day. Newborn death 4% × the same factors.
- If the mother dies before 240 days, the unborn die. After that the child lives with chance 0.5 if `operate` is known in the settlement, else 0.1.
- The cap is checked in one place: `PopulationCap.tryReserve(count)`. Birth moves a reservation to a living slot; death releases it. Player placement uses the same call.

## 4.12 Death
Causes: `HUNGER, THIRST, COLD, HEAT, POISON, SUFFOCATION, DISEASE, ACCIDENT, VIOLENCE, CHILDBIRTH, AGE, GOD`. When health reaches 0, the cause is the one that took the most health in the last 30 days.

| Cause | Formula (per day) |
|---|---|
| Hunger, thirst, cold, heat | 4.3. Untreated: thirst kills in about 6 days, hunger in about 40 |
| Suffocation | Oxygen below 3: −(10 + 10 × (3 − oxygen)) health |
| Poison | Land: −`1.5 × max(0, poisonAt − poisonMax)`. Air: −`2 × max(0, air.poison − poisonMax)`. Water: −`20 × waterHarm` when drunk |
| Disease | 4.13 |
| Accident | 0.00001 base; ×5 for `mine` and `mineCoal`, ×4 hunting, ×3 building; ×0.5 with `order` over 50. Three in four cause a wound (30–80 health) instead of death. Also drowning, fire and attacks by animals (3.4) |
| Violence | 4.14 |
| Childbirth | 4.11 |
| Age | Chance `0.00012 × e^(0.075 × years) / 365 × care`; `care` = `1/(1 + 0.15 × best TREAT E)` (the best `bestEffect` among living members on that day), at least 0.3, × 0.5 with SLOW_AGEING. At `maxAgeYears`, death is certain. Zero for Perpetuals |
| God | Player command |

**Suffocation, heat and poison.** `LifecycleSystem` (B5) applies these to every living person once a day, through `hurt`:
- `SUFFOCATION`: if oxygen is below 3, `10 + 10 × (3 − oxygen)`.
- `HEAT`: `6 × max(0, effectiveWarmth − warmthMax − cooling)`. `cooling` is 0 without a home, 0.5 in a home, and 2 in a home if a living member of the settlement can do `chill` now (`canDo`).
- `POISON`, from land and air: `1.5 × max(0, poisonAt − poisonMax) + 2 × max(0, air.poison − poisonMax)`.

`warmthMax` and `poisonMax` are the person's own tolerances. A person who is away (`awayUntil` > tick) takes none of these, nor cold, thirst or lung illness.
`POISON` from water, `20 × waterHarm` reduced by `CLEAN_WATER`, is applied by `BehaviourSystem` (B2) when the person drinks. Lung illness (4.13) is applied by `DiseaseSystem` (B6) and comes on top of the air poison above.
`LifecycleSystem` also gives back the daily health of 4.3.

Yearly death chance from age alone: about 0.2% at 40, 2.3% at 70, 10% at 90, 46% at 110.

## 4.13 Disease
Up to 8 strains at once. A strain has: name, route (`CONTACT, WATER, ANIMAL, FOOD`), `spread` 0.02–0.4, `lethality` 0.1–30% of the sick, `days` 5–60, immunity 1–100 years, birth tick.
- **New strains**, per settlement per day: `0.00001 × members × (route factor)`: CONTACT ×crowding (`people in block/60`), WATER ×(1 + 5 × waterHarm) and ×2 without `drain`, ANIMAL ×(tame animals + rats)/20, FOOD ×spoiled food.
- **Catching it:** each day per susceptible person: `1 − (1 − spread × prevention)^(sick contacts, at most 5)`; contacts are drawn from the same block.
- **While sick:** −1 health a day, output × 0.5, and a daily chance of death of `lethality / days × (1.3 − 0.6 × endurance) × TREAT factor` (× 3 under age 5).
- **After:** immune to that strain. A strain nobody carries is removed, and that slot of `immuneUntil` is cleared for all.
- Milkers have half the chance of catching ANIMAL strains.
- **Epidemic:** at least 5 people and 10% of a settlement sick.
- Air poison above 1 causes lung illness: 0.1% per point per day, not catching. It costs 10 health at once, cause `POISON`.

## 4.14 Violence
Checked per settlement every 10 days, for `members/20` random pairs:
`p = 0.02 × temper × (1 + hunger/50) × (1 − bond/100) × (1 − order/125)`; ×3 if they are from different settlements and one lacks food.
A dispute becomes a fight if a second roll passes at `temper × 0.3`. Fight power = `strength × body factor × (1 + ARM E)`. The loser loses `30 × winner/loser power` health (max 100), the winner a third of that. Both get violence memories; witnesses get the exposure `violenceSeen`.
**Violence rate:** `violenceRate` loses 1/30 a day; each fight adds 2/members, up to 1. Animal attacks count neither here nor as `violenceSeen` nor as disputes.
**Raids:** a settlement with average hunger over 60, within 15 tiles of one with food, not at +20 trust, raids with chance 1% per day × average temper. Up to 20 fighters a side; winners take up to 30% of the food. There is no larger war system.

## 4.15 Memories
A memory: tick, kind, other id, tile, tag, feeling −100 to 100, weight 0–100.

| Kind | Starting weight | Feeling |
|---|---|---|
| BIRTH of own child | 90 | +80 |
| DEATH of bonded person | 50 + bond/2 | −bond |
| DEATH witnessed | 30 | −20 |
| REBIRTH | 100 | 0 |
| INJURY | 50 | −40 |
| DISCOVERY | 95 | +70 |
| LESSON given or learned | 25 | +10 |
| GIFT from the player | 90 | +60 |
| FIRST_SIGHT of a phenomenon | 35 | +20 |
| JOURNEY over 20 tiles | 30 | +10 |
| DISASTER | 70 | −60 |
| RECORD_LOST, KNOWLEDGE_LOST | 40 | −30 |
| PARTNERED | 70 | +60 |

The memory of a witnessed death has the `DeathCause` name as its tag ("I saw Ona die of hunger"). The memory of a bonded person's death has `<BondKind>:<DeathCause>`, for example `CHILD:HUNGER` ("My child Ona died of hunger"); the bond kind says what the dead person was to the one who remembers. The DEATH event itself keeps the plain cause. In `Row.Story` for a memory the tag is passed on unchanged.

RECORD_LOST and KNOWLEDGE_LOST are remembered by the living people in the same block as the event's tile. RECORD_LOST always has the record's tile. KNOWLEDGE_LOST has the tile of the record when the node went with its last record, else −1, and then nobody has a memory of it: the DEATH of the last holder is what people remember.

Ordinary people: weight falls by `3 × (1.5 − memory)` once a year, when `tick − bornTick` is a multiple of 365, except weight 90+. At most 100 are kept; the lightest go first. Perpetuals: no fading, no limit.

The limit of 100 and the fading apply only to people without a soul. If a person loses their soul (`SetPerpetual` off), the limit applies from their next new memory and fading from the next year.
`JOURNEY`: on reaching a target over 20 tiles from the settlement's home, or when the settlement moves that far.
Memories change behaviour: a place with total feeling below −100 is avoided as a target, by actions and instincts alike, except one's own home and except when hunger is 70 or thirst 66 or more; above +100 preferred.
Nobody has a memory of `CALM` (8.2): it is no disaster. Of a gift that brings earlier nodes with it (5.9), people without a soul remember only the node that was asked for, so that it does not take the place of their life; a Perpetual remembers each.
Text is built by the app from the kind and its values, in simple sentences: "Year 212, spring. My daughter Ireka was born by the east river."

## 4.16 Language
- Below `speech`, no language: only `callOut` and imitation.
- Each settlement has a language id. A settlement that splits off gets a language of its own, with the old one as its parent, and notes the split tick.
- Understanding between two languages of one root: `max(0.2, 1 − yearsApart/800)`; different roots 0.2. After 5 years in a settlement a person speaks its language fully.
- Where people speak several languages, their understanding is the best over all pairs of one language of each. It is 0.2 if one of them speaks none.
- Understanding multiplies teaching chance. Reading a record needs understanding of at least 0.5.
- Reborn Perpetuals keep every language they spoke.

## 4.17 Who does what
Where two parts touch the same thing, one system does it. The letters are the assignments of [15](15-build-plan.md).

| Effect | Done by |
|---|---|
| Fire and flood on plants, sites, people and animals (2.6, 2.8) | `EnvironmentSystem` (A3), before people move |
| All wear of records, fire and flood included (5.10) | `TransferSystem` (B11) only |
| Acid on stone and metal sites (2.3) | `EnvironmentSystem` (A3) |
| Attacks by animals (3.4), harm and event included | `NatureSystem` (B1) |
| Safety and `flee` (4.5) / guarding and walls (4.8) / raids with the same `G` (4.14) | B2 / B3 / B6 |
| Yearly and daily site decay (4.8) | `SettlementSystem` (B2) |
| Hunger and thirst down (eating, sharing, drinking, water harm); choosing homes; the rest of fields and the end of the harvest window | `BehaviourSystem` and `SettlementSystem` (B2) |
| All needs up; fatigue, cold and company; harm at 100; suffocation, heat, poison of land and air (4.12); daily health back (4.3); clothing wear (3/730 a day) | `LifecycleSystem` (B5) |
| Accidents at work (4.12), mining included, from `Humans.doing`. The mode rules (B3, B4) roll none | `LifecycleSystem` (B5) |
| Languages (4.16): what a settlement speaks, and who has learned it | `SettlementSystem` (B2); understanding is worked out by `TransferSystem` (B11) |
| Partners, daily bond drift, family bonds from BIRTH, ending bonds on DEATH | `MemorySystem` (B8) |
| Bonds: healing +10 / teaching +5 / famine sharing +8 / dispute −15 | B3 / B11 / B2 / B6 |
