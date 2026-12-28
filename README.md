# Perpetual

A god-simulation for Android. Make a small two-dimensional world, fill it with life and people, then watch or change anything. Humans start as capable as animals; everything more comes from a tech tree. Perpetuals are reborn with all their memories.

**Status:** the specification is written. Built so far: the project and its checks; the shared types; the random numbers; the simulation's tick loop, snapshots and speed check (`core/engine`; the speed check runs stand-in people on this computer, not a real world); the world rules for air, fire, water, poison, warmth and plant growth, and the index of resources within reach (`core/world`); and the map view with its camera and gestures (`app/map`, which no session feeds yet). Not built yet: world generation and painting, the save format, the session that runs the simulation, the settings store, the screens, the tile inspector, and the life, people and knowledge of stages 2 to 4. The app still shows only its name, so the game cannot be played. Nothing has been measured on a phone.

**Screenshot:** none yet. The first one comes with the stage 1 world screen.

**Licence:** No licence yet: all rights reserved. The owner has not chosen one, so no licence file is included.

## Build, run and test
You need JDK 17 and the Android SDK with platform 37.1. Set `ANDROID_HOME`, or `sdk.dir` in `local.properties` (not committed). The Gradle wrapper is in the repository.

```
./gradlew check                            # style, banned-call search, unit tests and lint
./gradlew :core:test                       # the simulation's tests, on the computer
./gradlew :app:assembleDebug               # debug APK: app/build/outputs/apk/debug/
./gradlew :app:installDebug                # install on a connected phone or emulator
./gradlew :app:connectedDebugAndroidTest   # tests on a connected phone or emulator
```

The debug key is made on each computer. A debug APK built on another computer does not install over this one, and uninstalling removes saved worlds. CI runs the same checks on every push and pull request (see [CONTRIBUTING](CONTRIBUTING.md)).

## Where to look
| Path | What is there |
|---|---|
| [docs/spec/](docs/spec/README.md) | The full specification. Start here |
| [docs/spec/16-decisions-and-open-items.md](docs/spec/16-decisions-and-open-items.md) | Decisions to check, open questions, unverified items |
| [docs/spec/data/](docs/spec/data/) | The corrected tech tree, as data and as tables |
| [docs/programmers-guide.md](docs/programmers-guide.md) | How the code fits together, and what is built |
| [docs/decisions/](docs/decisions/README.md) | One short file per decision |
| [docs/research/](docs/research/research-review.md) | Research and its review |
| [docs/archive/](docs/archive/) | Earlier plans, replaced by the specification |
| `core/` | The simulation: plain Kotlin, no Android code |
| `app/` | The Android app: the map so far; the session, settings and screens are not built yet |
| `tools/` | Command-line runs: soak, balance, tree check, desktop speed |
| `benchmark/` | Speed tests on a real phone |
| `assets/` | Game data (JSON) and art |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Set-up, branches, commits, tests and the tech-tree rule |
| [CHANGELOG.md](CHANGELOG.md) | What changed, release by release |
| [.github/labels.yml](.github/labels.yml) | The issue and pull request labels |

The folder layout is in [spec 14](docs/spec/14-repository.md). The folders `app`, `core`, `tools`, `benchmark`, `assets` and `docs`, and each package folder of `core`, have a README: start there.

## Conduct and security
Be kind to other people: see the [code of conduct](CODE_OF_CONDUCT.md). To report a security problem, follow [SECURITY.md](SECURITY.md); do not open a public issue for it.
