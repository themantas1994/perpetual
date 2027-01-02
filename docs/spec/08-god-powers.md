# 8. God powers

Owner package: `core.god`. Each power is a `Command` (types in [13](13-contracts.md)). Commands run at the start of a tick in the order received, or at once while paused. Every command returns `Ok` or `Refused(reason)`. A refused command changes nothing.

## 8.1 Commands
| Command | Effect | Refused when |
|---|---|---|
| `Paint(tiles, material)` | Sets land; removes water from those tiles; replaces the site and `mined` = 0 | `UNKNOWN_MATERIAL`, `OUT_OF_MAP`, `EMPTY_SELECTION` |
| `PaintWater(tiles, body)` | Sets water (body 0 removes water). Moves or drowns those there (2.12) | `UNKNOWN_BODY`, `OUT_OF_MAP`, `EMPTY_SELECTION` |
| `CreateWater(kind, values)` | New body; returns its id | `LIMIT_REACHED` (200), `VALUE_OUT_OF_RANGE` |
| `EditWater(body)` | Changes name, kind or properties | `UNKNOWN_BODY`, `VALUE_OUT_OF_RANGE` |
| `SetAir(patch)` | Sets base and current air values | `VALUE_OUT_OF_RANGE` |
| `DefineMaterial(material)` | Adds or edits a material. Editing changes all its tiles | `LIMIT_REACHED`, `VALUE_OUT_OF_RANGE`, `NAME_TAKEN`, `NAME_EMPTY` |
| `DefineSpecies(species)` (plant or animal) | Adds or edits a species | `LIMIT_REACHED`, `VALUE_OUT_OF_RANGE`, `NAME_TAKEN`, `NO_FOOD_GIVEN` |
| `SpawnAnimals(species, tile, count)` | Places up to 100 adults on the tile and those within 3 | `ANIMAL_LIMIT`, `UNKNOWN_SPECIES`, `WRONG_HABITAT` |
| `SetPlants(tiles, species, biomass)` | Sets biomass 0–100 on those of the tiles that suit the species' habitat and skips the others; 0 clears it. Species −1 with biomass 0 clears every plant on the tiles (the eraser), so that one stroke is one command and one undo | `UNKNOWN_SPECIES` (also −1 with another biomass), `WRONG_HABITAT` when no tile suits, `VALUE_OUT_OF_RANGE`, `OUT_OF_MAP`, `EMPTY_SELECTION` |
| `EditAnimal(id, patch)` | Health, energy, age, tolerances, tile, tame | `NOT_FOUND`, `VALUE_OUT_OF_RANGE`, `WRONG_HABITAT` |
| `RemoveAnimal(id)` | Removes it, no corpse | `NOT_FOUND` |
| `PlaceHuman(tile, sex, ageYears, perpetual)` | A new person with random genes and no knowledge | `HUMAN_LIMIT`, `ON_WATER`, `OUT_OF_MAP`, `VALUE_OUT_OF_RANGE` (age 0–100) |
| `EditHuman(id, patch)` | Name, tile, health, needs, traits, maximum age, tolerances, age, wound | `NOT_FOUND`, `VALUE_OUT_OF_RANGE` (maximum age must stay 108–132; age below it), `ON_WATER`, `NAME_EMPTY` |
| `GrantNode(human, node)` | Gives a node and missing earlier ones (5.9) | `NOT_FOUND`, `UNKNOWN_NODE`, `ALREADY_KNOWN` |
| `ForgetNode(human, node)` | Removes a node and its skill, and known nodes that need it | `NOT_FOUND`, `UNKNOWN_NODE`, `NOT_KNOWN` |
| `EditMemory(human, index)` | Deletes one memory | `NOT_FOUND` |
| `Heal(id)` | Health 100, needs 0, no infection or wound | `NOT_FOUND` |
| `Kill(id)` | Death by `GOD`; a Perpetual's soul follows 7.2 | `NOT_FOUND` |
| `SetPerpetual(id, value)` | Gives or removes a soul (7.5) | `NOT_FOUND`, `ALREADY_SET` |
| `RemoveSoul(soul)` | Deletes a waiting soul | `NOT_FOUND`, `SOUL_NOT_WAITING` |
| `RemoveRecord(id)` | Destroys a record | `NOT_FOUND` |
| `EditSite(tile, type, level, condition)` | Places, changes or removes (type 0) a site | `ON_WATER`, `OUT_OF_MAP`, `VALUE_OUT_OF_RANGE`; bridge only on water |
| `EditTile(tile, moisture, fatigue, taint, hold)` | Sets any of the three on a land tile. With `hold`, `EnvironmentSystem` puts those values back at the end of its update every day, so a later system moves them for one day at most; nothing runs when no tile is held. Without `hold`, any hold on the tile is released, the values are set once, and moisture drifts back to what weather and water give (2.6) while pollution fades as usual. No values and no `hold` only releases. A hold does nothing while the tile is under water. Shown to the player only when tile editing is on (11.3) | `OUT_OF_MAP`, `ON_WATER`, `VALUE_OUT_OF_RANGE` (0–100) |
| `EditSettlement(id, patch)` | Name, stock, order | `NOT_FOUND`, `VALUE_OUT_OF_RANGE`, `NAME_EMPTY` |
| `Disaster(kind, tile, radius 1–20)` | See 8.2 | `NOTHING_TO_AFFECT`, `NO_OXYGEN_FOR_FIRE`, `VALUE_OUT_OF_RANGE`, `OUT_OF_MAP`; `LIMIT_REACHED` for `DISEASE` while all 8 strains are in use |
| `UndoPaint` | Restores the last paint stroke (2.12) | `NOTHING_TO_UNDO` |

**Limits:** `PlaceHuman` is refused when living + unborn is 10,000. `SpawnAnimals` past 20,000 is refused whole, not cut down.

**Who handles what:** `PaintHandler`: Paint, PaintWater, SetPlants, CreateWater, EditWater, SetAir, DefineMaterial, UndoPaint. `NatureHandler`: DefineSpecies, SpawnAnimals, EditAnimal, RemoveAnimal. `GodHandler`: all others. The rule of `SetPlants` itself is `core.nature`'s `setPlants`; `PaintHandler` notes the tiles before it calls it and forgets the note if the command is refused.

## 8.2 Disasters
| Kind | Effect |
|---|---|
| `STORM` | A storm at the place for 3 days: 3 lightning strikes a day, moisture +30, sites −10 a day |
| `DROUGHT` | World-wide drought for 120 days (radius ignored, and the screen says so) |
| `FLOOD` | Land in the radius within 3 of water floods for 5 days |
| `FIRE` | Lights every tile in the radius that can burn. Tiles that cannot are skipped. It counts as natural fire (2.8) |
| `DISEASE` | A new random strain infects up to 5 people in the radius |
| `CALM` | Ends storms and drought and puts out fires in the radius. It has its entry in the chronicle, but nobody remembers it as a disaster (4.15) |

Volcanoes, earthquakes and meteors are not included.

## 8.3 Watching
Speed, camera, follow, pins and filters are not commands and do not change the world, so they do not affect the random results.

## 8.4 What cannot be altered
World size, the seed, the past (chronicle) and the hard limits in 1.6. Ordinary people cannot be given a maximum age outside 108–132.
