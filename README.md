# Perpetual

A god-simulation for Android. Make a small two-dimensional world, fill it with life and people, then watch or change anything. Humans start as capable as animals; everything more comes from a tech tree. Perpetuals are reborn with all their memories.

**Status:** stages 1 to 4, the world, its plants and animals, its people and the Perpetuals, are built. You can make a world, which lives for five years before its first people and you arrive, and follow any of them: each has a name, looks, traits, memories and bonds of their own, and learns only from what they see, do and are taught. You can look at the tech tree, the chronicle and everyone in the world; edit, heal or end a person and give them knowledge; place people, plants and animals, paint land and water, bring storms or calm, and change the air, the materials and the species. Perpetuals, two of the first people by default, are reborn with all they remember and know; you can make and place more, and find them in a list of their own. Later eras come with stage 5. The numbers are not balanced yet: bands stay small, illness and hunger kill many, and in about half of the worlds everyone is gone within 300 years. The first speed test on a phone [passed](docs/benchmarks/README.md), with stand-in people.

**Screenshot:** none yet.

**Licence:** No licence yet: all rights reserved. The owner has not chosen one, so no licence file is included.

## Build, run and test
You need JDK 17 and the Android SDK with platform 37.1. Set `ANDROID_HOME`, or `sdk.dir` in `local.properties` (not committed). The Gradle wrapper is in the repository.

```
./gradlew check                            # style, banned-call search, unit tests and lint
./gradlew :core:test                       # the simulation's tests, on the computer
./gradlew :app:assembleDebug               # debug APK: app/build/outputs/apk/debug/
./gradlew :app:assembleSpeed                # fast APK with a speed test: app/build/outputs/apk/speed/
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
| `app/` | The Android app: session, map, screens and settings |
| `tools/` | Command-line runs: soak, balance, tree check, desktop speed |
| `benchmark/` | Speed tests on a real phone |
| `assets/` | Game data (JSON) and art |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Set-up, branches, commits, tests and the tech-tree rule |
| [CHANGELOG.md](CHANGELOG.md) | What changed, release by release |
| [.github/labels.yml](.github/labels.yml) | The issue and pull request labels |

The folder layout is in [spec 14](docs/spec/14-repository.md). The folders `app`, `core`, `tools`, `benchmark`, `assets` and `docs`, and each package folder of `core`, have a README: start there.

## Conduct and security
Be kind to other people: see the [code of conduct](CODE_OF_CONDUCT.md). To report a security problem, follow [SECURITY.md](SECURITY.md); do not open a public issue for it.
