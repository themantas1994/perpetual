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
- A debug file and, in the speed build, the first speed test on the phone.
- Long runs every night (`tools` soak), which name the species that died out, and the tech tree check on every push.
- Repository documents: README, contributing guide, programmer's guide, issue and pull request templates, and the label set.

### Changed
- The chronicle keeps one flood of each river and lake a year. All of them still happen.
- Sand in a settlement's store counts as within reach, like clay.

### Fixed
- New World: nothing moves any more when the first preview appears, so a tap on Create cannot land on another button.

### Removed
- None yet.

### Balance
- None yet.
