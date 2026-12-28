# 6. Tech tree corrections

Every change from `the earlier tree ([as tables](../archive/tech-tree-before-corrections.md))` (322 nodes) to [data/tech-tree.json](data/tech-tree.json) (323 nodes). The table was generated from the two files, so it is complete.

## 6.1 Summary
- 194 existing nodes changed, 1 node added (`riding`), 128 unchanged, none removed.
- The review's six are in the list: `gunpowder`, `steam-engine`, `coke`, `railway`, `compass`, `make-fire`.
- **Mineral change:** every `ore3`–`ore10` tag is gone. Each node now names real deposits. Electronics need `sand` (silicon), `copper` and `power`, instead of "chip-grade ore 8+".
- **New tags:** `power` (a running power works) and `sap` (a sap plant).
- **New field:** `knowledgeAny`, for true alternatives such as copper or iron tools.
- **Action data:** each action now has `mode` and `tier`.
- Several late nodes change from "required" to "improves" (for example the precision lathe now improves steam engines).
- `life-extension` keeps its requirements. Its effect slows frailty and never raises the 108–132 year limit.

## 6.2 What was checked, and how
| Check | Scope | Result |
|---|---|---|
| Read for realism, using general knowledge | All 323 nodes | 195 rows below |
| Web search on the historical claim | 13 nodes, basis **S** | Supported; sources in 6.5 |
| Reason taken from the research review, no source fetched | 2 nodes, basis **R** | Not independently confirmed |
| Judgement only | 180 nodes, basis **J** | **Not checked against a source.** Of these, those marked "Mineral split" follow from what the material is made of |
| 128 unchanged nodes | Read only | No fault noticed; no source checked |
| Script: ids, cycles, `did:` gating, tags, one giver per action | Whole file | Passed |
| Script: every node reachable when all tags exist | Whole file | 323 of 323 |

Frontier nodes and some Modern ones describe things that do not exist. They cannot be historically justified; they were checked only for sensible materials and unneeded prerequisites.

**Reachable nodes when one resource is missing from the whole world** (from the script; it ignores distance, time and chance):

| Missing | Nodes | Missing | Nodes | Missing | Nodes |
|---|---|---|---|---|---|
| copper | 245 | tin | 322 | lead | 322 |
| preciousMetal | 297 | iron | 216 | lodestone | 247 |
| sulfur | 315 | saltpetre | 319 | bauxite | 310 |
| uranium | 314 | coal | 305 | oil | 295 |
| wood | 89 | sharpStone | 45 | tameAnimal | 304 |
| river | 316 | clay | 142 | all twelve deposits | 177 |

The large drops are intended: a world without wood, iron or hard-edged stone should not reach space.

## 6.3 Changes, node by node
Format: old → **new**. In needs and experiences, `;` means "and", `/` means "any one". Basis: S = search source, R = review, J = judgement.

### Stone

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `make-fire` | Knowledge: keep-fire, sharp-stone → **keep-fire**<br>Needs: fire; stone → **fire; wood/stone** | Friction fire uses wood on wood; striking uses hard stone. Neither needs a cutting stone. `sparks` now covers friction heat as well. | R |
| `tracking` | Knowledge: gestures → **none** | Following animal signs is learned alone; it does not need gestures. | J |
| `spear` | Knowledge: sharp-stone, throwing → **sharp-stone**<br>Experiences: animalTracks; did:throw 30 → **animalTracks; did:cut 30** | A thrusting spear is a sharpened pole; throwing is not needed first. | J |

### Farming

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `storage-pits` | Knowledge: digging-stick, counting → **digging-stick** | Caching food does not need counting. | J |
| `mud-brick` | Knowledge: pottery, shelter-building → **shelter-building** | Sun-dried brick was used before pottery in the Near East. | J |
| `fermentation` | Knowledge: pottery → **water-carrying** | Drink was fermented in stone mortars about 13,000 years ago, before pottery. A container is enough. | S |
| `village-planning` | Knowledge: timber-house, counting → **shelter-building, counting** | Planned villages were also built of huts and mud brick, not only timber houses. | J |
| `riding` | Knowledge herding, knots. Experiences youngAnimal; did:herd 200. Needs tameAnimal; bigAnimal. Gives ride. | NEW NODE. Riding came long before stirrups; the action `ride` was wrongly locked behind them. | J |

### Early metal

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `ore-finding` | Knowledge: pottery → **pounding**<br>Experiences: seen ore 3+ → **seen copper/tin/lead/preciousMetal/iron 3+**<br>Needs: ore3 → **copper/tin/lead/preciousMetal/iron** | Native copper was found and hammered without smelting; pottery is not needed. | S |
| `smelting` | Needs: ore3; hotFire → **copper/tin/lead; hotFire** | Mineral split. Copper, tin and lead can be smelted in a hot charcoal or kiln fire. | J |
| `metal-casting` | Needs: ore3; hotFire; sand/clay → **copper/tin/lead/preciousMetal; hotFire; sand/clay** | Mineral split; gold and silver can also be cast. | J |
| `alloying` | Needs: ore3; hotFire → **copper; tin; hotFire** | Bronze is copper with tin. Both must be present. | J |
| `metal-tools` | Needs: ore3; hotFire → **copper; hotFire** | Mineral split: tin and lead are too soft; tools need copper. | J |
| `metal-weapons` | Needs: ore3; hotFire → **copper; hotFire** | Mineral split: weapons need copper. | J |
| `mining` | Needs: ore3; wood → **copper/tin/lead/preciousMetal/iron/bauxite/uranium/coal/sulfur/saltpetre; wood** | Mineral split: any deposit can be mined. | J |
| `bellows` | Knowledge: smelting → **make-fire, hide-scraping**<br>Experiences: did:smelt 30; windFire → **windFire; did:tendFire 200**<br>Gives: +smelt, +burnCharcoal → **+smelt, +burnCharcoal, +fireClay** | Blowing on a fire is learned at any hot fire. This also opens iron without copper, as in much of sub-Saharan Africa. | S |
| `road-building` | Knowledge: cart, village-planning → **village-planning, digging-stick**<br>Experiences: did:driveCart 50 → **heavyLoad; did:dig 200** | Roads and trackways existed without carts (for example the Inca roads). | J |
| `boat-building` | Knowledge: woodworking, sail → **woodworking, dugout-canoe** | Plank boats came from canoes and paddles; a sail is not needed. | J |
| `tally-tokens` | Knowledge: counting, pottery → **counting** | Clay tokens are found at sites older than pottery. (Whether they were for accounting is disputed.) | S |
| `stone-masonry` | Knowledge: metal-tools, geometry → **stone-axe, village-planning**<br>Experiences: did:chop 100; handled hardness 8+ → **did:chop 100; handled hardness 5+**<br>Needs: stone; ore3 → **stone** | Large stone building was done with stone tools and without formal geometry. Limestone (hardness 5) is workable. | J |
| `scales` | Knowledge: measurement, metal-casting, barter → **measurement, barter**<br>Needs: ore3 → **wood/copper; stone/copper/lead** | Early balances used stone weights and wooden beams; casting is not needed. | J |
| `coinage` | Needs: ore3; hotFire → **preciousMetal/copper; hotFire** | Mineral split: coins need gold, silver or copper. | J |
| `surgery` | Knowledge: wound-care, metal-tools → **wound-care, sharp-stone**<br>Needs: ore3 → **sharpStone/copper/iron** | Skulls were opened with stone blades long before metal. | J |

### Iron and classical

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `iron-smelting` | Knowledge: bellows, charcoal, alloying → **bellows, charcoal, pottery**<br>Experiences: did:smelt 100; seen ore 5+; hotFurnace → **seen iron 3+; hotFurnace; did:burnCharcoal 30**<br>Needs: ore5; hotFire → **iron; hotFire; clay/stone** | Alloying removed: iron working does not follow from bronze, and in much of sub-Saharan Africa copper did not come first. Clay is needed for the furnace. | S |
| `iron-tools` | Needs: ore5; hotFire → **iron; hotFire** | Mineral split. | J |
| `iron-plough` | Needs: ore5; hotFire; soil; bigAnimal → **iron; hotFire; soil; bigAnimal** | Mineral split. | J |
| `steel-making` | Needs: ore5; hotFire → **iron; hotFire** | Mineral split. | J |
| `saw` | Knowledge: iron-tools → **woodworking, (metal-tools or iron-tools)**<br>Needs: ore5; wood → **copper/iron; wood** | Copper and bronze saws came before iron ones. | J |
| `pulley` | Knowledge: wheel, cordage, iron-tools → **wheel, cordage, woodworking** | Pulleys were wooden; iron tools are not needed. | J |
| `gears` | Knowledge: wheel, geometry, metal-casting → **wheel, geometry, woodworking**<br>Needs: wood/ore3 → **wood/copper/iron** | Mill gears were made of wood; casting is not needed. | J |
| `water-wheel` | Knowledge: gears, canal → **wheel, canal, woodworking** | Simple water wheels have no gears. | J |
| `sewers` | Knowledge: aqueduct, village-planning → **mud-brick, village-planning** | The Indus cities had brick drains without aqueducts. | S |
| `public-baths` | Knowledge: aqueduct, make-fire → **sewers, make-fire** | A bath needs water supply, drainage and heat, not an aqueduct (for example the Great Bath of Mohenjo-daro). | S |
| `paved-roads` | Knowledge: road-building, concrete → **road-building, stone-masonry** | Stone paving is older than concrete. | J |
| `bridge` | Knowledge: arch, road-building → **road-building, woodworking**<br>Experiences: flood; did:buildStone 20 → **flood; did:buildRoad 20** | Timber and slab bridges need no arch. | J |
| `keel-ship` | Knowledge: boat-building, iron-tools → **boat-building, sail, (metal-tools or iron-tools)**<br>Needs: wood; water; ore5 → **wood; water; copper/iron** | Bronze Age ships had plank hulls joined without iron. | J |
| `harbour` | Knowledge: keel-ship, concrete → **keel-ship, stone-masonry** | Stone harbours came before concrete. | J |
| `library` | Knowledge: paper, stone-masonry → **scribal-school** | Clay-tablet libraries came before paper. | J |
| `accounting` | Knowledge: arithmetic, coinage → **arithmetic, tally-tokens**<br>Experiences: did:mint 30 → **did:calculate 100; debtsHeld 10** | Accounts were kept in Mesopotamia before coins. | J |
| `crossbow` | Knowledge: bow, gears, iron-tools → **bow, (metal-tools or iron-tools)**<br>Needs: wood; ore5 → **wood; copper/iron** | Early crossbows had bronze triggers and no gears. | J |
| `lead-pipes` | Needs: ore3; hotFire → **lead; hotFire** | Mineral split: this node is about lead. | J |
| `siege-engines` | Needs: wood; ore5 → **wood; fibre/animal** | Rope-and-timber stone throwers need no iron. | J |

### Medieval

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `horseshoe` | Needs: ore5; tameAnimal; bigAnimal → **iron; tameAnimal; bigAnimal** | Mineral split. | J |
| `stirrup` | Knowledge: horseshoe, tanning → **riding, tanning, (metal-casting or iron-tools)**<br>Experiences: did:shoe 10 → **did:ride 50**<br>Needs: ore5; tameAnimal; bigAnimal → **copper/iron; tameAnimal; bigAnimal**<br>Gives: ride → **+ride** | Stirrups improve riding and do not need horseshoes. | J |
| `crank` | Knowledge: gears, iron-tools → **gears**<br>Needs: ore5 → **wood/iron/copper** | Cranks were made in wood as well as iron. | J |
| `loom` | Knowledge: weaving, woodworking, gears → **weaving, woodworking** | Looms do not need gears. | J |
| `blast-furnace` | Knowledge: iron-smelting, water-wheel → **iron-smelting**<br>Experiences: did:smeltIron 200; did:turnMill 50 → **did:smeltIron 200**<br>Needs: ore5; hotFire; river; stone → **iron; hotFire; stone/clay** | Water power is a later improvement to furnace bellows, not a requirement. | J |
| `spectacles` | Needs: sand; ore3 → **sand; wood/animal/copper/iron** | Frames were bone, wood or metal. | J |
| `soap` | Knowledge: fermentation, medicine → **cooking, pottery** | Soap is boiled fat and ash; brewing and medicine are not needed. | J |
| `distillation` | Knowledge: heavy-glass, fermentation → **pottery, fermentation**<br>Needs: sand; fire; water → **clay/copper; fire; water** | Early stills were pottery or copper, not only heavy glass. | J |
| `alum-and-acids` | Experiences: did:distil 50; seen ore 4+ → **did:distil 50; seen sulfur/saltpetre/copper/iron 3+**<br>Needs: ore3; fire → **sulfur/saltpetre/copper/iron; fire** | Mineral split. Vitriol and acids come from sulfur, saltpetre, or weathered copper and iron ores. | J |
| `compass` | Knowledge: map-making, iron-tools → **map-making, cordage**<br>Needs: ore5 → **lodestone; fibre/animal** | A compass is a lodestone (or a needle rubbed on one) that can turn freely, for example hung on a thread. Iron tools are not needed. | S |
| `lateen-sail` | Knowledge: keel-ship, loom → **sail, boat-building** | A sail shape; it needs neither a keel nor a loom. | J |
| `mechanical-clock` | Needs: ore3 → **iron/copper** | Mineral split. | J |
| `positional-numbers` | Knowledge: arithmetic, paper → **arithmetic** | Place-value numbers were written on clay in Babylon; paper is not needed. | J |
| `hospital` | Knowledge: medicine, university → **medicine, village-planning** | Hospitals came before universities in several places. | J |
| `three-field-system` | Knowledge: crop-rotation, iron-plough → **crop-rotation, plough** | A crop pattern; it needs a plough but not an iron one. | J |
| `gunpowder` | Knowledge: distillation, charcoal → **charcoal, grinding**<br>Needs: ore3; hotFire → **saltpetre; sulfur; wood** | Powder is saltpetre, sulfur and charcoal, ground and mixed. Distillation and metal are not needed. | S |
| `cannon` | Knowledge: gunpowder, blast-furnace → **gunpowder, (metal-casting or blast-furnace)**<br>Experiences: did:makePowder 20; did:cast 100 → **did:makePowder 20; violenceSeen**<br>Needs: ore5; hotFire → **copper/iron; hotFire; saltpetre; sulfur** | Early cannon were cast bronze as well as iron; a blast furnace is one of two routes. | J |

### Early modern

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `movable-type` | Knowledge: block-printing, metal-casting → **block-printing, (metal-casting or pottery)**<br>Experiences: did:stamp 100; did:cast 50 → **did:stamp 100**<br>Needs: ore3; hotFire → **lead/tin/copper/clay; fire** | Movable type was made of fired clay as well as cast metal. | J |
| `printing-press` | Needs: ore3; wood; fibre/wood → **lead/tin/copper/clay; wood** | Mineral split; duplicate wood requirement removed. | J |
| `scientific-method` | Knowledge: logic, university, printing-press → **logic, university, measurement** | Systematic experiment is older than printing in some places. Measurement is stated openly. | J |
| `telescope` | Needs: sand; ore3 → **sand; wood/copper** | Tubes were wood, paper or metal. | J |
| `microscope` | Needs: sand; ore3 → **sand; wood/copper** | Early single-lens microscopes used small metal or wooden mounts. | J |
| `planetary-motion` | Knowledge: telescope, algebra, astronomy → **algebra, astronomy, geometry** | The laws of orbits were worked out from naked-eye measurements. | J |
| `chemistry` | Needs: sand; fire; ore3 → **sand; fire; copper/tin/lead/iron/sulfur/saltpetre** | Mineral split: needs something to analyse. | J |
| `gas-laws` | Knowledge: chemistry, calculus → **scientific-method, heavy-glass**<br>Experiences: steam; did:analyse 50 → **steam; did:experiment 50**<br>Gives: +analyse → **+analyse, +runSteam** | The first gas law came before both calculus and modern chemistry. | J |
| `ocean-navigation` | Knowledge: compass, astronomy, lateen-sail → **calendar, sail, boat-building**<br>Experiences: did:navigate 100 → **nightSky; did:sail 500** | Oceans were crossed by the stars, without a compass or writing. | J |
| `hull-framing` | Needs: wood; water; ore5 → **wood; water; iron/copper** | Mineral split: nails of iron or copper. | J |
| `musket` | Needs: ore5; hotFire → **iron; hotFire; saltpetre; sulfur** | Mineral split; needs powder ingredients. | J |
| `seed-drill` | Needs: ore5; soil → **iron; soil** | Mineral split. | J |
| `coke` | Knowledge: charcoal, blast-furnace, chemistry → **charcoal, blast-furnace**<br>Experiences: handled fuel 7+; did:smeltIron 200 → **handled coal 3+; did:smeltIron 200** | Coke was used for iron in 1709, before modern chemistry. | S |
| `deep-mining` | Needs: ore3; wood → **copper/tin/lead/preciousMetal/iron/bauxite/uranium/coal/sulfur/saltpetre; wood** | Mineral split: any deposit. | J |
| `mine-pump` | Needs: ore5; water → **wood/iron/copper; water** | Pumps were largely wooden. | J |
| `precision-lathe` | Needs: ore5 → **iron**<br>Gives: turnLathe → **turnLathe, +runSteam** | Mineral split. It improves steam engines (better cylinders) instead of being required for them. | J |
| `vaccination` | Knowledge: medicine, cell-theory → **medicine** | Cowpox vaccination came before cell theory. | J |
| `sanitation-science` | Knowledge: microscope, sewers → **sewers, medicine, statistics**<br>Experiences: did:observeSmall 100; epidemic → **epidemic; did:tabulate 50** | The link between water and disease was shown with maps and counts, not a microscope. | J |
| `statistics` | Knowledge: calculus, accounting → **arithmetic, accounting** | Tables of deaths were analysed before calculus. | J |
| `encyclopedia` | Knowledge: printing-press, scientific-method → **library, natural-history**<br>Experiences: did:print 500; did:archive 200 → **did:archive 200; did:write 1000** | Large encyclopedias were compiled before printing. | J |
| `canal-locks` | Knowledge: canal, gears → **canal, woodworking**<br>Experiences: did:channelWater 800; did:cutGear 50 → **did:channelWater 800** | Lock gates need carpentry, not gears. | J |
| `telegraph-semaphore` | Knowledge: lenses, writing → **telescope, writing** | Signal towers were read through telescopes. | J |

### Industrial

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `steam-engine` | Knowledge: mine-pump, gas-laws, precision-lathe → **mine-pump, (metal-casting or blast-furnace)**<br>Needs: ore5; water; hotFire → **iron; water; hotFire** | The 1712 engine came before the precision lathe; both the lathe and the gas laws become improvements. Its cylinder must be cast. | S |
| `coal-mining` | Knowledge: deep-mining, coke → **mining**<br>Experiences: handled fuel 8+ → **handled coal 3+; did:mine 100**<br>Needs: coal → **coal; wood** | Coal was dug long before coke. | J |
| `puddled-iron` | Knowledge: coke, steam-engine → **coke**<br>Needs: ore5; coal; hotFire → **iron; coal; hotFire** | Mineral split. The furnace needs coke-era iron making, not a steam engine. | J |
| `bulk-steel` | Knowledge: puddled-iron, chemistry → **coke, steam-engine, steel-making**<br>Needs: ore5; coal; hotFire → **iron; coal; hotFire**<br>Gives: pourSteel → **pourSteel, +driveTrain** | The converter blows air (steam power) through molten pig iron; formal chemistry was not required. | J |
| `machine-tools` | Needs: ore5 → **iron** | Mineral split. | J |
| `interchangeable-parts` | Needs: ore5 → **iron**<br>Gives: standardise → **standardise, +runFactory** | Mineral split. Improves factories; was not required for the first ones. | J |
| `factory-system` | Knowledge: interchangeable-parts, joint-stock → **spinning-wheel, water-wheel, banking**<br>Experiences: did:runSteam 100; crowdedLiving 20 → **did:turnMill 200; crowdedLiving 20**<br>Needs: ore5 → **river/coal; wood/iron; fibre/animal** | The first factories were water-powered spinning mills, before steam or interchangeable parts. | J |
| `power-loom` | Knowledge: loom, steam-engine → **loom, water-wheel, crank**<br>Experiences: did:weave 1000; did:runSteam 30 → **did:weave 1000; did:turnMill 30**<br>Needs: fibre; ore5; hotFire → **fibre/animal; iron; river/coal** | Early power looms could be driven by water. | J |
| `steamboat` | Needs: water; ore5; hotFire → **water; iron; hotFire** | Mineral split. | J |
| `railway` | Knowledge: steam-engine, bulk-steel, road-building → **steam-engine, road-building, iron-tools**<br>Needs: ore5; coal; hotFire → **iron; hotFire** | Early rails were cast or wrought iron; bulk steel is an improvement. Engines also burned wood. | R |
| `tunnelling` | Knowledge: railway, gunpowder → **deep-mining, gunpowder, iron-tools**<br>Experiences: did:driveTrain 30; handled hardness 8+ → **did:mine 300; handled hardness 8+**<br>Needs: stone; ore5 → **stone; iron; saltpetre; sulfur** | Tunnels were blasted before railways. | J |
| `suspension-bridge` | Knowledge: bulk-steel, mechanics-laws, bridge → **iron-tools, mechanics-laws, bridge**<br>Needs: water; ore5 → **water; iron** | Early ones hung on wrought-iron chains. | J |
| `reaper` | Knowledge: seed-drill, machine-tools → **iron-tools, gears, plough**<br>Experiences: did:drillSeed 100 → **did:sowField 1000**<br>Needs: ore5; soil → **iron; soil; bigAnimal** | Horse-drawn reapers did not need machine tools or a seed drill. | J |
| `canning` | Knowledge: bulk-steel, fermentation → **glassmaking, fermentation**<br>Experiences: did:ferment 100 → **spoiledFood; did:ferment 100**<br>Needs: ore5; edible/animal → **sand/tin; fire; edible/animal** | Food was first preserved in sealed glass, before bulk steel. | J |
| `synthetic-fertiliser` | Knowledge: chemistry, gas-laws → **chemistry, gas-laws, bulk-steel**<br>Needs: coal → **coal/oil; iron** | Ammonia synthesis needs steel pressure vessels. | J |
| `water-treatment` | Knowledge: germ-theory, steam-engine → **sanitation-science**<br>Needs: water; ore5 → **water; sand** | Sand filters came before germ theory and need no engine. | J |
| `evolution-theory` | Knowledge: cell-theory, natural-history → **natural-history, selective-breeding** | It came from field study and animal breeding, not from cell theory. | J |
| `genetics-basics` | Knowledge: evolution-theory, statistics → **natural-history, statistics, selective-planting** | Pea-breeding counts did not depend on evolution theory. | J |
| `battery` | Experiences: did:analyse 100; seen ore 6+ → **did:analyse 100; handled copper/preciousMetal 3+**<br>Needs: ore6 → **copper/preciousMetal; iron/tin/lead** | Mineral split. A cell needs two different metals. Zinc is not modelled, so any second base metal serves. | S |
| `electromagnetism` | Knowledge: battery, compass, calculus → **battery, compass**<br>Needs: ore5 → **iron; copper** | The effect was found with a battery, a wire and a compass; calculus came afterwards. | J |
| `telegraph` | Needs: ore3 → **copper** | Mineral split. | J |
| `petroleum-refining` | Knowledge: distillation, chemistry → **distillation**<br>Experiences: handled fuel 9+; oilSeep → **handled oil 3+; oilSeep** | Crude oil was distilled before modern chemistry. | J |
| `rubber` | Needs: wood; fire → **sap; fire; sulfur** | Rubber needs a plant with elastic sap (new tag `sap`), not just any woody plant, and curing needs sulfur. | J |
| `photography` | Needs: sand; ore3 → **sand; preciousMetal** | Mineral split: photographic plates need silver. | J |
| `periodic-table` | Knowledge: chemistry, statistics → **chemistry**<br>Needs: ore3 → **copper/tin/lead/iron/sulfur/saltpetre** | Mineral split; statistics was not needed. | J |
| `universal-education` | Knowledge: public-schooling, factory-system → **public-schooling, law-code** | Compulsory schooling began in some countries before factories. | J |

### Electric

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `generator` | Knowledge: electromagnetism, steam-engine, machine-tools → **electromagnetism, machine-tools**<br>Needs: ore5; ore3; coal/oil/river → **iron; copper; coal/oil/river** | Mineral split; a steam engine is one possible driver, already implied by machine tools. | J |
| `power-grid` | Needs: ore3; coal/oil/river → **copper; power** | Mineral split; now needs a running power works (`power`). | J |
| `electric-light` | Needs: sand; ore3 → **sand; copper; power** | Mineral split; needs power. | J |
| `electric-motor` | Needs: ore5; ore3 → **iron; copper** | Mineral split. | J |
| `hydroelectric` | Needs: river; stone → **river; stone; iron; copper** | Generator materials added. | J |
| `telephone` | Knowledge: telegraph, electric-motor → **telegraph**<br>Needs: ore3 → **copper** | Mineral split; an electric motor is not needed. | J |
| `radio` | Knowledge: telephone, electromagnetism → **telegraph, electromagnetism, calculus**<br>Needs: ore3 → **copper; power** | Radio waves were predicted by calculus and first used for telegraphy, not telephony. | J |
| `vacuum-tube` | Needs: sand; ore3 → **sand; copper; power** | Mineral split. | J |
| `combustion-engine` | Needs: oil; ore5; hotFire → **oil; iron; hotFire** | Mineral split. | J |
| `automobile` | Needs: oil; ore5; hotFire → **oil; iron; hotFire** | Mineral split. | J |
| `tractor` | Needs: oil; ore5; hotFire; soil → **oil; iron; hotFire; soil** | Mineral split. | J |
| `airflow-theory` | Knowledge: calculus, thermodynamics → **mechanics-laws** | Early wing studies used mechanics and tests, not thermodynamics. | J |
| `airplane` | Needs: oil; hotFire; wood/ore7 → **oil; hotFire; wood/bauxite** | Mineral split: wood or aluminium frame. | J |
| `refrigeration` | Knowledge: electric-motor, gas-laws → **gas-laws, steam-engine**<br>Experiences: did:runMotor 100; iceFormed → **did:runSteam 100; iceFormed**<br>Needs: ore3 → **copper/iron; hotFire/power** | Early cooling machines were steam-driven. | J |
| `assembly-line` | Knowledge: factory-system, electric-motor → **factory-system, interchangeable-parts, electric-motor**<br>Needs: ore5 → **iron; power** | Mineral split; relies on interchangeable parts. | J |
| `reinforced-concrete` | Needs: stone; sand; ore5 → **stone; sand; iron** | Mineral split. | J |
| `aluminium` | Experiences: seen ore 7+; did:wireTown 50 → **seen bauxite 3+; did:wireTown 50**<br>Needs: ore7; coal/oil/river → **bauxite; power** | Mineral split: aluminium comes from bauxite and electricity. | J |
| `x-rays` | Knowledge: vacuum-tube → **electromagnetism, heavy-glass, photography**<br>Experiences: did:amplify 20; woundSeen → **staticSpark; did:photograph 20**<br>Needs: ore3; sand → **sand; copper; preciousMetal** | X-rays were found with a glass discharge tube and a photographic plate, before radio valves. | J |
| `antibiotics` | Knowledge: germ-theory, statistics → **germ-theory, chemistry** | Purifying the drug needs chemistry; statistics is not required. | J |
| `blood-transfusion` | Knowledge: circulation-of-blood, refrigeration → **circulation-of-blood, antiseptics** | Transfusion came before electric refrigeration; clean technique matters. | J |
| `quantum-theory` | Knowledge: atomic-theory, vacuum-tube → **atomic-theory, thermodynamics** | It began with heat radiation and atoms, not with the valve. | J |
| `radioactivity` | Knowledge: atomic-theory, photography → **chemistry, photography**<br>Experiences: seen ore 9+; did:photograph 30 → **seen uranium 1+; did:photograph 30**<br>Needs: ore9 → **uranium** | Mineral split: found with uranium salts and photographic plates, before atomic structure was known. | J |
| `cinema` | Knowledge: photography, electric-motor → **photography, crank**<br>Needs: sand → **sand; preciousMetal** | Early cameras and projectors were hand-cranked. Film needs silver. | J |
| `welding` | Needs: ore5 → **iron; power** | Mineral split; needs power. | J |
| `sonar` | Needs: water; ore3 → **water; copper; power** | Mineral split; needs power. | J |
| `chemical-pesticides` | Needs: oil → **oil/coal/copper** | Copper sprays came before oil-based ones. | J |
| `public-health` | Knowledge: water-treatment, statistics, universal-education → **water-treatment, statistics** | Public health laws came before universal schooling. | J |

### Modern

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `rocketry` | Knowledge: airplane, chemistry, calculus → **chemistry, mechanics-laws, machine-tools, petroleum-refining, refrigeration**<br>Experiences: flashBurn; did:fly 200 → **flashBurn; did:experiment 500**<br>Needs: oil; ore7; hotFire → **oil; iron/bauxite; hotFire** | Liquid-fuel rockets did not come from aeroplanes. Liquid oxygen needs refrigeration. | J |
| `jet-engine` | Needs: oil; ore7; hotFire → **oil; iron; bauxite; hotFire** | Mineral split: steel engine, aluminium airframe. | J |
| `radar` | Needs: ore3 → **copper; power** | Mineral split. | J |
| `nuclear-fission` | Experiences: seen ore 10+; did:measureRays 100 → **handled uranium 3+; did:measureRays 100**<br>Needs: ore10 → **uranium** | Mineral split: uranium. | J |
| `nuclear-power` | Needs: ore10; water → **uranium; water; iron** | Mineral split. | J |
| `semiconductors` | Knowledge: quantum-theory, aluminium → **quantum-theory, vacuum-tube**<br>Experiences: seen ore 8+; did:amplify 200 → **did:amplify 200**<br>Needs: sand; ore8 → **sand; copper; power** | Silicon comes from sand, not from a rare ore. Follows valves and quantum theory, not aluminium. | J |
| `transistor` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `integrated-circuit` | Needs: sand; ore8 → **sand; copper; power**<br>Gives: +makeChip → **+makeChip, +compute** | Mineral split; improves computers. | J |
| `computer` | Knowledge: integrated-circuit, algebra → **vacuum-tube, algebra, logic**<br>Needs: ore8 → **sand; copper; power** | The first electronic computers used valves; integrated circuits are an improvement. | J |
| `programming` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `operating-systems` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `genetic-engineering` | Knowledge: dna-structure, programming → **dna-structure, chemistry** | Genes were spliced without programming. | J |
| `green-revolution` | Knowledge: genetic-engineering, synthetic-fertiliser, tractor → **genetics-basics, synthetic-fertiliser, chemical-pesticides**<br>Experiences: did:editGenes 30; did:driveTractor 200 → **did:crossBreed 200; did:spray 50** | It came from ordinary cross-breeding, fertiliser and pesticides, before genetic engineering. | S |
| `medical-imaging` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `gene-therapy` | Knowledge: genetic-engineering, medical-imaging → **genetic-engineering, medicine** | Needs medicine, not imaging. | J |
| `satellites` | Needs: ore7; oil → **bauxite; oil** | Mineral split: light metal is aluminium (bauxite). | J |
| `space-flight` | Needs: ore7; oil → **bauxite; oil** | Mineral split: light metal is aluminium (bauxite). | J |
| `global-positioning` | Knowledge: satellites, relativity → **satellites, relativity, computer**<br>Needs: ore8 → **sand; copper; power** | Receivers compute their position. | J |
| `fibre-optics` | Needs: sand; ore8 → **sand; copper; power**<br>Gives: sendLight → **sendLight, +shareOnline** | Mineral split; improves the internet instead of being required for it. | J |
| `computer-networks` | Needs: ore3; ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `internet` | Knowledge: computer-networks, fibre-optics, satellites → **computer-networks**<br>Needs: ore8 → **sand; copper; power** | The first internet links ran over telephone lines and radio. | J |
| `mobile-phone` | Knowledge: radio, integrated-circuit, satellites → **radio, telephone, integrated-circuit**<br>Needs: ore8 → **sand; copper; power** | Mobile phones use ground masts, not satellites. | J |
| `containers-shipping` | Needs: water; oil; ore5 → **water; oil; iron** | Mineral split. | J |
| `ship-engineering` | Knowledge: steamboat, welding, sonar → **steamboat, welding, hydrostatics**<br>Needs: water; ore5 → **water; iron** | Mineral split; sonar is not needed to build ships. | J |
| `solar-panels` | Experiences: did:makeChip 200; drought → **did:makeChip 200; lightBent**<br>Needs: sand; ore8 → **sand; copper** | Drought has nothing to do with solar cells; light does. | J |
| `wind-turbine` | Knowledge: airflow-theory, generator, plastics → **windmill, generator**<br>Needs: ore5 → **iron; copper** | Electric windmills came before plastics and wing theory. | J |
| `industrial-robots` | Needs: ore5; ore8 → **iron; sand; copper; power** | Mineral split. | J |
| `composite-materials` | Knowledge: plastics, aluminium → **plastics, glassmaking** | Glass fibre in resin; aluminium is not needed. | J |
| `climate-science` | Knowledge: weather-science, satellites, computer → **weather-science, computer, thermodynamics**<br>Experiences: did:orbit 100; drought → **did:compute 200; drought**<br>Needs: none → **power** | The first computed climate models came before weather satellites were used for it. | J |
| `recycling` | Needs: oil → **power** | Recycling uses waste plastic and power, not fresh oil. | J |

### Frontier

| Node | Change (old → new) | Why | Basis |
|---|---|---|---|
| `machine-learning` | Knowledge: programming, statistics → **programming, statistics, calculus**<br>Needs: ore8 → **sand; copper; power** | Mineral split; the usual method needs calculus. | J |
| `artificial-intelligence` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `autonomous-vehicles` | Needs: ore8; coal/oil/river → **sand; copper; power** | Mineral split. | J |
| `robotic-farming` | Needs: ore8; soil → **sand; copper; power; soil** | Mineral split. | J |
| `vertical-farming` | Knowledge: robotic-farming, solar-panels, reinforced-concrete → **electric-light, reinforced-concrete, synthetic-fertiliser**<br>Experiences: crowdedLiving 50; did:autoFarm 50 → **crowdedLiving 50; did:light 100**<br>Needs: water; edible → **water; edible; power** | Indoor farms with electric light exist without robots or solar panels. | J |
| `cultured-meat` | Knowledge: gene-therapy, refrigeration → **cell-theory, genetic-engineering, refrigeration**<br>Experiences: did:treatGenes 50 → **did:editGenes 50**<br>Needs: animal → **animal; power** | Grown from animal cells; gene therapy is not needed. | J |
| `desalination` | Knowledge: water-treatment, solar-panels → **water-treatment, distillation**<br>Experiences: drought; saltCrust → **drought; saltCrust; did:purify 50**<br>Needs: saltWater → **saltWater; power/hotFire** | Sea water was first desalted by boiling; solar panels are not needed. | J |
| `atmosphere-processing` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `water-reclamation` | Knowledge: desalination, recycling → **desalination, public-health**<br>Needs: water → **water; power** | Depends on water cleaning, not on plastic recycling. | J |
| `personalised-medicine` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `prosthetics` | Needs: ore7 → **sand; copper; power; bauxite/oil**<br>Name: Prosthetics → **Bionic prosthetics** | Renamed: simple wooden limbs are ancient; this node is the powered kind. Mineral split. | J |
| `neural-interface` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `fusion-power` | Knowledge: nuclear-power, quantum-theory, artificial-intelligence → **nuclear-power, quantum-theory, superconductors**<br>Experiences: did:runReactor 200; did:trainModel 200 → **did:runReactor 200; did:experiment 2000**<br>Needs: water; ore8 → **water; sand; copper; power** | Speculative node. Artificial intelligence dropped; strong magnets need superconductors. | J |
| `superconductors` | Needs: ore8 → **lead/tin; power** | Lead and tin superconduct when very cold. | J |
| `maglev` | Needs: ore8 → **iron; copper; power** | Mineral split. | J |
| `reusable-rockets` | Knowledge: space-flight, artificial-intelligence → **space-flight, programming**<br>Needs: ore7; oil; hotFire → **bauxite; oil; hotFire** | Needs control software, not artificial intelligence. Mineral split. | J |
| `space-station` | Knowledge: space-flight, water-reclamation → **space-flight**<br>Experiences: did:crewOrbit 100; did:reclaim 50 → **did:crewOrbit 100**<br>Needs: ore7; oil → **bauxite; oil** | The first stations did not reclaim water. Mineral split. | J |
| `closed-habitat` | Knowledge: space-station, vertical-farming → **space-station, vertical-farming, water-reclamation**<br>Needs: ore7; water; edible → **bauxite; water; edible** | Mineral split. Water reclamation is now stated here, not on the first space station. | J |
| `moon-base` | Needs: ore7; oil → **bauxite; oil** | Mineral split: light metal is aluminium (bauxite). | J |
| `planetary-travel` | Needs: ore7 → **bauxite; sand; copper; power** | Mineral split (speculative node). | J |
| `asteroid-mining` | Needs: ore7 → **bauxite; sand; copper; power** | Mineral split (speculative node). | J |
| `nanotechnology` | Knowledge: integrated-circuit, quantum-theory, artificial-intelligence → **integrated-circuit, quantum-theory, chemistry**<br>Experiences: did:makeChip 1000; did:trainModel 100 → **did:makeChip 1000**<br>Needs: ore8 → **sand; copper; power** | Artificial intelligence is not needed. Mineral split. | J |
| `quantum-computing` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `3d-printing` | Needs: oil → **oil; sand; copper; power** | Electronics needed as well as plastic. | J |
| `self-repairing-materials` | Needs: ore8 → **oil; power** | Mineral split: resin based. | J |
| `weather-control` | Needs: ore8 → **sand; copper; power** | Mineral split (speculative node). | J |
| `terraforming` | Needs: ore8 → **sand; copper; power** | Mineral split (speculative node). | J |
| `swarm-robotics` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `brain-emulation` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |
| `interstellar-probe` | Needs: ore8 → **sand; copper; power** | Mineral split (speculative node). | J |
| `global-digital-library` | Needs: ore8 → **sand; copper; power** | Mineral split: electronics need sand, copper and power. | J |

## 6.4 Unchanged nodes
- **Stone:** `gestures`, `speech`, `sharp-stone`, `pounding`, `digging-stick`, `throwing`, `keep-fire`, `cooking`, `torch`, `scavenging`, `hide-scraping`, `clothing`, `cordage`, `knots`, `basketry`, `fishing`, `traps`, `shelter-building`, `herb-lore`, `wound-care`, `midwifery`, `water-carrying`, `food-drying`, `bow`, `needle-sewing`, `rafting`, `counting`, `storytelling`, `cave-art`
- **Farming:** `seed-gathering`, `farming`, `herding`, `dog-taming`, `grinding`, `pottery`, `granary`, `irrigation`, `well-digging`, `crop-rotation`, `selective-planting`, `selective-breeding`, `manure`, `hoe`, `stone-axe`, `woodworking`, `timber-house`, `weaving`, `woven-cloth`, `tanning`, `salting`, `milking`, `animal-traction`, `plough`, `sledge`, `dugout-canoe`, `barter`, `calendar`
- **Early metal:** `charcoal`, `kiln`, `wheel`, `cart`, `potters-wheel`, `sail`, `writing`, `arithmetic`, `measurement`, `geometry`, `law-code`, `scribal-school`, `dyeing`, `arch`, `fortification`, `canal`, `glassmaking`, `astronomy`
- **Iron and classical:** `lever-mechanics`, `water-mill`, `concrete`, `aqueduct`, `map-making`, `philosophy`, `logic`, `natural-history`, `anatomy`, `medicine`, `quarantine`, `paper`, `crop-science`, `hydrostatics`
- **Medieval:** `horse-collar`, `windmill`, `spinning-wheel`, `wheelbarrow`, `chimney`, `heavy-glass`, `lenses`, `rudder`, `algebra`, `university`, `block-printing`, `guild-apprenticeship`, `banking`, `perspective-drawing`, `cathedral-engineering`
- **Early modern:** `public-schooling`, `calculus`, `mechanics-laws`, `thermometer`, `barometer`, `circulation-of-blood`, `cell-theory`, `enclosed-breeding`, `joint-stock`, `newspaper`
- **Industrial:** `germ-theory`, `antiseptics`, `anaesthesia`, `electrostatics`, `thermodynamics`, `trade-unions`
- **Electric:** `plastics`, `atomic-theory`, `relativity`, `weather-science`, `pasteurisation`
- **Modern:** `dna-structure`, `organ-transplant`
- **Frontier:** `life-extension`

## 6.5 Sources for basis S
| Nodes | Source | What it supports |
|---|---|---|
| `gunpowder` | [History of gunpowder](https://en.wikipedia.org/wiki/History_of_gunpowder) | Charcoal, sulfur and saltpetre, mixed by Chinese alchemists in the 9th century |
| `steam-engine` | [Newcomen engine](https://www.wikipedia.org/wiki/Newcomen_engine) | Working engines from 1712. That the precision lathe came later is general knowledge, not checked |
| `coke` | [Rebus history of technology](https://press.rebus.community/historyoftech/?p=838) and other search results | Darby smelted iron with coke about 1709 |
| `compass` | [History of the compass](https://en.wikipedia.org/wiki/History_of_the_compass) | Lodestone devices in Han China; later needles floated, pivoted or hung on a thread |
| `ore-finding` | [Old Copper complex](https://en.wikipedia.org/wiki/Old_Copper_complex) | Native copper hammered without smelting |
| `iron-smelting`, `bellows` | [Iron metallurgy in Africa](https://en.wikipedia.org/wiki/Iron_metallurgy_in_Africa) | Copper generally did not come before iron in sub-Saharan Africa. Whether iron was invented there independently is disputed |
| `sewers`, `public-baths` | [Sanitation of the Indus Valley Civilisation](https://en.wikipedia.org/wiki/Sanitation_of_the_Indus_Valley_Civilisation) | Brick drains and the Great Bath. No source stated outright that there was no aqueduct |
| `tally-tokens` | [Token finds at 'Ain Ghazal](https://sites.utexas.edu/dsb/ain-ghazal/token-finds-at-pre-pottery-neolighic-ain-ghazal-jordan-a-formal-and-technological-analysis/) | Clay tokens at pre-pottery sites; their use for accounting is disputed |
| `fermentation` | [Raqefet Cave study](https://cris.haifa.ac.il/en/publications/fermented-beverage-and-food-storage-in-13000y-old-stone-mortars-a/) | Brewing in stone mortars about 13,000 years ago |
| `battery` | [Voltaic pile](https://en.wikipedia.org/wiki/Voltaic_pile) | Volta's pile used zinc with copper or silver. Other metal pairs also gave the effect in his earlier work |
| `green-revolution` | [USDA timeline](https://www.ars.usda.gov/oc/timeline/green) and other search results | Borlaug's wheat came from cross-breeding in the 1940s to 1960s |

These were read as search summaries, not as full pages.

## 6.6 Known simplifications kept
- **Zinc, mercury, rock salt, limestone-as-lime and rare metals are not modelled.** Brass, mercury barometers, inland salt and gas mantles therefore have no material rule.
- `cordage` still needs `sharp-stone`, `dog-taming` still needs `cooking`, and `pottery` still needs `make-fire`. Each usually came in that order; none is strictly necessary.
- `power-grid` still needs `joint-stock` and `trade-unions` still needs `newspaper`; both are social simplifications.
