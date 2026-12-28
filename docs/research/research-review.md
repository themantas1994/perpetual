# Review of the research report

Reviewed 2026-12-28. **Verdict: accepted with corrections.** Where this file and `research.md` disagree, this file wins.

## 1. The repository list was wrong

GitHub search matches names and descriptions, so games that never say "android" there were missed, including the most popular one. Corrected list, checked by cloning each (read only, nothing built or run). Criteria: has an Android app; Java, Kotlin, C or C++; last commit before 2020; not an engine, tool, tutorial or SDK sample. Ranked by stars.

| # | Repository | Stars | Last commit | Licence | Note |
|---|---|---|---|---|---|
| 1 | watabou/pixel-dungeon | 4018 | 2015-10-01 | GPL-3.0 | Tile-based roguelike, Java. Closest to our game |
| 2 | ShortTailLab/ph-open | 514 | 2015-04-19 | CC BY-NC 4.0 and MIT | Cocos2d-x puzzle game |
| 3 | google/pienoon | 441 | 2015-12-09 | Apache-2.0 | Native C++ party game |
| 4 | chiuki/friendspell | 410 | 2017-11-23 | Apache-2.0 | Party game, modern Gradle layout |
| 5 | deano2390/OpenFlappyBird | 305 | 2014-08-28 | WTFPL | |
| 6 | dalerank/caesaria-game | 300 | 2016-06-14 | GPL-3.0 | City-building **simulation**; desktop first, has an Android build |
| 7 | google/zooshi | 291 | 2017-04-03 | Apache-2.0 | Native C++ game |
| 8 | spiffcode/hostile-takeover | 216 | 2016-09-01 | see LICENSE.txt | Real-time strategy |
| 9 | fadden/android-breakout | 190 | 2015-08-26 | Apache-2.0 | |
| 10 | mediamonks/tilt-game-android | 187 | 2017-01-24 | MIT | |

This is still a search result, not proof that no other repository belongs here.

## 2. Structure patterns (replaces research.md section 2.2 counts)

| Pattern | Count | Copy? |
|---|---|---|
| README at root | 10/10 | Yes |
| Licence file at root | 10/10 | Yes |
| `.gitignore` | 9/10 | Yes |
| Game art and data in an `assets/` folder at the root | 4/10 | Yes, for game data |
| Gradle wrapper | 4/10 | Yes (the current standard) |
| Test folders | 4/10 | Yes |
| CONTRIBUTING and a `docs/` folder | 2/10 (pienoon, zooshi) | Yes |
| Old Ant, Eclipse or Android.mk builds | several | No |
| Vendored dependencies | several | No |

Organisation worth copying:
- **pixel-dungeon:** one package per game concept (`actors`, `items`, `levels`, `plants`, `mechanics`, `scenes`, `sprites`, `ui`, `windows`, `utils`).
- **friendspell:** `app/src/{main,test,androidTest}`.
- **pienoon, zooshi:** `docs/` with a programmer's guide, `CONTRIBUTING`, `assets/`.
- **caesaria:** game logic portable and separate from the platform shell.

None of the ten has `.github/` issue labels or templates. Our labelling is our own design.

Only structure is copied. No code or assets, whatever the licence.

## 3. Technology

| Claim | Review |
|---|---|
| New apps must target API 36 (from 31 August 2026) | Confirmed by a separate search: https://support.google.com/googleplay/android-developer/answer/11926878 |
| 16 KB page size rule | Applies only if we ship native libraries |
| Kotlin app with a C++ simulation core | **Not justified yet.** Start with a pure Kotlin core module using flat arrays. Move to C++ only if the speed test fails |
| Vulkan with a GLES fallback | **Too much** for a 2D tile map. OpenGL ES 3.0 is enough |
| Simulation at 10 Hz | Conflicts with the design: one tick is one game day, run at 1, 7, 30 per second or maximum |
| libGDX is old | **Wrong.** libGDX was last pushed 2026-12-27 |
| Phone performance, memory limits, touch sizes | Unverified. The spec must treat them as targets to measure |

## 4. Tech tree realism

The six findings (gunpowder, steam engine, coke, railway, compass, fire) are sound in the reviewer's judgement; the report did not fetch history sources for them. Additions:

- **Fire:** friction fire needs fuel and wood, no stone. It should need fuel and enough oxygen, and either woody plants or hard stone. The `sharp stone` prerequisite should go.
- **Gunpowder** needs saltpetre and sulfur, which the world model does not have.
- **The deeper fault:** one "ore grade" slider means rich ore supplies every metal at once. That is not realistic. Copper, tin, iron, sulfur, saltpetre, coal, oil, bauxite, lodestone and uranium need to be separate deposits a material can contain.
