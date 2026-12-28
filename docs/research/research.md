> **Read [research-review.md](research-review.md) first.** It corrects the repository list and several recommendations here.

# Perpetual: research report (native Android)

Date of research: 2026-12-28 (UTC). Inputs: `docs/archive/game-plan.md`, `docs/archive/tech-tree-before-corrections.md`, `docs/archive/build-plan-browser.md` (skimmed).

Scope: research only. No game spec, no code. Nothing outside this file was changed. Repository contents were cloned with `git clone --depth 1` into `a temporary folder` and only read, never built or run.

Conventions: every claim carries a source URL or the command that produced it. Anything not verified is marked **UNVERIFIED**.

---

## 1. Top 10 native Android game repositories (last push before 2020-01-01)

### 1.1 Search queries run

GitHub REST API, unauthenticated, `curl` with a generic User-Agent, run 2026-12-28 about 04:05–04:20 UTC. Raw JSON is in `q1.json` … `q18.json`.

| # | Query (`q=`) | Result count reported |
|---|---|---|
| q1 | `topic:android-game pushed:<2020-01-01` | 196 |
| q2 | `android game pushed:<2020-01-01 language:Java` | 14,851 |
| q3 | `android game pushed:<2020-01-01 language:Kotlin` | 657 |
| q4 | `simulation android pushed:<2020-01-01` | 242 |
| q5 | `topic:android-game-engine pushed:<2020-01-01` | 2 |
| q6 | `sandbox android game pushed:<2020-01-01` | 11 |
| q7 | `roguelike android pushed:<2020-01-01` | 30 |
| q8 | `topic:libgdx pushed:<2020-01-01` | 559 |
| q9 | `android strategy game pushed:<2020-01-01 language:Java` | 52 |
| q10–q11 | `topic:android-game pushed:<2020-01-01` (page 1 and page 2) | 196 |
| q12 | `topic:game-android pushed:<2020-01-01` | 0 |
| q13 | `topic:android-simulation pushed:<2020-01-01` | 0 |
| q14 | `topic:simulation android-game pushed:<2020-01-01` | 2 |
| q15 | `civilization city builder android pushed:<2020-01-01` | 0 |
| q16 | `tower defense android pushed:<2020-01-01 language:Java` | 49 |
| q17 | `pixel dungeon android roguelike pushed:<2020-01-01` | 0 |
| q18 | `ndk game native c++ android pushed:<2020-01-01 stars:>50` | 0 |

Search returned 316 unique repositories. Results are sorted by stars and deduplicated by `full_name`. Only the top 50 per query were pulled.

**Limitation:** GitHub search is keyword and topic based and caps results. This list is not exhaustive. A repository that uses none of the words above, or is tagged differently, can be missed. The ranking below is the best achievable from this search, not a proof of the true top 10.

### 1.2 Selection rules applied

- Included: a playable game or a simulation, with an Android app (`AndroidManifest.xml`) and Java/Kotlin/C/C++ source.
- Excluded: engines and libraries, tutorial code, UI widgets, editors and tools, Google sample apps, non-Android projects, and repositories whose code is not in the labelled language.

### 1.3 The top 10

Stars, language, last push and license are from the GitHub API search results. License is the GitHub SPDX id, or the license file in the clone where GitHub reported none.

| Rank | Repository | Stars | Language | Last push | License | What it is |
|---|---|---|---|---|---|---|
| 1 | [deano2390/OpenFlappyBird](https://github.com/deano2390/OpenFlappyBird) | 305 | Java | 2014-08-28 | WTFPL (LICENSE file) | Flappy Bird clone built on AndEngine |
| 2 | [fadden/android-breakout](https://github.com/fadden/android-breakout) | 190 | Java | 2017-12-05 | Apache-2.0 (COPYING) | Breakout game, Eclipse/ADT project |
| 3 | [mediamonks/tilt-game-android](https://github.com/mediamonks/tilt-game-android) | 187 | Java | 2018-12-15 | MIT | Tilt-controlled game, with AndEngine, Box2D and a sensor library vendored inside the repo |
| 4 | [StringMon/homescreenarcade](https://github.com/StringMon/homescreenarcade) | 168 | Java | 2019-04-25 | GPL-3.0 | Arcade games (maze, block drop, invaders, pinball) that run on the home screen |
| 5 | [GunshipPenguin/open_flood](https://github.com/GunshipPenguin/open_flood) | 145 | Java | 2018-12-18 | MIT | Flood-fill puzzle game |
| 6 | [mikeroelens/HungerMoji](https://github.com/mikeroelens/HungerMoji) | 129 | Java | 2019-11-22 | none (no license file) | Notification-driven game |
| 7 | [owenlongbo/android2048](https://github.com/owenlongbo/android2048) | 117 | Java | 2019-07-25 | Apache-2.0 | 2048 clone, with a vendored swipe-menu library module |
| 8 | [laserwave/reversi](https://github.com/laserwave/reversi) | 108 | Java | 2016-08-22 | none (no license file) | Reversi (Othello) board game, Chinese-language README |
| 9 | [juankysoriano/MaterialLife](https://github.com/juankysoriano/MaterialLife) | 96 | Java | 2019-11-24 | GPL-2.0 | Game of Life **simulation**, Material-styled |
| 10 | [nuptboyzhb/newplanegame](https://github.com/nuptboyzhb/newplanegame) | 93 | Java | 2014-10-24 | none (no license file) | Plane shooter demo, Eclipse/ADT project |

Commands that produced the clone facts: `git clone --depth 1 https://github.com/<owner>/<repo>` for each repository, then `find`, `ls -A`, and `grep` over `AndroidManifest.xml`, `*.gradle` and `*.properties`.

### 1.4 Repositories excluded from the top 10, with reasons

| Repository | Stars | Reason |
|---|---|---|
| [Dariasteam/TowerJumper](https://github.com/Dariasteam/TowerJumper) | 142 | GitHub labels it C++, but the clone is a **Godot** project (`.gd`, `.tscn`, `export.cfg`). Not native Android code. |
| [manuelbua/uracer-kotd](https://github.com/manuelbua/uracer-kotd) | 105 | libGDX top-down racer, **desktop only**. No `AndroidManifest.xml` in the clone. |
| [dragosholban/AndroidPuzzleGame](https://github.com/dragosholban/AndroidPuzzleGame) | 115 | README says it is the source code of a published **tutorial**. |
| [Hitomis/FunGameRefresh](https://github.com/Hitomis/FunGameRefresh) | 1317 | A pull-to-refresh UI control, not a game. |
| [mbrlabs/Mundus](https://github.com/mbrlabs/Mundus) | 228 | A 3D level **editor**, not a game. |
| [nicolasgramlich/AndEngine](https://github.com/nicolasgramlich/AndEngine) | 3188 | **Engine**. Last push 2018-11-16. |
| [sriharshachilakapati/SilenceEngine](https://github.com/sriharshachilakapati/SilenceEngine), [gree/pure2d](https://github.com/gree/pure2d) | 124, 82 | **Engines**. |
| [zachkasica/Planet-Generator](https://github.com/zachkasica/Planet-Generator) | 101 | Generator tool, libGDX. |
| [adrianblancode/FastBrush](https://github.com/adrianblancode/FastBrush) | 148 | OpenGL brush-painting demo, not a game or world simulation. Noted for the touch-painting topic. |
| [plter/Android2048GameLesson](https://github.com/plter/Android2048GameLesson) | 170 | Tutorial video source. |
| [googlesamples/android-play-games-in-motion](https://github.com/googlesamples/android-play-games-in-motion) | 150 | Google sample for Play Games APIs. |
| [GoogleCloudPlatform/appengine-endpoints-tictactoe-android](https://github.com/GoogleCloudPlatform/appengine-endpoints-tictactoe-android) | 90 | Google sample client for a cloud backend. |
| [tonilopezmr/Game-of-Thrones](https://github.com/tonilopezmr/Game-of-Thrones) | 84 | Architecture sample app (MVP, Dagger, RxJava), not a game. |
| [acourreges/exp3d](https://github.com/acourreges/exp3d) | 87 | Space shooter, but license is NOASSERTION. It also ranks below the cut-off. |

### 1.5 Closest simulation written in native code (outside the top 10)

[a1studmuffin/Cataclysm-DDA-Android](https://github.com/a1studmuffin/Cataclysm-DDA-Android): 62 stars, C/C++, last push 2018-10-15. It is an unofficial Android port of the Cataclysm: Dark Days Ahead roguelike simulation. Its README says it is no longer maintained. Its content is CC BY-SA 3.0 (`LICENSE.txt`). It builds with SDL2 and NDK, with Ant files under `Android/`. It is the nearest example of a large native simulation on Android, and it is useful for structure only.

---

## 2. Structure of the 10 repositories

### 2.1 Per-repository layout

Directory trees are simplified to the top levels that matter.

**1. OpenFlappyBird** (Gradle wrapper, legacy Gradle plugin 0.12.2, `minSdk 8`, `targetSdk 17`)
```
OpenFlappyBird/
  openflappybird/            app module
    src/main/java/uk/co/deanwild/openflappybird/game/
    src/main/res/            drawable, layout, values
    src/androidTest/java/...   instrumented tests (1 file)
  andengine/                 vendored engine as git submodule path
  andenginePhysicsBox2dExtension/
  gradle/wrapper/  gradlew  settings.gradle  build.gradle
  .idea/  .classpath  .project  .settings/     IDE files committed
  LICENSE (WTFPL)  README.md  .gitignore
```

**2. android-breakout** (no Gradle; Eclipse ADT project; `targetSdk 16`)
```
android-breakout/
  src/com/faddensoft/breakout/     sources at repo root, not src/main/java
  gen/com/faddensoft/breakout/     generated R.java committed
  res/  layout/ layout-land/ values/ values-es/ drawable-*dpi/
  AndroidManifest.xml  project.properties  proguard-project.txt
  .classpath  .project             Eclipse files
  COPYING (Apache-2.0)  README.md
```

**3. tilt-game-android** (Gradle, AGP 1.3.0, `targetSdk 22/23`, NDK referenced)
```
tilt-game-android/
  app/src/main/java/com/mediamonks/googleflip/   data/, ui/, ui/animation/
  andEngine/          vendored engine source (~670 Java files)
  andEnginePhysicsBox2DExtension/  Box2D C++ under jni/
  andEngineDebugDrawExtension/
  sensorlib/src/main/java/...
  temple_core/src/main + src/androidTest
  temple_multiplayer/src/main
  gradle/  gradlew  build.gradle  settings.gradle  LICENSE (MIT)
```

**4. homescreenarcade** (Gradle wrapper, AGP 2.3.0, `targetSdk 25`)
```
homescreenarcade/
  app/src/main/java/com/homescreenarcade/
    blockdrop/ blockdrop/components/ blockdrop/pieces/
    mazeman/  invaders/  pinball/ (one package per game)
  app/src/main/res/  assets/ (ogg sounds)
  meta/            screenshots, icons, feature graphic, index.html
  .idea/           committed IDE files
  LICENSE (GPL-3.0)  README.md
```

**5. open_flood** (Gradle wrapper, AGP 3.0.0, `targetSdk 23`)
```
open_flood/
  app/src/main/java/com/gunshippenguin/openflood/
  app/src/main/res/
  app/src/androidTest/java/com/gunshippenguin/openflood/   instrumented tests (3 files)
  branding/screenshot.png
  gradle/wrapper/  gradlew  build.gradle  settings.gradle
  LICENSE (MIT)  README.md  .gitignore
```

**6. HungerMoji** (Gradle wrapper, AGP 2.0.0, `targetSdk 23`)
```
HungerMoji/
  app/src/main/java/com/mikeroelens/hungermoji/
    game/  model/  model/gamepiece/
  app/libs/wemosdk.jar       third-party SDK committed as a binary
  app/src/main/res/          drawables, font (ttf)
  gradle/wrapper/  gradlew  build.gradle  settings.gradle
  README.md  .gitignore      (no LICENSE file)
```

**7. android2048** (Gradle wrapper, AGP 3.4.2, `targetSdk 28`)
```
android2048/
  app/src/main/java/com/game/Activity/ Adapter/ Data/ Model/
  library/src/com/...        vendored swipe-menu library as an Android library module
  library/build/             committed build output (424+ intermediate files)
  .idea/  circle.yml         CI config (CircleCI)
  image/                     screenshots
  LICENSE (Apache-2.0)  README.md
```

**8. reversi** (Gradle wrapper, AGP 1.3.0, `targetSdk 23`)
```
reversi/
  app/src/main/java/cn/zhikaizhang/
    activity/  bean/  game/
  app/src/test/  app/src/androidTest/java/cn/zhikaizhang/reversi/
  app/reversi.apk           committed binary
  images/                   screenshots
  .idea/  Reversi.iml       committed IDE files
  README.md  (no LICENSE file)
```

**9. MaterialLife** (Gradle wrapper, AGP 3.5.2, `targetSdk 29`)
```
MaterialLife/
  material-life-android/
    src/main/java/com/juankysoriano/materiallife/
      activities/ editor/ imageloader/
    src/test/                 unit tests (9 files)
    build.gradle  proguard-rules.pro
  tools/                      image-resizer JS tool
  analysis-tools/             XSL files
  art/                        promo and icon art
  build.gradle  settings.gradle  gradlew
  LICENSE (GPL)  PRIVACY.md  README.md   (no .gitignore)
```

**10. newplanegame** (no Gradle; Eclipse ADT project; `targetSdk 19`)
```
newplanegame/
  src/edu/njupt/zhb/game/activity/ callback/ fragment/   sources at repo root
  res/  values/ values-v11/ values-v14/
  AndroidManifest.xml  .gitignore  README.md  (no LICENSE, no Gradle)
```

**Extra: Cataclysm-DDA-Android** (Ant + NDK; `targetSdk 12/24` in different manifests)
```
Cataclysm-DDA-Android/
  Android/                   Ant build.xml, default.properties, project.properties, jni/
    jni/SDL2, SDL2_image, SDL2_mixer, SDL2_ttf, lua   vendored native libraries
  src/  (~390 C/C++/h files)  game sources
  data/ (json, mods, fonts)  game data
  doc/  tools/  tests/  lang/  gfx/  CMakeLists.txt  Makefile
  .travis.yml  CONTRIBUTING.md  LICENSE.txt (CC BY-SA 3.0)  README.md
```

### 2.2 Where each thing lives, and naming

| Topic | Finding | Count (of 10) |
|---|---|---|
| Reverse-domain Java package names | `com.*`, `uk.co.*`, `cn.*`, `edu.*` etc. | 10/10 |
| Module with `src/main/java` (Gradle layout) | OpenFlappyBird, tilt, homescreenarcade, open_flood, HungerMoji, android2048, reversi, MaterialLife | 8/10 |
| Old Eclipse ADT layout (sources at repo root or `src/com/...`, `gen/`, `project.properties`) | android-breakout, newplanegame | 2/10 |
| Gradle wrapper (`gradlew`) | 8/10 (not breakout, not newplanegame) | 8/10 |
| `README.md` at root | 10/10 | 10/10 |
| `LICENSE` file at root | OpenFlappyBird, tilt, homescreenarcade, open_flood, android2048, MaterialLife; COPYING in breakout | 7/10 |
| No license at all | HungerMoji, reversi, newplanegame | 3/10 |
| `.gitignore` | all except breakout and MaterialLife | 8/10 |
| Unit or instrumented test folder (`src/test`, `src/androidTest`) | OpenFlappyBird, tilt, open_flood, reversi, MaterialLife | 5/10 |
| `CONTRIBUTING.md` | none in top 10 (Cataclysm has one) | 0/10 |
| `CHANGELOG` file | none | 0/10 |
| `.github/` (issue templates, workflows) | none | 0/10 |
| CI config | circle.yml (android2048) only | 1/10 |
| Committed IDE files (`.idea/`, `.classpath`, `.iml`) | OpenFlappyBird, homescreenarcade, android2048, reversi, breakout (Eclipse) | 5/10 |
| Committed binaries or build output (`.apk`, `.jar`, `build/`) | reversi (`.apk`), HungerMoji (`wemosdk.jar`), android2048 (`library/build/`), OpenFlappyBird (vendored engine) | 4/10 |
| Vendored engine or library source inside the repo | OpenFlappyBird (AndEngine), tilt (AndEngine + Box2D), android2048 (swipe-menu), Cataclysm (SDL2 etc.) | 4/10 |
| Screenshots or `meta/` assets in repo | homescreenarcade, open_flood, reversi, android2048, MaterialLife | 5/10 |

### 2.3 Build and SDK versions

These are old. The Gradle Android Plugin versions and SDK targets are from the clones.

| Repository | AGP / Gradle plugin | minSdk | targetSdk |
|---|---|---|---|
| OpenFlappyBird | 0.12.2 | 8 | 17 |
| android-breakout | none (ADT) | 8 | 16 |
| tilt-game-android | 1.3.0 | 15 | 22/23 |
| homescreenarcade | 2.3.0 | 14 | 25 |
| open_flood | 3.0.0 | 15 | 23 |
| HungerMoji | 2.0.0 | 19 | 23 |
| android2048 | 3.4.2 | 19 | 28 |
| reversi | 1.3.0 | 9 | 23 |
| MaterialLife | 3.5.2 | 21 | 29 |
| newplanegame | none (ADT) | 8 | 19 |

Commands: `grep -rhoE "(minSdkVersion|targetSdkVersion)..." --include=*.gradle --include=*.xml --include=*.properties`.

**Consequence:** every target is below what Google Play now accepts (see §3.1). None of these builds can be used as-is.

### 2.4 Common patterns to copy

1. **Gradle wrapper, `app` module, `src/main/java/<reverse-domain>/<feature>/`** (8/10 use this layout). Feature subpackages such as `game/`, `model/`, `activity/`, `ui/`, `data/` appear in 6 of the 8.
2. **`src/test` for JVM unit tests and `src/androidTest` for instrumented tests** (5/10). Keep unit tests for the simulation core, which runs on the JVM and needs no device.
3. **Root `README.md` with screenshots and a build section** (10/10 have a README; 5/10 include screenshots). Keep the README short, with build, run and test steps.
4. **Root `LICENSE` file plus `.gitignore`** (7/10 license, 8/10 gitignore). Without a license file the code is not legally reusable.
5. **Assets in `res/` and feature-named folders** (MaterialLife, homescreenarcade).

### 2.5 Outdated patterns not to copy

1. **Eclipse ADT / Ant layout** (sources at repo root or `src/com/...`, `gen/` committed, `project.properties`). 2/10 use it. Google moved off Eclipse ADT long ago; the current build tool is Gradle with Android Gradle Plugin. UNVERIFIED date; see the Android Studio history at https://developer.android.com/studio/releases (not fetched).
2. **Committed IDE files** (`.idea/`, `.classpath`, `.iml`, `.settings`): 5/10. Keep them out with `.gitignore`.
3. **Committed build output and binaries** (`library/build/`, `.apk`, `.jar`): 4/10.
4. **Vendored engines and libraries inside the app repo** (AndEngine, Box2D, SDL2): 4/10. Use a versioned dependency instead, or a separate module.
5. **Very old AGP and SDK versions** (AGP 0.12–3.5, targetSdk 12–29): all 10.
6. **Tutorial-shaped projects** (AndroidPuzzleGame, Android2048GameLesson): code written to accompany a blog post is not a layout to copy.

### 2.6 Licences

We mimic structure only and copy no code. Licence summary of the top 10:

| License | Repositories |
|---|---|
| Apache-2.0 | android-breakout, android2048 |
| MIT | tilt-game-android, open_flood |
| GPL-3.0 | homescreenarcade |
| GPL-2.0 | MaterialLife |
| WTFPL | OpenFlappyBird |
| none in repo | HungerMoji, reversi, newplanegame |

Copyleft licences (GPL, CC BY-SA) do not change the fact that structure and conventions are generally not copyrightable, but this is a legal question. Recommend a licence review before any file is copied. Source of the licence texts: the `LICENSE`/`COPYING` files in each clone.

---

## 3. Native Android technology (late 2026)

### 3.1 Google Play target API requirements

- New apps and app updates must target an API level within one year of the latest Android release. Android 16 (API 36) had a submission deadline of 2026-08-31. Source: https://support.google.com/googleplay/android-developer/answer/11926878 and https://developer.android.com/google/play/requirements/target-sdk
- Existing apps had to target Android 15 (API 35) or higher by 2026-08-31, with extensions possible to 2026-11-01. Source: https://support.google.com/googleplay/android-developer/answer/11926878
- Sources disagree on the window (one older page says two years). The newer one-year rule is the one to plan around. Confirm in the Play Console.
- Decision for us: target API 36 at minimum for the first release.

### 3.2 Native code: 16 KB page size

- From 2025-11-01, new apps and updates that use native C/C++ code and target Android 15+ must support 16 KB page sizes. Java/Kotlin-only apps are generally compatible. Source: https://android-developers.googleblog.com/2025/07/transition-to-16-kb-page-sizes-android-apps-games-android-studio.html and https://developer.android.com/guide/practices/page-sizes
- Later deadline found: from 2027-02-01, updates that do not support 16 KB page sizes cannot be released. Source: https://developer.android.com/guide/practices/page-sizes (search snippet; revision status UNVERIFIED).
- NDK r28 and later compile 16 KB-aligned by default. Source: same page.
- Check with `adb shell getconf PAGE_SIZE`, Android Studio APK Analyzer and lint.

### 3.3 Language and UI toolkit

| Option | Status | Fit for this game |
|---|---|---|
| Kotlin / Java on ART | Standard | UI, menus, save/load, settings |
| C++ via NDK | Standard for games | Simulation core for 10,000 humans and 20,000 animals, if profiling shows Java/ART is too slow |
| Jetpack Compose | Current UI toolkit | Menus, panels, inspector sheets, not the map |
| Jetpack Compose Canvas for the map | Search found no game sources for this | **UNVERIFIED** as a game loop. Not recommended for the 256×256 map |
| libGDX | Java/Kotlin game framework, active through the repos above | Possible; the top-10 repos using it are old (2017–2019) |
| AndEngine | Last push 2018-11-16 (search result) | Not recommended; stale |

Recommendation: a Kotlin app with a native C++ simulation core, a SurfaceView or GLES/Vulkan surface for the map, and Compose for the overlay UI. Mark as engineering judgement; search did not return a source comparing these for this game.

### 3.4 Rendering

- Vulkan is Google's primary low-level graphics API on Android. OpenGL ES is still supported but no longer under active feature development. Source: https://developer.android.com/games/develop/vulkan/overview
- Keep an OpenGL ES fallback for devices where Vulkan drivers are unreliable. Google recommends this. Source: https://android-developers.googleblog.com/2025/03/building-excellent-games-with-better-graphics-and-performance.html
- ANGLE, an OpenGL-on-Vulkan layer, is available from Android 15. Source: same Google blog link as above.
- For a 256×256 tile map: a single textured quad updated from a tile buffer, or instanced sprites for agents, is enough. A full 3D engine is not needed (the plan says no 3D). Engineering judgement, UNVERIFIED for performance.

### 3.5 Threading and background work

- Simulation on a dedicated background thread, UI and render on the main or render thread. Engineering judgement.
- Android background rules: Doze and App Standby defer background CPU and network work. Foreground services are the way to keep running visibly. WorkManager is the recommended API for persistent background work. Sources: https://developer.android.com/develop/background-work and https://developer.android.com/training/monitoring-device-state/doze-standby
- Since Android 8.0, background services are limited while the app is idle; `startForegroundService()` and a prompt `startForeground()` are required. Source: https://developer.android.com/develop/background-work
- Android 16 changed job quota rules for foreground-service jobs. Check the behaviour-change notes before release. Source: power-details page in the search results, https://developer.android.com/topic/performance/power/power-details (UNVERIFIED in detail).
- A time-skipping game (fast-forward) runs while visible. Plan a pause on background and a catch-up simulation on resume, not a continuous background process. Engineering judgement.

### 3.6 Thermal and battery

- ADPF (Android Dynamic Performance Framework) exposes thermal headroom through the Thermal API (Android 11+, API 30) and Performance Hint (Android 12+, API 31). Source: https://developer.android.com/games/optimize/adpf/thermal and https://developer.android.com/stories/games/mediatek-adpf
- Thermal headroom above 1.0 suggests severe throttling. Step quality down before that. Source: https://developer.android.com/games/optimize/adpf/best-practices-adpf
- Let players disable ADPF-driven scaling. Source: https://developer.android.com/games/optimize/adpf/best-practices-adpf
- Netmarble's case study: thermal headroom reduced 1.04 → 0.92 with resolution scaling and adaptive frame rate. Source: https://developer.android.com/stories/games/netmarble-got-adpf

### 3.7 Memory, saving, lifecycle

- Per-app heap limits vary by device and are not verified here. **UNVERIFIED.** Plan for large state in native memory with explicit budgets.
- Save format: a versioned binary file, written atomically (write temp, then rename). Engineering judgement.
- Lifecycle: save on `onPause`/`onStop`, restore on `onResume`. Standard Android guidance, source not fetched (UNVERIFIED).

### 3.8 Testing tools

Observed in the top 10: JUnit unit tests under `src/test` (MaterialLife, reversi) and instrumented tests under `src/androidTest` (OpenFlappyBird, open_flood, reversi, tilt). Source: clone listings in §2. Google's current testing guide was not fetched (UNVERIFIED for the current recommended set).

---

## 4. Performance: 10,000 humans, 20,000 animals on a mid-range phone

No source found in this session for agent-count benchmarks on phones. Everything below is **engineering judgement, UNVERIFIED**, to be measured on a real device before a design is fixed.

Estimate and reasoning:
- 30,000 agents at a 10 Hz simulation tick is 300,000 agent updates per second. A native C++ loop with struct-of-arrays data and a spatial grid can plausibly handle this on a mid-range phone. On ART with one object per agent, allocation and GC pressure are the main risk.
- Rendering only visible agents, and drawing them as batched sprites, keeps the render budget small.

Techniques that help:
1. Struct-of-arrays data layout, no per-tick allocation.
2. Spatial hash or grid for neighbour queries (fear, mating, food).
3. Time slicing: update a subset of humans or animals each tick, with a stable rotation.
4. Level of detail: off-screen and far-away agents update at a coarser rate; the plan already says "watch or change anything", so inspection can force full detail.
5. Fixed-point or integer state for needs and health where it helps determinism and memory.
6. Simulation on a background thread; render reads a snapshot.
7. ADPF thermal headroom to shed load (see §3.6).
8. Save only changed chunks, or snapshot periodically with a version number.
9. Keep 60 FPS as the render target and 10 Hz as the sim target; allow the sim to slow when it cannot keep up, with visible speed control.

Benchmark gate before design freeze: a test scenario at 10,000 humans and 20,000 animals on a named mid-range device, with frame time and thermal headroom recorded. Device not chosen yet (see Open questions).

---

## 5. Comparable games

Sources are search results and review aggregators. Where the source is an aggregator, the claim is marked as such.

### 5.1 WorldBox (touch god sandbox)

- Players praise freedom and how entertaining it is just to watch. Steam reviews are "Overwhelmingly Positive" (29,165 reviews, English). Source: https://store.steampowered.com/app/1206560/WorldBox_-_God_Simulator/ (search snippet, count from the search summary).
- Main complaints: paywalls on core simulation features; content felt thin without mods; a free-to-play player reported hangs and lost saves (autosave); translations unclear. Sources: https://unitq.com/unitq-scorecards/worldboxsandboxgodsim and https://m-s-y.com/en/app/review/worldbox/ (aggregator-based summaries, weight with care).
- Learn: do not paywall core tools; autosave reliably; keep mods or extension in mind; test translations.

### 5.2 Dwarf Fortress (deep simulation)

- Main complaint: steep learning curve, dated and clunky UI, weak tutorial, overwhelming menus. Source: https://www.pcgamer.com/uk/vomiting-goats-kitten-fights-ghost-beheadings-and-other-reasons-steam-reviewers-are-giving-dwarf-fortress-1010-or-higher/ and https://pcgamer.com/tutorials-and-mouse-support-could-make-dwarf-fortress-on-steam-vastly-easier-to-play
- Praised: click-to-inspect controls, depth, emergent stories. Source: PC Gamer review, https://www.pcgamer.com/au/dwarf-fortress-review/
- Learn: a guided first world, tooltips, and click-to-inspect on everything. Keep the deep sim; fix the entry.

### 5.3 Godus and Topia World Builder (touch god games)

- Godus: two-finger camera, reviewers say accuracy is hard on touch. Source: https://apps.apple.com/gb/app/godus/id815181808 (search snippet).
- Topia World Builder: drag on terrain to reshape it, which suits touch. Source: https://www.pocketgamer.com/topia-world-builder/topia-world-builder-a-touch-based-god-sim-is-out-now-for-android
- Learn: touch terrain editing works; separate camera gestures from tool gestures.

### 5.4 What to take away

- Watchable by default, deep when inspected.
- Clear onboarding, unlike Dwarf Fortress.
- No paywall on core tools; reliable autosave.
- Good touch controls, not just a port of mouse controls.

---

## 6. Touch UI for painting, inspecting, and tools

Sources: Infinite Painter gesture docs, https://docs.infinitestudio.art/painter/studio/gestures/ (pinch to zoom, three-finger vertical drag to size a brush). Godus and Topia sources in §5.3.

| Need | Suggested gesture | Basis |
|---|---|---|
| Pan | One finger drag when no tool is active; or two-finger drag | Godus uses two-finger camera (complaint about accuracy) |
| Zoom | Two-finger pinch | Infinite Painter uses pinch |
| Paint terrain | One finger drag with a paint tool selected; a size slider in the tool sheet | Topia drag-to-reshape |
| Brush size | Slider in the tool sheet; optional three-finger drag | Infinite Painter three-finger gesture |
| Inspect | Tap, or long press to lock the inspector | Dwarf Fortress click-to-inspect praised |
| Undo | Undo button, plus an undo history of painted changes | Engineering judgement |

Other points, engineering judgement, UNVERIFIED for mobile guidelines:
- Keep the pan and paint gestures separate by mode so that one finger does not do two jobs.
- Large tap targets; the Material touch-target guideline (48 dp) was not fetched. **UNVERIFIED.** Source to check: https://m3.material.io/foundations/interaction/gestures
- Show a speed control (pause, 1×, 4×, 16×) that is always visible.

---

## 7. Realism check of the tech tree

Sampled, not a full audit. Checked against `docs/archive/tech-tree-before-corrections.md` (322 nodes). Each item below is an observation; history sources are listed as UNVERIFIED because I did not fetch them in this session.

| Node (tree line) | Current prerequisites | Issue | Realistic fix | Source (UNVERIFIED) |
|---|---|---|---|---|
| Gunpowder (line 200) | Distillation, Charcoal; soft-metal ore 3+ | Black powder is saltpetre, sulfur and charcoal. Distillation and metal ore are not required. Gunpowder appears in China before European distillation tradition. | Require saltpetre (nitrate), sulfur and charcoal present in the world; drop Distillation and metal ore. | https://en.wikipedia.org/wiki/Gunpowder |
| Steam engine (line 246) | Mine pump, Gas laws, Precision lathe | Newcomen's atmospheric engine (1712) predates the precision lathe and gas laws. | Make Precision lathe and Gas laws improvements (better engine), not prerequisites. | https://en.wikipedia.org/wiki/Newcomen_atmospheric_engine |
| Coke (line 229) | Charcoal, Blast furnace, Chemistry | Coke was used for smelting in 1709 (Darby), before modern chemistry. | Remove Chemistry as a prerequisite. | https://en.wikipedia.org/wiki/Coke_(fuel) |
| Railway (line 255) | Steam engine, Bulk steel, Road building | Early railways used cast or wrought iron rails. Bessemer steel came later (1856). | Make Bulk steel an upgrade for rails, not a prerequisite. | https://en.wikipedia.org/wiki/Bessemer_process |
| Compass (line 188) | Map making, Iron tools | Lodestone compasses existed before iron tools. | Require lodestone-bearing ore and a suspension method, not iron tools. | https://en.wikipedia.org/wiki/Compass |
| Make fire (line 30) | Keep fire, Sharp stone; hard stone | Friction fire needs wood and a drill, no stone. Requiring hard stone is a workaround. | Make hard stone one of two alternatives (friction or stone strike). | https://en.wikipedia.org/wiki/Fire_making |

Notes:
- The user asked for no unrealistic workarounds. The friction-fire alternative above is the realistic path, not a workaround.
- Some items are fine: keep-fire, pottery needing fire, smelting needing a strong fuel and oxygen, and Torch needing fuel and oxygen all match the rules.

---

## Recommendations

1. **Build on Kotlin plus a native C++ simulation core.** Use a SurfaceView or GLES/Vulkan surface for the map, Compose for the UI. Check with a device benchmark first (§4).
2. **Target API 36 for the first release** (§3.1). Set minSdk from market data, which was not gathered here (UNVERIFIED).
3. **Follow the structure of the modern repositories**, not the old ones: Gradle wrapper, `src/main/java/<reverse-domain>/<feature>/`, `src/test` and `src/androidTest`, root README, LICENSE, `.gitignore`, `docs/`, and CI config. Add `CONTRIBUTING.md` and issue templates, which none of the ten has.
4. **Do not commit IDE files, build output, binaries, or vendored engines** (§2.5).
5. **Use NDK-safe build settings from day one**: 16 KB page-size alignment (§3.2).
6. **Use Vulkan with a GLES fallback** for the map, or a simpler GLES-only path if the map needs only sprites (§3.4).
7. **Adopt ADPF thermal headroom** and let players turn scaling off (§3.6).
8. **Learn from WorldBox**: no paywalls on core tools, reliable autosave, watchable by default. **Learn from Dwarf Fortress**: onboarding and click-to-inspect (§5).
9. **Touch controls**: separate pan and paint by mode; pinch zoom; slider-based brush size; tap or long-press to inspect (§6).
10. **Fix the tech-tree nodes** in §7 with the listed realistic prerequisites. Source each fix before changing the tree.
11. **Benchmark** 10,000 humans and 20,000 animals before the spec freezes the architecture (§4).

---

## Open questions

1. Which mid-range phone is the benchmark target? Needed for §4. Also: what is the minimum Android version to support (market share not gathered)?
2. Is the top-10 ranking acceptable given the search limit (§1.1)? A GitHub account token would allow more search calls; the `gh` token here is invalid.
3. Licence policy: may we study GPL and copyleft repos for structure, or only MIT/Apache/WTFPL ones? Legal review is recommended in any case.
4. Should the tech tree be fully audited (all 322 nodes) against history sources? Only six nodes were sampled.
5. Are the realism fixes in §7 acceptable as design changes, or should the current prerequisites stay as game rules?
6. Memory limits per app on Android and save-file size budget are UNVERIFIED. Who should confirm them?

---

## What could not be verified

- Exhaustive top-10 ranking: search is keyword and topic based (§1.1).
- Agent-count performance on phones (§4): no source found.
- Jetpack Compose Canvas as a game loop (§3.3): no source found.
- Per-app memory limits (§3.7), Material touch-target size (§6), most history sources in §7: not fetched.
- The Android 16 foreground-service job quota detail (§3.5).
- Whether the 2027-02-01 Play deadline for 16 KB page size has been revised (§3.2).
