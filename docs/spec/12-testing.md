# 12. Testing

## 12.1 Kinds
| Kind | Where | Tool | When |
|---|---|---|---|
| Unit | `core/src/test`, `app/src/test` | JUnit 6 | Every push; under 2 minutes |
| Integration | `core/src/test/.../integration` | JUnit 6 | Every push; under 5 minutes |
| Long runs | `tools` (`soak`, `balance`) | Command line on the JVM | Nightly and at stage checks |
| Instrumented | `app/src/androidTest` | AndroidX Test, Compose test rule | Every pull request to `main`, on an emulator (API 29 and 36) |
| Speed | `benchmark` | AndroidX Benchmark on a real phone | Stage checks |

JUnit 6 is for the JVM only; instrumented tests use the runner that AndroidX Test supports (JUnit 4).

Shared helpers in `core/src/testFixtures`: `makeWorld(side = 16)`, `makeState(patch)`, `makeHuman(patch)`, `makeContext(seed = 1)`, `fixtureTree` (6 nodes: `gestures`, `speech`, `sharp-stone`, `keep-fire`, `make-fire`, `smelting`). `makeState()` has default air, all loam, no life.

## 12.2 Named tests that prove the goals
| Id | Test |
|---|---|
| T-ENG-1 | Same seed and commands give the same state hash after 2,000 ticks |
| T-ENG-2 | 500 ticks, save, load, 500 ticks equals 1,000 ticks |
| T-SAV-1 | Read(write(state)) equals state; garbage, cut-off, bad CRC and newer version give the right `SaveError` and change nothing |
| T-SAV-2 | Every sample save of an older format loads |
| T-CON-1..27 | One per property (12.3). Each changes only that property and shows the listed effect |
| T-WLD-1 | Same `WorldSpec` gives the same world; sizes other than 128, 192, 256 are refused |
| T-WLD-2 | `canBreathe` false at 2.9, true at 3; `canBurn` false at oxygen 4.9, true at 5; a fire goes out the day oxygen drops to 4 |
| T-WLD-3 | At rain 10, land beside a river floods within a year on 20 of 20 seeds; at rain 0, no lightning fire in 5 years |
| T-WLD-4 | Distances equal a brute-force search on 100 random maps, for every tag |
| T-WLD-5 | With coal but no copper on a map, the `copper` tag is nowhere (deposits are separate) |
| T-NAT-1 | A grazer without plants starves; salted water kills land grazers that drink it; fish vanish at acid 8 |
| T-NAT-2 | 20,000 cap holds for 1,000 ticks of forced breeding; spawning past it is refused whole |
| T-NAT-3 | Child tolerance never differs from the parents' average by over 0.2; oxygen falling 3 points over 300 years keeps some animals that a sudden fall kills |
| T-NAT-4 | Animals and people (3.4): a well-fed animal, a tamed one, and one with prey in range never attack; nobody on their own home tile is attacked; one attack never kills a person with health above 60; over many trials, more people nearby or a higher `G` gives fewer hits; the same seed gives the same attacks |
| T-HUM-1 | Over 10,000 draws: maximum age in 108–132, traits in 0–1, child average within 0.05 of the parents' |
| T-HUM-2 | 10,000 people: no two equal gene sets, no two equal living names |
| T-HUM-3 | An ordinary person at maximum age dies of `AGE`; nobody ordinary ever passes 132 with `slowAgeing` active |
| T-HUM-4 | Each `DeathCause` can be produced and is reported correctly |
| T-HUM-5 | `conceptionFactor`: 8,000 → 1; 9,000 → 0.5; 10,000 → 0. Living + unborn stays ≤ 10,000 for 50 forced-growth years, twins included |
| T-HUM-6 | Every mode has a rule; thirsty people beside water drink; people on newly painted water move or drown |
| T-KNO-1 | For every one of the 241 actions, `canDo` is false until its node is known. All 11 instincts work with no nodes |
| T-KNO-2 | `TreeLoader` accepts the shipped file (323 nodes) and refuses each fault in 5.1 |
| T-KNO-3 | Someone who has seen fire and sparks but has no fuel within reach never discovers or is taught `make-fire`; with fuel added they do. With a gift and no fuel they know it but cannot use it |
| T-KNO-4 | `make-fire` opens with wood and no hard stone, and with hard stone and coal and no wood; not at oxygen 4 |
| T-KNO-5 | Exposures 50 years apart both count; curiosity 0.9 discovers sooner than 0.1 over 200 trials |
| T-KNO-6 | `alloying` needs copper and tin; tin in the store by trade is enough |
| T-KNO-7 | Every one of the 56 phenomena can be raised by a scripted scene. Each assignment proves those it raises (5.3), J3 all 56 together |
| T-KNO-8 | Last holder dies unrecorded: `KNOWLEDGE_LOST`. With a readable record: `KNOWLEDGE_DORMANT`, and a reader regains it |
| T-PER-1 | Every row of the edge-case table in 7.5 |
| T-PER-2 | Killed, reborn with new genes, same memories and skills; can speak at 2, not at 1; uses an age-12 skill at 12 |
| T-PER-3 | A Perpetual aged 300 is alive if nothing else kills them |
| T-GOD-1 | Every command type has a success test and one test per refusal reason |
| T-UI-1 | New world → run → inspect → edit → save → kill process → continue, on API 29 and 36 |
| T-UI-2 | A pinch never paints; back closes in the stated order; all buttons ≥ 48 dp and labelled; 200% text; rotation keeps the session |

## 12.3 Consequence tests
Each runs two copies of a small world for up to 10 years.

| Property | Expected difference when raised |
|---|---|
| hardness / edge | Digging takes longer / `sharpStone` tag appears |
| fertility / land poison / fuel | More biomass / less biomass and lower health / longer fires |
| each of 12 deposits | Its tag appears and its node's needs are met; coal and oil raise fuel; lead and uranium raise poison |
| water salt / poison / acid / nourishment / kind | Not drinkable / drinkers sicken / fish die, records wear / more fish / rivers flood and give `river` |
| oxygen / carbon dioxide / air poison / warmth / rain | Fire possible / more growth and warmth / lung illness / different species survive / more moisture, storms, floods |

That is 5 + 12 + 5 + 5 = 27 tests: T-CON-1 to T-CON-27.

## 12.4 Long runs
`./gradlew :tools:run --args="soak --years 500 --seeds 1..20 --side 128 --founders 30 --oxygen 7"` prints per seed: people (now, most, and every 25 years), settlements, nodes found, animals, species lost, year of first fire, farming, writing, smelting, deaths by cause, slowest tick. The balance targets are told and do not fail a run until C3 has tuned them. Exit code 1 if any check fails:
- no exception, no value out of range, caps never passed;
- **Balance targets for default worlds (T, untested):** under 20% of seeds lose all people in 500 years; at least 70% have fire by year 500; at least 90% keep 10 of 14 animal species for 200 years without people; no seed reaches steel by year 500.
- **Contrast check:** with oxygen below 5, no seed ever has `make-fire`. This one fails the run.

## 12.5 Speed gate
Scenario `full`: side 256, 10,000 people each knowing 100 nodes, 20,000 animals, speed MAX, 20 minutes on the reference phone, unplugged, room temperature. Pass = the table in 9.8. Record model, Android version and temperature in `docs/benchmarks/`.
A first gate runs in stage 1 with stand-in people (needs, movement, one tag check per day). If it is under 60 ticks a second there, the overseer stops and reports to the user before stage 3.

## 12.6 Acceptance per stage
| Stage | Player can | Passes when |
|---|---|---|
| 1 World | Make, paint, change air and water, save, load | T-ENG, T-SAV, T-WLD, T-UI-1 without people; first speed gate |
| 2 Nature | Watch plants and animals | T-NAT, T-CON for land, water, air as far as they show without people; a 200-year run that passes the hard checks of 12.4 (no exception, no value out of range, caps never passed) and reports the species. How many species live on is tuned by C3 |
| 3 People | Follow unique people; tech tree works | T-HUM, T-KNO; 300 years on 5 seeds, never over the cap; fire in some seeds and not others |
| 4 Perpetuals | See one reborn and use an old skill | T-PER |
| 5 Later eras | Metals to space | A guided run in which the test supplies exposures and resources reaches 323 of 323 nodes |
| 6 Release | Install from a bundle | All tests, full speed gate, accessibility scan, user's Play list (9.10) |
