# 16. Decisions, open questions, unverified items

## 16.1 Decisions made by the spec writer, not by the user
**Please check these.** Each can be changed; the first group changes how the game feels.

### Affecting the design you approved
| # | Decision | Where |
|---|---|---|
| D1 | One "ore" slider became twelve separate deposits, and "melting heat" is gone. This follows the research review. Some worlds will lack tin, lodestone and so on, and never reach what needs them | 2.2 |
| D2 | 194 of 322 tech nodes were changed and one (`riding`) added, making 323. Most changes remove prerequisites history did not need. About 180 rest on judgement, not on a source | 6 |
| D3 | A requirement can now offer real alternatives ("copper **or** iron tools") through `knowledgeAny` | 5.1 |
| D4 | Goods carried or traded into a settlement's store count as "within reach". Your rule names distances only. Without this, bronze would need copper and tin side by side. Being within 5 tiles of home also counts as being at home | 2.13, 5.5 |
| D5 | Two new resource tags: `power` (a running power works) and `sap` (a sap plant, for rubber) | 2.13 |
| D6 | Being taught needs the earlier nodes and the resources, but **not** the experiences | 5.7 |
| D7 | Perpetuals stop ageing at 30 | 7.1 |
| D8 | On death, a Perpetual's soul enters an existing pregnancy if there is one with 30+ days left; otherwise it waits | 7.2 |
| D9 | Nothing runs while the app is closed or hidden. The world waits | 9.6 |
| D10 | Life extension slows frailty but never lifts the 108–132 year limit | 4.8 |
| D11 | Water bodies have a kind (river, lake, sea), a small extra beyond the four water properties | 2.3 |
| D12 | The middle of the map is warmer than its edges, with seasons | 2.4 |
| D13 | Couples in the birth model are a woman and a man, both 18 or older; other close bonds are friendships | 4.10 |
| D14 | Violence includes fights and food raids, but no war system | 4.14 |
| D15 | Off-world homes and missions are numbers and chronicle entries; no other planet can be seen | 4.8 |
| D16 | New worlds start with 30 founders, 2 of them Perpetual | 2.11 |
| D17 | Founders know nothing, and neither do people the player places | 8.1 |

### Technical
| # | Decision | Where |
|---|---|---|
| D18 | Kotlin only, no C++; OpenGL ES 3.0; `GLSurfaceView` in Compose | 9 |
| D19 | Minimum Android 10 (API 29), target API 36 | 9.1 |
| D20 | Reference phone Pixel 6a; 30 game days a second at 10,000 people is kept as the target (your plan set it for a laptop) | 9.8 |
| D21 | No permissions, no internet, no accounts, no ads; store audience 13+ | 9.10 |
| D22 | Worlds are left out of Google's automatic backup, because of its 25 MB limit; players can export | 9.7 |
| D23 | English only, no sound, in version 1 | 10 |
| D24 | Application id placeholder `game.perpetual.app` | 9.1 |
| D25 | The corrected tree is supplied as a data file beside this spec, so builders do not retype it | data/ |
| D26 | The label set, templates, branch and commit rules | 14 |
| D27 | The deposits list, all species, materials, rates and balance targets | 2–5, 12 |

## 16.2 Open questions for the user
None of these stops wave 0 or 1.
1. **Licence:** which one, if any? (14.7) Needed before the repository is made public.
2. **Phone:** which real device can be used for speed tests? Needed for the first speed gate. If the gate fails, do you accept a lower speed or a move to C++?
3. **Name and application id:** is "Perpetual" final, and is `game.perpetual.app` acceptable? Needed before stage 6. Whether the name is free on Google Play was not checked.
4. **Repository:** public or private, and under which account?
5. **Play account:** personal or organisation, and will the game be free or paid?
6. **Tech tree:** do you want the 180 judgement-only changes checked against sources before stage 5? That is a separate research task.

**Answered on 2026-12-28:** question 2, the phone: a Samsung Galaxy S22 Ultra, European model. The targets in 9.8 stay as written for the Pixel 6a, so a pass on this phone does not prove them for that one. Tiles (G1 against 8.4): an `EditTile` command, offered only when the player turns it on.

## 16.3 Unverified
**Never run or measured**
- No code exists. Every speed, memory, size and time figure is a target or estimate.
- Every number marked (T) and every balance target is a guess. The formulas have not been simulated, so populations may die out or explode until C3.
- That every phenomenon happens often enough in play. The script proved only that all 323 nodes are reachable in principle.
- That results are the same on different devices.

**Not confirmed by a source**
- The historical basis of the 180 "J" and 2 "R" changes, and of all 128 unchanged nodes. The 13 "S" nodes were checked against search summaries only.
- Compatibility of Kotlin 2.4.21 with Android Gradle plugin 9.5.3, and how to write `compileSdk` 37.1 in the build file. W0 proves this first.
- Latest versions of Google's AndroidX libraries (its download server was blocked here).
- That Google Play requires app signing by Google for new apps, and any newer developer identity rules.
- Typical heap limits on 4 GB phones. The device share for API 29 comes from a third party.
- The Android 17 memory limits' effect on this game.

**Carried over from the review**
- The reference repository list is a search result, not proof of the true top ten.
- Licences of the reference repositories come from the review and were not checked again.

## 16.4 Checks made on this spec
Every file was written in one pass; then a script compared names across files: tags, modes, commands, refusal reasons, phenomena, experiences, actions, links and label count all match. Parts 02, 03 (animals), 04 (purposes and modes) and 06 were read again by eye. The Kotlin in 13 was not compiled.

## 16.5 Conflicts between sources, and how they were settled
| Conflict | Settled by |
|---|---|
| Research: C++ core, Vulkan. Review: Kotlin, OpenGL ES 3.0 | Review |
| Research: 10 updates a second. Plan: one tick is one day at 1, 7, 30 or maximum | Plan |
| Plan: "Making fire" needs sharp stone. Review: it does not | Review |
| Plan: "Ore (and melting heat)" slider. Review: separate deposits | Review |
| Plan: browser game. User: native Android | User |
| Old build plan: growth is 0 at rain 0. Here: 0 unless fresh water or a channel is near, as beside a desert river | This spec |
| Old build plan: 16 property tests. Here: 27, one for each deposit too | This spec |
