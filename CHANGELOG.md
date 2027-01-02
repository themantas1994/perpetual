# Changelog

The layout follows [Keep a Changelog](https://keepachangelog.com/).

## Unreleased
### Added
- Specification, research, corrected tech tree and repository layout.
- Gradle project with the modules `core`, `app`, `tools` and `benchmark`, the shared types of spec 13, random numbers, test helpers
  and the checks that run on GitHub.
- Stage 1, the world: make a world from a seed or a blank one, paint land and water, change the air, the water and the materials, run
  time with weather, fire, floods and drought, look at any tile, save, export, import and continue.
- Stage 2, nature: a new world gets 13 kinds of plants and 14 kinds of animals and lives for five years before the player arrives, with a
  progress bar and a way to give up. Plants can be painted and erased, and undone like land and water. The Life tool places animals. World
  laws has the plants and animals, to edit or to make new ones. Worlds saved before have the species too, and no life until it is placed.
- Stage 3, people: a new world gets up to 60 founders after its five years. Each person has a name, looks, traits, memories and bonds of
  their own, eats, drinks, moves, falls ill, fights, loves, has children and dies, and finds out, teaches, writes down and forgets the 323
  nodes of the tech tree. Bands wander, split, settle, trade and raid.
- A tap on the map opens who or what is there, and a long press lets the camera follow a person. The inspector shows and edits people,
  animals, settlements, records, sites, water and ground, heals and ends lives and gives knowledge.
- The chronicle, the list of people with search and a star to follow them, and the tech tree with what each node asks for and who knows it.
  On a wide window the chronicle can stand beside the map.
- Stage 4, Perpetuals: two of the founders, by default, are reborn when they die, with new parents, body and name and with all their
  memories, knowledge, skills and languages. A list of them under the menu, searched by present and former names, opens any of them and
  follows the living. The player can make anyone a Perpetual or take it away, place one, and remove a waiting soul. Once nobody is left
  alive, the map says how many souls are waiting.
- The tools People and Events: place anyone, and bring a storm, drought, flood, fire, disease or calm. The news line tells what happens.
- Settings for the news line, for pausing on events, for the question before a life ends, and for editing tiles.
- The map has its own art, and the app its icon.
- Help, from the start screen and the menu, with "Export error report"; the same report is offered after a fault of the simulation.
- The first steps: six of them in a small world of their own, offered on the start screen, each of which can be skipped.
- A palette for red-green colour blindness, for the map and the preview of a new world.
- Keys: space pauses, 1 to 4 choose the speed, Ctrl+Z undoes. For screen readers the map finds the nearest person and settlement.
  A chosen chip has a tick, and the signs that point a way are turned round for right-to-left languages.
- A debug file and, in the speed build, the first speed test on the phone.
- Long runs every night (`tools` soak), which name the species that died out, count the people and tell what Perpetuals carry and how
  large the save is, and the tech tree check on every push.
- Repository documents: README, contributing guide, programmer's guide, issue and pull request templates, and the label set.

### Changed
- The chronicle keeps one flood of each river and lake a year. All of them still happen.
- Sand in a settlement's store counts as within reach, like clay.
- People do for food what brings the most of it, so learning to hunt no longer makes a band starve.
- The animal editor has no colour any more: each species has its own picture.

### Fixed
- New World: nothing moves any more when the first preview appears, so a tap on Create cannot land on another button. Giving up a world
  before the preview showed the last change draws it then.
- Forms for a building or a body of water no longer undo what changed in the world while they were open, and a rotation keeps an open form
  with what was typed.

### Removed
- None yet.

### Balance
- None yet.
