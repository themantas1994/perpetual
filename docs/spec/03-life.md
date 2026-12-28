# 3. Plants and animals

Owner package: `core.nature`. Tunables: `NatureRates`. All species values are (T).

## 3.1 Tolerance
Every species and every individual animal or human has: `warmthMin, warmthMax, oxygenMin, poisonMax, saltMax` (0–10).

`stress = max(0, warmthMin−w) + max(0, w−warmthMax) + 2*max(0, oxygenMin−oxygen) + max(0, poison−poisonMax)`, where `w` is effective warmth and `poison = max(poisonAt(tile), air.poison)`.
`saltMax` applies to drinking and, for water life, to the body it lives in.

## 3.2 Species model
- **Both:** id, name, kind, colour, tolerance.
- **Plants:** `growth` (per 10 days), `woody`, `fibre`, `edible`, `sap` (0–10), `habitat` (`LAND`, `SHORE`, `WATER`).
- **Animals:** `diet` (plant ids, animal ids), `size` 0–10, `temper` 0–10 (3 or less can be tamed), `speed` tiles per day, `litter`, `gestationDays`, `matureDays`, `lifespanDays`, `habitat`, `flies`, `capShare`.

`sap` exists because rubber needs a sap plant. `flies` exists because flight is learned from watching birds.

## 3.3 Plants
Stored as biomass 0–100 per tile per species. A tenth of the rows update each tick, so each tile updates every 10 days:
```
G = growthFactor(t) * warmthFit(species, region)      warmthFit = 1 inside range, falls to 0 two points outside
total = sum of biomass on tile
if G*100 > total: B += growth * G * B * (1 − total/(100*G))
else:             B −= 0.05 * B
```
Fractions are rounded by chance. If B ≥ 30, with chance 0.1 it seeds one random suitable neighbour with 2. A species dead everywhere is extinct and recorded. `alive` on the species keeps that it was there at the last count, so this is reported once, also after a load.

**Adaptation:** the world is split into 16×16-tile regions. Each region keeps a warmth and poison tolerance shift per species. While a species is stressed there but alive, the shift moves 0.02 per year towards local conditions, at most 2 from the species value. Fast change outruns it.

| Id | Plant | Growth | Woody | Fibre | Edible | Sap | Habitat | Warmth | Poison max |
|---|---|---|---|---|---|---|---|---|---|
| 0 | Meadow grass | 0.25 | 0 | 3 | 1 | 0 | LAND | 3–9 | 3 |
| 1 | Wild grain | 0.22 | 0 | 2 | 8 | 0 | LAND | 5–8.5 | 2 |
| 2 | Wild pulses | 0.20 | 0 | 1 | 7 | 0 | LAND | 4.5–8.5 | 2 |
| 3 | Berry bush | 0.12 | 3 | 1 | 6 | 0 | LAND | 3–8 | 3 |
| 4 | Root tubers | 0.12 | 0 | 0 | 8 | 0 | LAND | 6–10 | 3 |
| 5 | Broadleaf tree | 0.04 | 9 | 2 | 3 | 1 | LAND | 4–8 | 4 |
| 6 | Conifer | 0.04 | 9 | 2 | 1 | 1 | LAND | 1.5–6.5 | 4 |
| 7 | Palm | 0.05 | 7 | 6 | 6 | 0 | LAND | 7–10 | 3 |
| 8 | Sap tree | 0.04 | 8 | 1 | 0 | 8 | LAND | 7.5–10 | 3 |
| 9 | Flax | 0.18 | 1 | 9 | 3 | 0 | LAND | 4–8 | 2 |
| 10 | Reed | 0.20 | 2 | 8 | 1 | 0 | SHORE | 3–9.5 | 4 |
| 11 | Dry scrub | 0.06 | 6 | 3 | 1 | 0 | LAND | 5–10 | 5 |
| 12 | Water weed | 0.25 | 0 | 2 | 2 | 0 | WATER | 2–9.5 | 3 |

Dry scrub uses `wet = clamp(moisture/20, 0, 1)`. Seeding at generation: each species on 25% of suitable tiles at 10–60 biomass.

## 3.4 Animals
Individuals in flat arrays, at most 20,000. Each updates every third tick (`slot % 3 == tick % 3`) with three days of effects.

| Id | Animal | Size | Temper | Speed | Litter | Gestation | Mature | Lifespan (y) | Eats | Habitat | Warmth | O2 min | Cap share | Start |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 0 | Deer | 5 | 5 | 6 | 1 | 200 | 500 | 14 | grass, berry, broadleaf | LAND | 2–8 | 3 | 12% | 500 |
| 1 | Wild goat | 4 | 3 | 5 | 2 | 150 | 400 | 14 | grass, scrub, berry | LAND | 2–9 | 2.5 | 10% | 350 |
| 2 | Wild cattle | 8 | 3 | 4 | 1 | 280 | 700 | 18 | grass, grain | LAND | 2–9 | 3 | 8% | 300 |
| 3 | Wild horse | 7 | 3 | 9 | 1 | 335 | 900 | 24 | grass | LAND | 2–8.5 | 3 | 6% | 200 |
| 4 | Boar | 5 | 6 | 4 | 5 | 115 | 300 | 12 | tubers, berry, broadleaf | LAND | 3–9 | 3 | 7% | 250 |
| 5 | Rabbit | 1 | 4 | 4 | 5 | 31 | 130 | 6 | grass, pulses | LAND | 2–8.5 | 3 | 13% | 700 |
| 6 | Wildfowl | 1 | 3 | 8 | 6 | 28 | 180 | 7 | grain, pulses, grass | LAND, flies | 2–9.5 | 3 | 10% | 500 |
| 7 | Rat | 0.5 | 6 | 2 | 6 | 22 | 60 | 2 | grain, tubers, human stores | LAND | 3–10 | 2.5 | 8% | 300 |
| 8 | Wolf | 4 | 3 | 8 | 4 | 63 | 600 | 11 | deer, goat, boar, rabbit | LAND | 1–8 | 3 | 3% | 80 |
| 9 | Great cat | 6 | 9 | 7 | 3 | 110 | 1000 | 14 | cattle, horse, deer, boar | LAND | 4–10 | 3 | 2% | 40 |
| 10 | Bear | 7 | 8 | 5 | 2 | 220 | 1500 | 24 | berry, fish, deer | LAND | 1–7.5 | 3 | 1% | 30 |
| 11 | Small fish | 1 | 5 | 3 | 8 | 10 | 200 | 4 | water weed | WATER | 1.5–9.5 | 2 | 14% | 900 |
| 12 | Large fish | 4 | 5 | 5 | 4 | 20 | 700 | 10 | small fish | WATER | 1.5–9 | 2.5 | 4% | 150 |
| 13 | Shellfish | 1 | 1 | 0 | 6 | 15 | 300 | 6 | water weed | WATER | 1–9 | 1.5 | 2% | 100 |

All start with `poisonMax` 3 and `saltMax` 3, except: small fish, large fish and shellfish have `saltMax` 10, and shellfish have `poisonMax` 2. A tamed wolf is a dog. `tameAnimal` counts land animals only.

### Animal update (per day; multiply by 3)
1. **Energy** (0–100): −`(2 + 0.4 × size)`. At 0, health falls 10 per day. Stress costs `stress × 4` health per day. Health regains 3 when unstressed and fed.
2. **Drink:** land animals need water with salt ≤ `saltMax` within 6 tiles, else −8 health. Drinking poisoned or acid water costs `waterHarm × 20`.
3. **Flee:** if a hunter of its species or an armed human is within 2 tiles, move `speed` away; success chance `speed / (speed + hunterSpeed)`.
4. **Eat when energy < 70:** plant eaters move to the best tile within `speed` and eat up to `0.2 × (size + 1)` biomass a day; each point gives `8 × max(1, edible)` energy, up to 100. Hunters attack prey within `speed`; success `0.25 × size/preySize`, clamped 0.05–0.6; a kill gives +60 energy. Then, for a dangerous animal, step 4a below.
5. **Breed:** mature female, energy > 60, not pregnant, mature male of the species within 4 tiles: chance 0.01 per day × taper. Birth after gestation, then a rest of the same length (`restUntil`). Energy −30.
6. **Die:** health 0, or age beyond lifespan × (0.9–1.1, worked out from the animal's id, so it stays the same). Leaves a corpse sign for 30 days and `size × 8` food for finders.

### Attacks on people
Step 4a, after eating. All numbers are (T). A species is **dangerous** if it eats animals, its size is 4 or more and its habitat is not `WATER`; of the default species these are wolf, great cat and bear. Tamed animals (`owner` ≥ 0) never attack.

A dangerous animal that found nothing to eat in step 4 of this update and has energy below 40 attacks with chance `0.01 × temper/5`, once per update (every third day; this chance is not multiplied by 3). Roll this first, and look for a victim only if it passes.
The victim is the nearest person within `speed` tiles, the lowest id if equal. Never chosen: anyone under 2 (carried), away (`awayUntil` > tick), on water, or on the tile of their own `home` site. With no such person nothing happens.
```
power(p) = strength × body factor (4.7) × (1 + best ARM E, 0 if none)
attack   = size/10 × (0.5 + temper/10)
defence  = power(victim) + 0.5 × min(4, sum of power of the others aged 12+ within 2 tiles of the victim)
guard    = 1/(1 + 0.3 × G)   if the victim is within 5 tiles of their settlement's home, else 1
hit      = min(0.6, attack/(attack + defence)) × guard
```
`G` is the larger of the settlement's `Aid.GUARD` and the highest `siteLevel` of a `WALL` site within 5 tiles of its home.
- **Hit:** the victim loses `min(60, 8 × size)` health through `hurt(…, ACCIDENT, …)`, their `wound` rises by the same amount (at most 100), and the animal gains 20 energy. An `INJURY` event is raised (13.4).
- **Miss:** the animal is driven off and loses `min(50, 10 × defence)` health.

If the victim's health is 0, `LifecycleSystem` ends the life that same day with cause `ACCIDENT`. Random numbers come from the `NATURE` stream. `bestEffect(…, ARM, …)` is asked only for people who know an ARM action.

| Protection | Effect |
|---|---|
| Guarding, walls | `guard`: `G` 2 gives × 0.63, `G` 5 gives × 0.4 |
| Arms | Raise `power`, so fewer hits and a worse-hurt animal |
| Buildings | Nobody is attacked on their own home tile |
| Groups | Others within 2 tiles add half their power |

By arithmetic, not by a run, 30 founders in a default world meet about 2 attacks a year at worst, about 1 of them a hit. The balance runs (C3) check it; the first number to lower is 0.01.

### The 20,000 cap
`capShare` gives each default species a ceiling of its share × 20,000. New species get 3%, and if shares exceed 100% all are scaled down to fit. Breeding chance × `clamp((ceiling − count)/(0.2 × ceiling), 0, 1)`, and × `clamp((20,000 − total)/2,000, 0, 1)`. A litter is cut short at the cap. Player placement past the cap is refused.

### Inheritance and adaptation
Each tolerance = average of the parents + normal(0, 0.05), change limited to 0.2 from that average. So slow change can be followed; fast change kills.

## 3.5 Food web and named consequences
Weed → small fish → large fish → bear, people. Grass and scrub → grazers → wolf, great cat → people. Salted or poisoned water kills plants beside it, then grazers, then hunters. Rats eat 0.1 food per day each from stores within 2 tiles and spread disease (4.13).

## 3.6 Herds
While a settlement has fewer tame animals than its herders can keep, a day of `HERD` also tames the nearest wild land animal of temper 3 or less within 4 tiles. A tamed animal has `owner` (a settlement). It stays within 5 tiles of home, breeds at ×1.5 and its temper falls 0.1 per generation (minimum 0). If the settlement dies, it turns wild.

## 3.7 Player-made species
Any field can be set within its range. A species must have at least one food (animals) or non-zero growth (plants). Editing a species changes the species values at once and shifts living individuals by the same amount.
