# 2. World

Owner package: `core.world`. Tunables: `WorldRates`.

## 2.1 Grid
Square, 128, 192 or 256 tiles a side. Edges are solid: nothing wraps. A tile stands for roughly 1 km, for flavour only.

Per-tile arrays (one byte each unless stated; signatures in [13](13-contracts.md)):

| Array | Range | Meaning |
|---|---|---|
| `material` | 0–199 | Material id. Kept under water, so removing water restores land |
| `water` | 0–200 | 0 = land, else water body id |
| `mined` | 0–100 | Percent of the tile's deposits already taken |
| `moisture` | 0–100 | Ground moisture |
| `fireDays` | 0–10 | Days of burning left; 0 = no fire |
| `floodDays` | 0–5 | Days of flood left |
| `fatigue` | 0–100 | Soil exhaustion |
| `taint` | 0–100 | Local pollution, in tenths of a poison point |
| `siteType`, `siteLevel`, `siteCondition` | see 4.9 | Building on the tile |
| `plants` | 0–100 per plant species | Biomass, array of `side² × plantSpecies` |

## 2.2 Land materials
A material has a name, a colour, five properties (0–10) and twelve deposit richnesses (0–10).

| Property | Consequence |
|---|---|
| `hardness` | Digging time = `1 + hardness/2` days per unit; with `edge`, decides stone tags; hardness 5+ allows stone building |
| `edge` | With hardness 6+, stone that breaks sharp, so cutting tools |
| `fertility` | Plant growth (2.9) and field yield |
| `poison` | Lowers plant growth; harms animals and people on the tile |
| `fuel` | Burns, and for how long |

**Deposits**, replacing the old single "ore" slider and the "melting heat" slider: `copper, tin, lead, iron, preciousMetal` (gold and silver)`, lodestone, sulfur, saltpetre, coal, oil, bauxite, uranium`.

Consequences of deposits:
- They supply the matching resource tag when effective richness is 3 or more (1 or more for `uranium`).
- Effective richness = `richness × (1 − mined/100)`. Extracting one unit raises `mined` by `4 / richness` points (T), rounded by chance. At 100 the tile is empty.
- `coal` and `oil` add to fuel. `uranium` adds `richness × 0.3` and `lead` adds `richness × 0.2` to the tile's poison.

Derived values, used everywhere:
```
fuelAt(t)   = water ? 0 : max(material.fuel, 0.5*eff(coal), 0.5*eff(oil), woodAt(t)/10)
woodAt(t)   = sum over plants of biomass * woody/10, capped at 100
poisonAt(t) = min(10, material.poison + taint/10 + 0.3*eff(uranium) + 0.2*eff(lead))
```

### Default materials (all values T)
Columns: hardness H, edge E, fertility F, poison P, fuel U.

| Id | Name | H | E | F | P | U | Deposits | Colour |
|---|---|---|---|---|---|---|---|---|
| 0 | Loam | 2 | 0 | 7 | 0 | 0 | | #7A5C3A |
| 1 | Black soil | 2 | 0 | 9 | 0 | 0 | | #3E3026 |
| 2 | Sand | 1 | 0 | 1 | 0 | 0 | | #E3CF94 |
| 3 | Clay | 3 | 0 | 4 | 0 | 0 | | #B5714A |
| 4 | Peat | 1 | 0 | 5 | 0 | 5 | | #4A3B2A |
| 5 | Gravel | 5 | 3 | 1 | 0 | 0 | | #9A958A |
| 6 | Limestone | 5 | 2 | 2 | 0 | 0 | | #CFC8B0 |
| 7 | Granite | 8 | 3 | 0 | 0 | 0 | | #8C8080 |
| 8 | Basalt | 7 | 5 | 1 | 0 | 0 | | #4C4F55 |
| 9 | Flint chalk | 7 | 9 | 2 | 0 | 0 | | #D9D9CC |
| 10 | Obsidian | 6 | 10 | 0 | 0 | 0 | | #22202A |
| 11 | Copper rock | 5 | 2 | 0 | 0 | 0 | copper 7 | #5E8C6A |
| 12 | Tin rock | 7 | 3 | 0 | 0 | 0 | tin 6 | #7D7468 |
| 13 | Lead-silver rock | 5 | 2 | 0 | 1 | 0 | lead 7, preciousMetal 3 | #6F7480 |
| 14 | Gold quartz | 7 | 5 | 0 | 0 | 0 | preciousMetal 6 | #D8C98F |
| 15 | Red ironstone | 6 | 2 | 0 | 0 | 0 | iron 8 | #8E3F2C |
| 16 | Bog iron | 3 | 0 | 3 | 0 | 0 | iron 4 | #7B4A2B |
| 17 | Lodestone rock | 6 | 3 | 0 | 0 | 0 | iron 7, lodestone 7 | #3B3D45 |
| 18 | Sulfur rock | 3 | 1 | 0 | 2 | 1 | sulfur 8 | #D6C531 |
| 19 | Saltpetre earth | 2 | 0 | 3 | 0 | 0 | saltpetre 6 | #C9BFA6 |
| 20 | Coal seam | 3 | 1 | 0 | 0 | 6 | coal 8 | #26262A |
| 21 | Oil sand | 1 | 0 | 0 | 2 | 6 | oil 7 | #3A3228 |
| 22 | Bauxite earth | 3 | 0 | 2 | 0 | 0 | bauxite 7 | #A9532F |
| 23 | Uranium rock | 6 | 2 | 0 | 0 | 0 | uranium 5 | #6B7B3C |

Players can define more (ids from 24), with any values from 0 to 10 and any mix of deposits.

## 2.3 Water
A body has a name, a kind and four properties (0–10).

| Property | Consequence |
|---|---|
| `salt` | 6+ is salt water. Above 3 it cannot quench thirst and adds 10 thirst per drink; halves growth on tiles beside it when 6+ |
| `poison` | Harms drinkers and water life |
| `acid` | Above 3 kills fish; wears records and stone or metal sites within 1 tile by `acid × 0.05` condition per day (sites here, records in 5.10) |
| `nourishment` | Stands in for fertility for water plants; fish support scales with it |
| `kind`: `RIVER`, `LAKE`, `SEA` | Rivers turn mills and flood; lakes flood; sea does neither. Shown to the player as "Flow" |

`waterHarm(body) = clamp(0.08*poison + 0.05*max(0, acid−3) + 0.04*max(0, salt−3), 0, 1)` (T). Harm is the fraction of 20 health lost per day by a drinker, so 0.5 costs 10 health.

Defaults: River salt 0, poison 0, acid 1, nourishment 5. Lake 0, 0, 1, 6. Sea 8, 0, 1, 6.

## 2.4 Air (whole world)
| Property | Default | Consequence |
|---|---|---|
| `oxygen` | 7 | Breathing needs 3; fire needs 5. Between 3 and 5 people live but can never make fire |
| `carbonDioxide` | 4 | Plant growth; above 5 it warms the world |
| `poison` | 0 | Lung harm to people and animals, slower plants |
| `warmth` | 6.5 | Freezing, drought, which species survive |
| `rain` | 5 | Moisture, storms, floods, natural fire, clouds |

The player sets a base value. The current value drifts back to the base by 0.01% of the difference per day (T). Human works move the current value (2.10).

```
carbon factor    c = co2 < 0.5 ? 0 : min(1.6, 0.4 + 0.15*co2)
season(t)          = 1.5 * sin(2*pi*(dayOfYear−80)/365)
effectiveWarmth(y) = clamp(warmth + 0.3*max(0, co2−5) + latitude*(0.5 − |2*y/side − 1|)
                     + season*(y in north half ? 1 : −1), 0, 10)
```
`latitude` is a world setting from 0 to 4 (default 2): the middle is warmer than the edges. For display only, °C = `−30 + 7 × effectiveWarmth`. Freezing is below 4.3.

## 2.5 Breathing
`canBreathe = oxygen ≥ 3` for humans. Animals use their own `oxygenMin`. Below the need, health falls by `10 + 10 × (need − oxygen)` per day (T).

## 2.6 Moisture, drought, flood
Moisture is recomputed every 10 ticks (rows staggered):
```
target = 9*rain*droughtFactor + (water of salt ≤ 3 within 3 tiles ? 30 : 0) + (channel site ? 25 : 0)
         − 8*max(0, effectiveWarmth−7)
moisture += clamp(target − moisture, −15, 15);  clamp 0..100
```
- **Drought:** on day 1 of each year, chance `0.04 + 0.04 × max(0, 5 − rain)` (T), lasting 120 days with `droughtFactor = 0.4`.
- **Flood:** each day each river or lake body floods with chance `0.0015 × max(0, rain − 4)^1.5` (T). Tiles within 1 of a random stretch of 20 body tiles (within 2 when rain is 8+) get `floodDays = 5`. Each flooded tile: fire out, fatigue −20, site condition −20, records condition −30, 0.5% daily drowning chance for people who stay (they try to leave). Tiles within 5 of the home of a warned settlement (4.8 `FORESEE`) take half of this damage. The wear of records is applied in 5.10.
  Every natural flood raises its DISASTER event, so people feel and remember it. It has `keep` only if the chronicle holds no `FLOOD` entry of the same year (`tick / 365`) whose tile is now water of the same body. `Disaster(FLOOD)` by the player and droughts are always kept.

## 2.7 Storms and wind
- Storm chance per day `0.01 × rain`. It has a random centre, radius 6 and one lightning strike. Fires inside it are put out with chance 0.5.
- A day is windy with chance `0.1 + 0.01 × rain`, and always during a storm.

## 2.8 Fire
```
canBurn(t) = water[t]==0 && floodDays[t]==0 && oxygen ≥ 5 && fuelAt(t) ≥ 1
```
- **Start:** lightning lights its tile if it can burn and moisture < 60; people (action `lightFire`, or arson in violence); the player. `ignite` on a tile that already burns changes nothing and returns false.
- **Who lit it:** `byPerson = true` is only for people: `lightFire` where it lights a tile, and arson. A fire lit by the player (`Disaster(FIRE)`, or lightning from `Disaster(STORM)`) is not lit by a person: `litByPerson` is 0, and it raises `naturalFire` (5.3). A fire that spreads passes its own `litByPerson` on.
- **Length:** `fireDays = 1 + floor(fuelAt/2)`, capped at 10.
- **Spread:** each day to each of 8 neighbours that can burn: `0.08 × fuelAt(n)/5 × (oxygen−4)/3 × (1 − moisture(n)/100)`, doubled when windy, capped at 0.6 (T).
- **Effect per day:** plants on the tile ×0.4; site condition −25; records −50; anyone on the tile loses 25 health and flees.
- **Order:** fire and flood harm people and animals before they move, with `hurt(…, ACCIDENT, …)`, so fleeing comes after the harm.
- **End:** time runs out, fuel falls below 1, flood, or oxygen falls below 5 (out that day everywhere).
- When a fire ends, the tile gains 0.05 taint per fuel point and fatigue −10 (ash).

A **hearth** (tended fire at a settlement) is not a burning tile. It is a settlement flag, `hearthLit`, needing the `fire` tag and 0.2 wood per day.

## 2.9 Plant growth factor
```
growthFactor(t) = fert * poisonF * airF * wet * c * tired        (0 .. 1.6)
fert    = fertility/10 (or body nourishment/10 for water plants)
poisonF = 1 − poisonAt/10          airF = 1 − air.poison/10
wet     = clamp(moisture/50, 0, 1) (1 for water plants)
tired   = 1 − 0.7*fatigue/100
```
It is 0 at poison 10, and 0 at rain 0 unless fresh water or a channel is near. Each species then applies its own warmth range (3.3).

## 2.10 Human effects on air and land
Each active power works, smelter or factory burning fuel, per day (T): carbon dioxide +0.00002, air poison +0.000005, taint +0.2 on its tile and +0.05 on neighbours. Electric works on river, sun, wind or fusion add nothing. Uranium works add 0.02 taint. Taint fades by 1% per 30 days. `CLEAN_AIR` actions reverse this (4.8).

## 2.11 Random generation
Input: `WorldSpec(seed, side, seaLevel 0..1 = 0.45, latitude = 2, richness = 1.0, air)`. Steps, each with its own random stream:
1. **Height:** value noise, 5 octaves, base wavelength side/3, each octave half the wavelength and half the weight, normalised to 0..1. Subtract `0.35 × d²`, where d is distance from the centre over side/2, for a sea border.
2. **Sea:** the lowest `seaLevel` share of tiles. Connected areas of 200+ tiles touching the edge become `SEA`; others become `LAKE`. Each connected area is one body.
3. **Rivers:** `side/16` sources from the top 15% of heights, at least 12 tiles apart. Each walks to the lowest unvisited neighbour until it meets water or an edge; if it is stuck for 30 steps, end it as a 9-tile lake. Tiles become a `RIVER` body. Joining rivers share the first one's body.
4. **Base land:** second noise `w` for wetness plus nearness to water. Height above 0.85: Granite, or Basalt where a third noise > 0.6. Above 0.7: Limestone or Gravel. Within 1 of sea: Sand. Within 2 of a river or lake: Clay (30%), Black soil (40%), else Loam. Elsewhere: Loam, with Peat where `w` > 0.8 and Sand where `w` < 0.2.
5. **Special rock:** for each of materials 9–23, place `n` patches, `n` = Poisson(`mean × (side/192)² × richness`), using a random blob of radius 1–4. Means (T): flint 6, obsidian 2, copper 4, tin 2, lead-silver 3, gold 2, ironstone 5, bog iron 3, lodestone 1.5, sulfur 2, saltpetre 2, coal 4, oil 3, bauxite 2, uranium 1. Rock types prefer height > 0.5; bog iron, saltpetre, oil and bauxite prefer lower land. Counts can be zero: a world without tin or lodestone is allowed.
6. **Life:** seed plants (3.3) and animals (3.4), then run 5 years of nature only. `tick` is not set back afterwards. The screen shows how far it is and lets the player give up. A blank world gets the species and no years. When the player's simulation takes over, its random streams start anew from the seed and the day, so that it does not draw the numbers of the first days again.
7. **People:** after those 5 years, the New World screen places 0–60 founders (default 30, 2 of them Perpetual) on the best tile: fresh water within 3, edible biomass, neither poison nor, on the day they arrive, a warmth above 8.8 (T), from which heat takes more health than comes back to most people, and of those the one with the most food, on the land (as far as people can walk) that has the most such tiles. Nomads soon need other places. Nobody starts on a blank world: there is nothing to drink, and the People tool places them later.

`richness` 0–3 is a player setting. The start is not altered to guarantee any mineral. The New World screen lists which deposits exist.

## 2.12 Painting
Brush: circle, radius 0–8. Tools: Land (material), Water (existing body, new body, or remove), Plants (species and amount), Erase plants. Painting works paused or running. One finger stroke is one command with a list of tiles.
- Water painted on land removes land plants and the site, and drains `fireDays`. People and land animals on it move to the nearest land within 3 tiles, or drown that day.
- New bodies copy the defaults for their kind. A body with no tiles left for one day is deleted.
- **Undo:** the last 20 strokes, whether of land, water or plants. Undoing land or water restores material, water, plants and site of those tiles only. Undoing a plant stroke restores only the plants of those tiles. It does not bring back the dead. The button says so.

## 2.13 Resource tags
Computed for every tile every 30 ticks, and at once within 10 tiles of a paint stroke.

| Tag | Tile supplies it when |
|---|---|
| `fire` | `fuelAt ≥ 1` and oxygen ≥ 5 |
| `hotFire` | `fuelAt ≥ 5` and oxygen ≥ 5 |
| `coal`, `oil`, `copper`, `tin`, `lead`, `preciousMetal`, `iron`, `lodestone`, `sulfur`, `saltpetre`, `bauxite` | effective richness ≥ 3 |
| `uranium` | effective richness ≥ 1 |
| `stone` | hardness ≥ 5 |
| `sharpStone` | hardness ≥ 6 and edge ≥ 6 |
| `clay` | hardness 2–3, fertility 3–6, water within 1 |
| `sand` | hardness ≤ 2 and fertility ≤ 2 |
| `soil` | fertility ≥ 4 and poisonAt ≤ 5 |
| `water` | any water |
| `freshWater` | salt ≤ 3 and poison ≤ 2, or a well with moisture ≥ 10 |
| `saltWater` | salt ≥ 6 |
| `fishWater` | nourishment ≥ 3, acid ≤ 3 and a fish species alive in the body |
| `river` | a `RIVER` body with rain ≥ 3 |
| `wood`, `fibre`, `edible`, `sap` | a plant species with that value ≥ 5, 5, 3, 5 at biomass ≥ 20 |
| `animal`, `bigAnimal`, `tameAnimal` | a land animal in the block; size ≥ 5; temper ≤ 3 |
| `power` | a power works that ran within the last 30 days |

**Stores count too:** a settlement store holding 1 or more units of a good supplies its tag (`wood`, `fibre`, `clay`, `stone`, `sand` and each mineral) on the home tile. This is how carried or traded tin can reach a town. Wood, coal or oil in store also supply `fire`, and coal or oil supply `hotFire`, if oxygen is 5 or more.

**Distance fields:** for each of the 32 tags, a two-pass Chebyshev distance transform gives the distance to the nearest supplying tile (byte, capped at 255). `withinReach(tag, tile, reach) = distance ≤ reach`. This is exact and costs one array read.
