# Corrected tech tree: 323 nodes

Generated from `tech-tree.json`, which wins if they differ. **Within reach** must be present to learn and to use the node.

## Stone

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Gestures | none | group years 1+ | nothing | signal |
| Speech | Gestures | group years 3+ | nothing | talk |
| Sharp stone | none | handled material with hardness 6+, edge 6+ | sharp stone | cut |
| Pounding | none | handled material with hardness 5+; has done 'eat' 30 times | stone | crack |
| Digging stick | none | has done 'eat' 100 times; seen material with fertility 3+ | wood | dig |
| Throwing | none | has done 'flee' 10 times; handled material with hardness 3+ | stone | throw |
| Keep fire | none | sees natural fire | fire | tend fire |
| Cooking | Keep fire | sees cooked by fire | fire | cook |
| Make fire | Keep fire | sees sparks | fire; wood or stone | light fire |
| Torch | Keep fire | sees night sky; has done 'tend fire' 20 times | fire; wood or fibre | carry fire |
| Tracking | none | sees animal tracks | animal | track |
| Scavenging | Sharp stone | sees dead animal | animal; sharp stone | butcher |
| Spear | Sharp stone | sees animal tracks; has done 'cut' 30 times | wood; sharp stone; animal | hunt |
| Hide scraping | Scavenging | has done 'butcher' 10 times | animal; stone | scrape |
| Clothing | Hide scraping | sees cold night | animal or fibre | wear hides |
| Cordage | Sharp stone | has done 'cut' 40 times | fibre or animal | twist |
| Knots | Cordage | has done 'twist' 20 times | fibre or animal | tie |
| Basketry | Cordage | has done 'twist' 40 times | fibre | carry |
| Fishing | Cordage, Spear | sees fish seen | fish water; fibre or animal | fish |
| Traps | Knots, Tracking | has done 'track' 20 times; has done 'tie' 10 times | animal; wood or fibre | trap |
| Shelter building | Cordage, Digging stick | sees cold night; has done 'shelter natural' 30 times | wood | build hut |
| Herb lore | Speech | sees illness seen; has done 'eat' 500 times | edible | treat herbs |
| Wound care | Cordage | sees wound seen | fibre or animal | bind |
| Midwifery | Speech | sees birth seen; births attended 2+ | nothing | assist birth |
| Water carrying | Hide scraping | sees drought | fresh water; animal | carry water |
| Food drying | Sharp stone | sees dried food | animal or edible | dry |
| Bow | Spear, Cordage | has done 'hunt' 30 times; sees bent branch | wood; fibre or animal | shoot |
| Needle sewing | Clothing, Sharp stone | has done 'wear hides' 100 times | animal or fibre | sew |
| Rafting | Knots | sees floating log | wood; water | raft |
| Counting | Speech | stores kept 5+ | nothing | count |
| Storytelling | Speech | group years 10+; deaths seen 3+ | nothing | tell story |
| Cave art | Gestures | sees colored earth | stone | draw |

## Farming

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Seed gathering | Basketry | has done 'carry' 30 times | edible | gather seed |
| Farming | Sharp stone, Seed gathering | sees seed sprouting; seen material with fertility 5+ | edible; soil; water | sow field |
| Herding | Traps, Speech | sees young animal; has done 'track' 50 times | tame animal | herd |
| Dog taming | Cooking, Speech | sees young animal | tame animal | guard dog |
| Grinding | Pounding, Seed gathering | has done 'crack' 100 times | stone; edible | grind |
| Pottery | Make fire | sees clay hardened | clay; fire | fire clay |
| Storage pits | Digging stick | sees spoiled food; has done 'dig' 40 times | edible or animal | store food |
| Granary | Storage pits, Shelter building | stores kept 30+ | wood or stone or clay | better store food |
| Irrigation | Farming | sees flood; has done 'sow field' 200 times | fresh water; soil | channel water |
| Well digging | Digging stick, Water carrying | sees drought; has done 'dig' 100 times | water | dig well |
| Crop rotation | Farming, Counting | sees soil tired | soil; edible | better sow field |
| Selective planting | Farming | has done 'sow field' 400 times | soil; edible | better gather seed |
| Selective breeding | Herding | has done 'herd' 400 times | tame animal | better herd |
| Manure | Farming, Herding | sees rich growth | tame animal; soil | fertilise |
| Hoe | Farming, Knots | handled material with hardness 5+; has done 'sow field' 50 times | stone; wood | better sow field |
| Stone axe | Sharp stone, Knots | handled material with hardness 7+; has done 'cut' 100 times | sharp stone; wood | chop |
| Woodworking | Stone axe | has done 'chop' 50 times | wood | carve |
| Timber house | Woodworking, Shelter building | has done 'build hut' 5 times | wood | build house |
| Mud brick | Shelter building | sees clay hardened; has done 'build hut' 5 times | clay | make brick |
| Weaving | Basketry, Cordage | has done 'carry' 100 times | fibre | weave |
| Woven cloth | Weaving, Needle sewing | has done 'weave' 50 times; has done 'sew' 20 times | fibre | better wear hides |
| Tanning | Hide scraping | sees tanned hide; has done 'scrape' 50 times | animal; water | tan |
| Fermentation | Water carrying | sees fermented food | edible | ferment |
| Salting | Food drying | sees salt crust | salt water; animal or edible | salt |
| Milking | Herding | sees young animal; has done 'herd' 50 times | tame animal | milk |
| Animal traction | Herding, Knots | has done 'herd' 200 times | tame animal; big animal | yoke |
| Plough | Hoe, Animal traction, Woodworking | has done 'yoke' 30 times; has done 'sow field' 200 times | wood; tame animal; big animal; soil | plough |
| Sledge | Woodworking, Knots | sees heavy load | wood | drag |
| Dugout canoe | Rafting, Stone axe, Make fire | has done 'raft' 20 times | wood; water; fire | paddle |
| Village planning | Shelter building, Counting | group years 20+ | nothing | plan village |
| Barter | Counting | strangers met 5+ | nothing | trade |
| Calendar | Counting, Storytelling | sees night sky; group years 10+ | nothing | keep seasons |
| Riding | Herding, Knots | sees young animal; has done 'herd' 200 times | tame animal; big animal | ride |

## Early metal

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Ore finding | Pounding | seen copper or tin or lead or precious metal or iron 3+ | copper or tin or lead or precious metal or iron | prospect |
| Smelting | Pottery, Make fire | sees ore changed | copper or tin or lead; hot fire | smelt |
| Metal casting | Smelting | has done 'smelt' 20 times; has done 'fire clay' 20 times | copper or tin or lead or precious metal; hot fire; sand or clay | cast |
| Alloying | Smelting | has done 'smelt' 60 times | copper; tin; hot fire | better smelt |
| Metal tools | Metal casting | has done 'cast' 20 times | copper; hot fire | better cut, better chop |
| Metal weapons | Metal casting, Spear | has done 'cast' 30 times; sees violence seen | copper; hot fire | better hunt |
| Mining | Ore finding, Digging stick | has done 'prospect' 10 times; has done 'dig' 200 times | copper or tin or lead or precious metal or iron or bauxite or uranium or coal or sulfur or saltpetre; wood | mine |
| Charcoal | Make fire, Woodworking | sees charred wood | wood; fire | burn charcoal |
| Bellows | Make fire, Hide scraping | sees wind fire; has done 'tend fire' 200 times | animal or wood; hot fire | better smelt, better burn charcoal, better fire clay |
| Kiln | Pottery, Mud brick | has done 'fire clay' 100 times | clay; hot fire | better fire clay, better make brick |
| Wheel | Woodworking, Sledge | sees rolling log; has done 'drag' 30 times | wood | roll |
| Cart | Wheel, Animal traction | has done 'roll' 20 times | wood; tame animal; big animal | drive cart |
| Potters wheel | Wheel, Pottery | has done 'fire clay' 50 times | clay; wood | better fire clay |
| Road building | Village planning, Digging stick | sees heavy load; has done 'dig' 200 times | stone | build road |
| Sail | Weaving, Dugout canoe | sees wind push | water; fibre | sail |
| Boat building | Woodworking, Dugout canoe | has done 'paddle' 50 times | wood; water | build boat |
| Writing | Speech, Counting | stores kept 50+ | clay or fibre or stone | write |
| Tally tokens | Counting | debts held 5+ | clay | better count |
| Arithmetic | Counting, Writing | has done 'count' 200 times | nothing | calculate |
| Measurement | Arithmetic, Woodworking | has done 'carve' 100 times | wood or stone | measure |
| Geometry | Measurement | land disputes 3+ | nothing | survey |
| Law code | Writing | disputes seen 10+ | nothing | keep law |
| Scribal school | Writing | has done 'write' 200 times; pupils taught 3+ | nothing | school |
| Dyeing | Woven cloth | sees colored earth; has done 'weave' 100 times | edible or fibre | dye |
| Stone masonry | Stone axe, Village planning | has done 'chop' 100 times; handled material with hardness 5+ | stone | build stone |
| Arch | Stone masonry | has done 'build stone' 10 times | stone | better build stone |
| Fortification | Stone masonry | sees violence seen; has done 'build stone' 5 times | stone | fortify |
| Canal | Irrigation, Geometry | has done 'channel water' 200 times | water | better channel water, better raft |
| Glassmaking | Kiln | sees melted sand | sand; hot fire | make glass |
| Scales | Measurement, Barter | has done 'trade' 50 times | wood or copper; stone or copper or lead | weigh |
| Coinage | Scales, Metal casting, Law code, Barter | has done 'trade' 200 times | precious metal or copper; hot fire | mint |
| Astronomy | Calendar, Writing, Arithmetic | sees night sky; has done 'keep seasons' 100 times | nothing | watch sky |
| Surgery | Wound care, Sharp stone | sees wound seen; has done 'bind' 40 times | sharp stone or copper or iron | operate |

## Iron and classical

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Iron smelting | Bellows, Charcoal, Pottery | seen iron 3+; sees hot furnace; has done 'burn charcoal' 30 times | iron; hot fire; clay or stone | smelt iron |
| Iron tools | Iron smelting | has done 'smelt iron' 10 times | iron; hot fire | better cut, better chop, better dig |
| Iron plough | Iron tools, Plough | has done 'plough' 100 times | iron; hot fire; soil; big animal | better plough |
| Steel making | Iron smelting | has done 'smelt iron' 60 times; sees charred wood | iron; hot fire | forge steel |
| Saw | Woodworking, Metal tools or Iron tools | has done 'chop' 100 times | copper or iron; wood | saw |
| Pulley | Wheel, Cordage, Woodworking | sees heavy load | wood; fibre or animal | hoist |
| Lever mechanics | Geometry, Woodworking | sees heavy load; has done 'survey' 20 times | wood | better hoist |
| Gears | Wheel, Geometry, Woodworking | has done 'roll' 100 times; has done 'survey' 30 times | wood or copper or iron | cut gear |
| Water wheel | Wheel, Canal, Woodworking | sees flowing water | river; wood | turn mill |
| Water mill | Water wheel, Grinding | has done 'turn mill' 20 times | river; wood; stone | better grind |
| Concrete | Kiln, Stone masonry | sees hardened powder | stone; sand; fire | pour concrete |
| Aqueduct | Arch, Canal | has done 'channel water' 400 times; has done 'build stone' 30 times | fresh water; stone | better channel water |
| Sewers | Mud brick, Village planning | sees illness seen; crowded living 5+ | water; stone or clay | drain |
| Public baths | Sewers, Make fire | sees illness seen; crowded living 5+ | fresh water; fire | bathe |
| Paved roads | Road building, Stone masonry | has done 'build road' 30 times | stone | better build road, better drive cart |
| Bridge | Road building, Woodworking | sees flood; has done 'build road' 20 times | water; stone or wood | build bridge |
| Keel ship | Boat building, Sail, Metal tools or Iron tools | has done 'build boat' 20 times; has done 'sail' 100 times | wood; water; copper or iron | build ship |
| Harbour | Keel ship, Stone masonry | has done 'build ship' 5 times | water; stone | better sail |
| Map making | Geometry, Writing | strangers met 20+; has done 'move' 5000 times | nothing | map |
| Philosophy | Scribal school | pupils taught 10+; deaths seen 10+ | nothing | debate |
| Logic | Philosophy | has done 'debate' 100 times | nothing | reason |
| Natural history | Philosophy, Seed gathering | has done 'debate' 50 times; has done 'gather seed' 200 times | edible or animal | classify |
| Anatomy | Surgery, Natural history | has done 'operate' 20 times | animal | dissect |
| Medicine | Anatomy, Herb lore, Writing | has done 'treat herbs' 100 times; has done 'dissect' 10 times | edible | diagnose |
| Quarantine | Medicine, Law code | sees epidemic | nothing | isolate |
| Paper | Writing, Weaving | sees pulp dried | fibre or wood; fresh water | make paper |
| Library | Scribal school | has done 'write' 500 times | nothing | archive |
| Accounting | Arithmetic, Tally tokens | has done 'calculate' 100 times; debts held 10+ | nothing | audit |
| Crop science | Natural history, Crop rotation | sees soil tired; has done 'sow field' 800 times | soil; edible | better sow field, better fertilise |
| Crossbow | Bow, Metal tools or Iron tools | sees violence seen; has done 'shoot' 100 times | wood; copper or iron | shoot bolt |
| Lead pipes | Metal casting, Aqueduct | has done 'cast' 60 times | lead; hot fire | better drain |
| Siege engines | Lever mechanics, Fortification, Pulley | sees violence seen; has done 'hoist' 20 times | wood; fibre or animal | batter |
| Hydrostatics | Logic, Measurement | sees floating log; has done 'measure' 100 times | water | better build ship |

## Medieval

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Horse collar | Animal traction, Tanning | has done 'yoke' 200 times | tame animal; big animal | better yoke, better plough |
| Horseshoe | Iron tools, Herding | has done 'smelt iron' 30 times; has done 'herd' 100 times | iron; tame animal; big animal | shoe |
| Stirrup | Riding, Tanning, Metal casting or Iron tools | has done 'ride' 50 times | copper or iron; tame animal; big animal | better ride |
| Windmill | Gears, Sail, Grinding | sees wind push; has done 'grind' 100 times | wood | turn windmill |
| Crank | Gears | has done 'cut gear' 20 times | wood or iron or copper | crank drive |
| Spinning wheel | Wheel, Cordage, Woodworking | has done 'twist' 500 times | wood; fibre | spin |
| Loom | Weaving, Woodworking | has done 'weave' 400 times | wood; fibre | better weave |
| Blast furnace | Iron smelting | has done 'smelt iron' 200 times | iron; hot fire; stone or clay | better smelt iron |
| Wheelbarrow | Wheel, Woodworking | sees heavy load | wood | better carry |
| Chimney | Stone masonry, Make fire | sees smoke illness | stone or clay; fire | better tend fire |
| Heavy glass | Glassmaking | has done 'make glass' 60 times | sand; hot fire | better make glass |
| Lenses | Heavy glass, Geometry | sees light bent | sand; hot fire | grind lens |
| Spectacles | Lenses | has done 'grind lens' 10 times | sand; wood or animal or copper or iron | better write |
| Soap | Cooking, Pottery | sees ash and fat; sees illness seen | fire; water; animal or edible | wash soap |
| Distillation | Pottery, Fermentation | sees steam | clay or copper; fire; water | distil |
| Alum and acids | Distillation | has done 'distil' 50 times; seen sulfur or saltpetre or copper or iron 3+ | sulfur or saltpetre or copper or iron; fire | make acid |
| Compass | Map making, Cordage | sees lodestone pull | lodestone; fibre or animal | navigate |
| Rudder | Keel ship | has done 'build ship' 10 times | wood; water | better build ship, better sail |
| Lateen sail | Sail, Boat building | sees wind push; has done 'sail' 500 times | water; fibre | better sail |
| Mechanical clock | Gears, Astronomy | has done 'cut gear' 100 times; has done 'watch sky' 100 times | iron or copper | keep time |
| Algebra | Arithmetic, Logic | has done 'calculate' 500 times | nothing | solve |
| Positional numbers | Arithmetic | has done 'calculate' 300 times; has done 'count' 500 times | nothing | better calculate |
| University | Library, Philosophy | has done 'archive' 100 times; pupils taught 30+ | nothing | lecture |
| Hospital | Medicine, Village planning | has done 'diagnose' 100 times; crowded living 10+ | nothing | ward |
| Block printing | Paper, Woodworking | has done 'carve' 200 times; has done 'write' 200 times | wood | stamp |
| Guild apprenticeship | Law code, Barter | pupils taught 10+ | nothing | apprentice |
| Banking | Accounting, Law code | has done 'audit' 100 times; debts held 20+ | nothing | lend |
| Three field system | Crop rotation, Plough | has done 'plough' 300 times | soil | better plough |
| Gunpowder | Charcoal, Grinding | sees flash burn | saltpetre; sulfur; wood | make powder |
| Cannon | Gunpowder, Metal casting or Blast furnace | has done 'make powder' 20 times; sees violence seen | copper or iron; hot fire; saltpetre; sulfur | fire cannon |
| Perspective drawing | Geometry, Paper, Cave art | has done 'draw' 200 times | nothing | better draw, better map |
| Cathedral engineering | Arch, Pulley, Geometry | has done 'build stone' 100 times; has done 'hoist' 50 times | stone | better build stone, better hoist |

## Early modern

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Movable type | Block printing, Metal casting or Pottery | has done 'stamp' 100 times | lead or tin or copper or clay; fire | typeset |
| Printing press | Movable type, Lever mechanics | has done 'typeset' 30 times | lead or tin or copper or clay; wood | print |
| Public schooling | Printing press, University | has done 'print' 200 times; pupils taught 100+ | nothing | better school, better lecture |
| Scientific method | Logic, University, Measurement | has done 'debate' 500 times; has done 'measure' 200 times | nothing | experiment |
| Telescope | Lenses | has done 'grind lens' 50 times; sees night sky | sand; wood or copper | better watch sky |
| Microscope | Lenses | has done 'grind lens' 50 times; sees illness seen | sand; wood or copper | observe small |
| Planetary motion | Algebra, Astronomy, Geometry | has done 'watch sky' 500 times; has done 'solve' 100 times | nothing | better watch sky, better navigate |
| Calculus | Algebra, Planetary motion | has done 'solve' 500 times | nothing | better solve |
| Mechanics laws | Calculus, Scientific method | has done 'experiment' 100 times; sees heavy load | nothing | better hoist, better cut gear |
| Chemistry | Alum and acids, Scientific method | has done 'experiment' 100 times; has done 'make acid' 30 times | sand; fire; copper or tin or lead or iron or sulfur or saltpetre | analyse |
| Gas laws | Scientific method, Heavy glass | sees steam; has done 'experiment' 50 times | sand | better analyse, better run steam |
| Thermometer | Heavy glass, Scientific method | has done 'experiment' 50 times; sees cold night | sand; hot fire | measure heat |
| Barometer | Heavy glass, Scientific method | sees drought; sees flood | sand | forecast |
| Circulation of blood | Anatomy, Scientific method, Medicine | has done 'dissect' 50 times; has done 'experiment' 30 times | nothing | better diagnose, better operate |
| Cell theory | Microscope, Natural history | has done 'observe small' 100 times | sand | better classify |
| Ocean navigation | Calendar, Sail, Boat building | sees night sky; has done 'sail' 500 times | salt water; wood | cross ocean |
| Hull framing | Rudder, Saw | has done 'build ship' 30 times | wood; water; iron or copper | better build ship |
| Musket | Cannon, Iron tools | has done 'fire cannon' 20 times | iron; hot fire; saltpetre; sulfur | fire musket |
| Seed drill | Iron tools, Gears, Crop science | has done 'sow field' 1000 times | iron; soil | drill seed |
| Enclosed breeding | Selective breeding, Accounting | has done 'herd' 1000 times; has done 'audit' 50 times | tame animal | better herd, better milk |
| Coke | Charcoal, Blast furnace | handled coal 3+; has done 'smelt iron' 200 times | coal; hot fire | bake coke |
| Deep mining | Mining, Pulley | has done 'mine' 300 times; sees flooded shaft | copper or tin or lead or precious metal or iron or bauxite or uranium or coal or sulfur or saltpetre; wood | better mine |
| Mine pump | Deep mining, Crank | sees flooded shaft; has done 'crank drive' 30 times | wood or iron or copper; water | pump |
| Precision lathe | Gears, Crank, Steel making | has done 'cut gear' 200 times; has done 'forge steel' 20 times | iron | turn lathe, better run steam |
| Vaccination | Medicine | sees epidemic; sees milker immunity | tame animal | vaccinate |
| Sanitation science | Sewers, Medicine, Statistics | sees epidemic; has done 'tabulate' 50 times | water | better drain, better wash soap |
| Statistics | Arithmetic, Accounting | deaths seen 50+; has done 'audit' 200 times | nothing | tabulate |
| Encyclopedia | Library, Natural history | has done 'archive' 200 times; has done 'write' 1000 times | nothing | compile |
| Joint stock | Banking, Law code | has done 'lend' 100 times | nothing | invest |
| Newspaper | Printing press | has done 'print' 200 times; strangers met 100+ | nothing | publish |
| Canal locks | Canal, Woodworking | has done 'channel water' 800 times | water; wood | better channel water, better sail |
| Telegraph semaphore | Telescope, Writing | strangers met 50+ | wood; sand | flash |

## Industrial

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Steam engine | Mine pump, Metal casting or Blast furnace | sees steam; has done 'pump' 50 times | iron; water; hot fire | run steam |
| Coal mining | Mining | handled coal 3+; has done 'mine' 100 times | coal; wood | mine coal |
| Puddled iron | Coke | has done 'bake coke' 50 times | iron; coal; hot fire | better smelt iron, better forge steel |
| Bulk steel | Coke, Steam engine, Steel making | has done 'forge steel' 300 times | iron; coal; hot fire | pour steel, better drive train |
| Machine tools | Precision lathe, Steam engine | has done 'turn lathe' 200 times | iron | mill metal |
| Interchangeable parts | Machine tools, Measurement | has done 'mill metal' 100 times | iron | standardise, better run factory |
| Factory system | Spinning wheel, Water wheel, Banking | has done 'turn mill' 200 times; crowded living 20+ | river or coal; wood or iron; fibre or animal | run factory |
| Power loom | Loom, Water wheel, Crank | has done 'weave' 1000 times; has done 'turn mill' 30 times | fibre or animal; iron; river or coal | better weave, better spin |
| Steamboat | Steam engine, Hull framing | has done 'run steam' 50 times; has done 'sail' 200 times | water; iron; hot fire | steam ship |
| Railway | Steam engine, Road building, Iron tools | has done 'run steam' 100 times | iron; hot fire | drive train |
| Tunnelling | Deep mining, Gunpowder, Iron tools | has done 'mine' 300 times; handled material with hardness 8+ | stone; iron; saltpetre; sulfur | bore tunnel |
| Suspension bridge | Iron tools, Mechanics laws, Bridge | has done 'build bridge' 20 times; has done 'solve' 100 times | water; iron | better build bridge |
| Reaper | Iron tools, Gears, Plough | has done 'sow field' 1000 times | iron; soil; big animal | reap |
| Canning | Glassmaking, Fermentation | sees spoiled food; has done 'ferment' 100 times | sand or tin; fire; edible or animal | can |
| Synthetic fertiliser | Chemistry, Gas laws, Bulk steel | sees soil tired; has done 'analyse' 300 times | coal or oil; iron | better fertilise |
| Germ theory | Cell theory, Sanitation science, Medicine | sees epidemic; has done 'observe small' 300 times | sand | better diagnose, better isolate |
| Antiseptics | Germ theory, Distillation, Surgery | has done 'operate' 100 times; sees wound seen | fire | sterilise |
| Anaesthesia | Chemistry, Surgery | has done 'operate' 100 times; has done 'distil' 100 times | fire | sedate |
| Water treatment | Sanitation science | sees epidemic; has done 'drain' 50 times | water; sand | purify |
| Evolution theory | Natural history, Selective breeding | has done 'classify' 500 times; strangers met 200+ | edible or animal | better classify, better herd |
| Genetics basics | Natural history, Statistics, Selective planting | has done 'tabulate' 100 times; has done 'gather seed' 2000 times | edible | cross breed |
| Electrostatics | Scientific method | sees static spark | nothing | better experiment |
| Battery | Electrostatics, Chemistry | has done 'analyse' 100 times; handled copper or precious metal 3+ | copper or precious metal; iron or tin or lead | store charge |
| Electromagnetism | Battery, Compass | sees lodestone pull; has done 'store charge' 50 times | iron; copper | better experiment, better solve |
| Telegraph | Electromagnetism, Telegraph semaphore | has done 'flash' 50 times; has done 'store charge' 30 times | copper | send wire |
| Thermodynamics | Mechanics laws, Steam engine, Thermometer | has done 'run steam' 500 times; has done 'measure heat' 100 times | nothing | better run steam |
| Petroleum refining | Distillation | handled oil 3+; sees oil seep | oil; hot fire | refine |
| Rubber | Chemistry | sees elastic sap; has done 'analyse' 50 times | sap; fire; sulfur | cure rubber |
| Photography | Lenses, Chemistry | sees light darkens | sand; precious metal | photograph |
| Periodic table | Chemistry | has done 'analyse' 500 times | copper or tin or lead or iron or sulfur or saltpetre | better analyse, better prospect |
| Trade unions | Factory system, Newspaper | has done 'run factory' 500 times; sees wound seen | nothing | organise |
| Universal education | Public schooling, Law code | has done 'school' 500 times | nothing | better school, better apprentice |

## Electric

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Generator | Electromagnetism, Machine tools | has done 'store charge' 30 times; sees flowing water | iron; copper; coal or oil or river | generate |
| Power grid | Generator, Joint stock | has done 'generate' 200 times | copper; power | wire town |
| Electric light | Power grid, Heavy glass | sees night sky; has done 'wire town' 20 times | sand; copper; power | light |
| Electric motor | Generator | has done 'generate' 100 times | iron; copper | run motor |
| Hydroelectric | Generator, Concrete | sees flowing water; has done 'generate' 100 times | river; stone; iron; copper | better generate |
| Telephone | Telegraph | has done 'send wire' 300 times | copper | phone |
| Radio | Telegraph, Electromagnetism, Calculus | sees static spark; has done 'solve' 300 times | copper; power | broadcast |
| Vacuum tube | Electric light, Radio | has done 'broadcast' 30 times | sand; copper; power | amplify |
| Combustion engine | Petroleum refining, Machine tools | has done 'refine' 100 times; has done 'run steam' 100 times | oil; iron; hot fire | run engine |
| Automobile | Combustion engine, Rubber | has done 'run engine' 100 times | oil; iron; hot fire | drive car |
| Tractor | Combustion engine, Reaper | has done 'run engine' 100 times; has done 'reap' 100 times | oil; iron; hot fire; soil | drive tractor |
| Airflow theory | Mechanics laws | sees wind push; sees bird flight | nothing | better experiment |
| Airplane | Combustion engine, Airflow theory | has done 'run engine' 200 times; sees bird flight | oil; hot fire; wood or bauxite | fly |
| Refrigeration | Gas laws, Steam engine | has done 'run steam' 100 times; sees ice formed | copper or iron; hot fire or power | chill |
| Assembly line | Factory system, Interchangeable parts, Electric motor | has done 'run factory' 200 times | iron; power | better run factory |
| Reinforced concrete | Concrete, Bulk steel | has done 'pour concrete' 100 times; has done 'pour steel' 50 times | stone; sand; iron | build tower |
| Aluminium | Power grid, Chemistry | seen bauxite 3+; has done 'wire town' 50 times | bauxite; power | make aluminium |
| Plastics | Petroleum refining, Chemistry | has done 'refine' 200 times; has done 'analyse' 200 times | oil | mould plastic |
| X-rays | Electromagnetism, Heavy glass, Photography | sees static spark; has done 'photograph' 20 times | sand; copper; precious metal | scan xray |
| Antibiotics | Germ theory, Chemistry | sees mould kills; has done 'observe small' 500 times | edible | give antibiotic |
| Blood transfusion | Circulation of blood, Antiseptics | has done 'operate' 200 times; sees wound seen | sand | transfuse |
| Atomic theory | Periodic table, Electromagnetism | has done 'analyse' 1000 times; has done 'experiment' 500 times | nothing | better analyse |
| Relativity | Calculus, Electromagnetism, Planetary motion | has done 'solve' 2000 times; sees night sky | nothing | better watch sky |
| Quantum theory | Atomic theory, Thermodynamics | has done 'experiment' 1000 times; sees light bent | nothing | better experiment, better solve |
| Radioactivity | Chemistry, Photography | seen uranium 1+; has done 'photograph' 30 times | uranium | measure rays |
| Weather science | Barometer, Telegraph, Statistics | has done 'forecast' 200 times; has done 'send wire' 100 times | nothing | better forecast |
| Cinema | Photography, Crank | has done 'photograph' 200 times | sand; precious metal | film |
| Pasteurisation | Germ theory, Thermometer, Fermentation | has done 'measure heat' 100 times; has done 'ferment' 100 times | fire | pasteurise |
| Welding | Power grid, Bulk steel | has done 'wire town' 30 times; has done 'pour steel' 30 times | iron; power | weld |
| Sonar | Telephone, Hydrostatics | has done 'phone' 100 times | water; copper; power | sound |
| Chemical pesticides | Chemistry, Crop science | sees pest swarm; has done 'analyse' 100 times | oil or coal or copper | spray |
| Public health | Water treatment, Statistics | has done 'purify' 100 times; has done 'tabulate' 200 times | water | campaign |

## Modern

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Rocketry | Chemistry, Mechanics laws, Machine tools, Petroleum refining, Refrigeration | sees flash burn; has done 'experiment' 500 times | oil; iron or bauxite; hot fire | launch rocket |
| Jet engine | Airplane, Thermodynamics | has done 'fly' 500 times | oil; iron; bauxite; hot fire | fly jet |
| Radar | Radio, Vacuum tube | has done 'broadcast' 200 times | copper; power | scan sky |
| Nuclear fission | Radioactivity, Quantum theory | handled uranium 3+; has done 'measure rays' 100 times | uranium | split atom |
| Nuclear power | Nuclear fission, Power grid | has done 'split atom' 50 times; has done 'wire town' 100 times | uranium; water; iron | run reactor |
| Semiconductors | Quantum theory, Vacuum tube | has done 'amplify' 200 times | sand; copper; power | make chip |
| Transistor | Semiconductors | has done 'make chip' 30 times | sand; copper; power | better amplify |
| Integrated circuit | Transistor, Photography | has done 'make chip' 200 times | sand; copper; power | better make chip, better compute |
| Computer | Vacuum tube, Algebra, Logic | has done 'solve' 1000 times; has done 'amplify' 200 times | sand; copper; power | compute |
| Programming | Computer, Logic | has done 'compute' 100 times | sand; copper; power | program |
| Operating systems | Programming | has done 'program' 300 times | sand; copper; power | better compute |
| DNA structure | Genetics basics, X-rays | has done 'cross breed' 100 times; has done 'scan xray' 100 times | sand | read genes |
| Genetic engineering | DNA structure, Chemistry | has done 'read genes' 200 times | edible | edit genes |
| Green revolution | Genetics basics, Synthetic fertiliser, Chemical pesticides | has done 'cross breed' 200 times; has done 'spray' 50 times | soil; edible | plant hybrid |
| Organ transplant | Blood transfusion, Anaesthesia, Antibiotics | has done 'transfuse' 100 times; has done 'sedate' 100 times | nothing | transplant |
| Medical imaging | X-rays, Computer, Medicine | has done 'scan xray' 300 times; has done 'compute' 100 times | sand; copper; power | better scan xray, better diagnose |
| Gene therapy | Genetic engineering, Medicine | has done 'edit genes' 200 times | nothing | treat genes |
| Satellites | Rocketry, Radio | has done 'launch rocket' 30 times | bauxite; oil | orbit |
| Space flight | Rocketry, Computer | has done 'launch rocket' 100 times; has done 'compute' 200 times | bauxite; oil | crew orbit |
| Global positioning | Satellites, Relativity, Computer | has done 'orbit' 30 times | sand; copper; power | better navigate, better drive car |
| Fibre optics | Heavy glass, Semiconductors | sees light bent; has done 'make chip' 100 times | sand; copper; power | send light, better share online |
| Computer networks | Operating systems, Telephone | has done 'program' 500 times; has done 'phone' 200 times | sand; copper; power | network |
| Internet | Computer networks | has done 'network' 200 times | sand; copper; power | share online |
| Mobile phone | Radio, Telephone, Integrated circuit | has done 'phone' 500 times; has done 'make chip' 100 times | sand; copper; power | call mobile |
| Containers shipping | Ship engineering, Automobile, Welding | has done 'steam ship' 500 times; has done 'drive car' 200 times | water; oil; iron | ship containers |
| Ship engineering | Steamboat, Welding, Hydrostatics | has done 'steam ship' 300 times | water; iron | better steam ship |
| Solar panels | Semiconductors, Power grid | has done 'make chip' 200 times; sees light bent | sand; copper | catch sun |
| Wind turbine | Windmill, Generator | sees wind push; has done 'generate' 300 times | iron; copper | turn turbine |
| Industrial robots | Computer, Electric motor, Machine tools, Programming | has done 'program' 200 times; has done 'mill metal' 200 times | iron; sand; copper; power | run robot |
| Composite materials | Plastics, Glassmaking | has done 'mould plastic' 200 times | oil | lay composite |
| Climate science | Weather science, Computer, Thermodynamics | has done 'compute' 200 times; sees drought | power | model climate |
| Recycling | Plastics, Public health | sees pollution; has done 'mould plastic' 100 times | power | recycle |

## Frontier

| Node | Earlier nodes | Experiences | Within reach | Gives |
|---|---|---|---|---|
| Machine learning | Programming, Statistics, Calculus | has done 'compute' 1000 times; has done 'tabulate' 500 times | sand; copper; power | train model |
| Artificial intelligence | Machine learning, Internet | has done 'train model' 300 times | sand; copper; power | ask machine |
| Autonomous vehicles | Artificial intelligence, Automobile | has done 'train model' 100 times; has done 'drive car' 500 times | sand; copper; power | better drive car |
| Robotic farming | Artificial intelligence, Industrial robots, Green revolution | has done 'run robot' 100 times; has done 'plant hybrid' 200 times | sand; copper; power; soil | auto farm |
| Vertical farming | Electric light, Reinforced concrete, Synthetic fertiliser | crowded living 50+; has done 'light' 100 times | water; edible; power | grow indoors |
| Cultured meat | Cell theory, Genetic engineering, Refrigeration | has done 'edit genes' 50 times | animal; power | grow meat |
| Desalination | Water treatment, Distillation | sees drought; sees salt crust; has done 'purify' 50 times | salt water; power or hot fire | desalt |
| Atmosphere processing | Climate science, Chemistry, Industrial robots | sees pollution; has done 'model climate' 100 times | sand; copper; power | clean air |
| Water reclamation | Desalination, Public health | sees pollution; has done 'desalt' 50 times | water; power | reclaim |
| Personalised medicine | Gene therapy, Artificial intelligence | has done 'treat genes' 100 times; has done 'ask machine' 100 times | sand; copper; power | tailor cure |
| Bionic prosthetics | Medical imaging, Composite materials, Integrated circuit | sees wound seen | sand; copper; power; bauxite or oil | fit limb |
| Neural interface | Bionic prosthetics, Artificial intelligence | has done 'fit limb' 100 times; has done 'ask machine' 300 times | sand; copper; power | link mind |
| Life extension | Personalised medicine, Cell theory | deaths seen 200+; has done 'tailor cure' 200 times | nothing | slow ageing |
| Fusion power | Nuclear power, Quantum theory, Superconductors | has done 'run reactor' 200 times; has done 'experiment' 2000 times | water; sand; copper; power | run fusion |
| Superconductors | Quantum theory, Refrigeration | has done 'experiment' 2000 times; sees ice formed | lead or tin; power | better wire town |
| Maglev | Superconductors, Railway | has done 'drive train' 500 times | iron; copper; power | float train |
| Reusable rockets | Space flight, Programming | has done 'crew orbit' 50 times; has done 'launch rocket' 500 times | bauxite; oil; hot fire | better launch rocket |
| Space station | Space flight | has done 'crew orbit' 100 times | bauxite; oil | live in orbit |
| Closed habitat | Space station, Vertical farming, Water reclamation | has done 'live in orbit' 50 times; has done 'grow indoors' 100 times | bauxite; water; edible | seal habitat |
| Moon base | Reusable rockets, Closed habitat | sees night sky; has done 'seal habitat' 30 times | bauxite; oil | live on moon |
| Planetary travel | Moon base, Fusion power | has done 'live on moon' 100 times; has done 'run fusion' 50 times | bauxite; sand; copper; power | voyage |
| Asteroid mining | Planetary travel, Industrial robots | has done 'voyage' 20 times; has done 'run robot' 500 times | bauxite; sand; copper; power | mine space |
| Nanotechnology | Integrated circuit, Quantum theory, Chemistry | has done 'make chip' 1000 times | sand; copper; power | build atoms |
| Quantum computing | Superconductors, Programming | has done 'compute' 3000 times; has done 'experiment' 3000 times | sand; copper; power | better compute, better train model |
| 3D printing | Computer, Plastics, Programming | has done 'program' 100 times; has done 'mould plastic' 100 times | oil; sand; copper; power | print object |
| Self repairing materials | Nanotechnology, Composite materials | has done 'build atoms' 50 times | oil; power | better build tower |
| Weather control | Climate science, Fusion power | has done 'model climate' 500 times; has done 'run fusion' 100 times | sand; copper; power | steer weather |
| Terraforming | Atmosphere processing, Planetary travel, Genetic engineering | has done 'clean air' 200 times; has done 'voyage' 50 times | sand; copper; power | reshape world |
| Swarm robotics | Industrial robots, Machine learning | has done 'run robot' 300 times | sand; copper; power | command swarm |
| Brain emulation | Neural interface, Quantum computing | has done 'link mind' 200 times; has done 'compute' 5000 times | sand; copper; power | emulate mind |
| Interstellar probe | Planetary travel, Quantum computing | sees night sky; has done 'voyage' 100 times | sand; copper; power | send probe |
| Global digital library | Internet, Encyclopedia | has done 'share online' 500 times; has done 'compile' 200 times | sand; copper; power | better archive, better share online |
