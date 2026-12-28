# 0003. Contracts for waves 2 to 5

**Date:** 2026-12-28. **Decided by:** the overseer, after an Opus 5.6 design pass over every assignment of waves 2 to 5.

## Problem
The rules of 02 to 08 and 10 need values that the shared types could not hold: unfinished buildings, help that lasts a month, trust,
who has met whom, yearly counts, pins. Some rules had no owner, two disagreed (study in 4.8 and 5.6), and nothing said what an event
carries. Changing the types during wave 2 would stop every worker at once.

## Decision
- The types and functions are added to 13, with a new table of what each event carries (13.4). `Humans.immunity` becomes `immuneUntil`,
  and `Settlement.machinePower` becomes `Aid.MACHINES`.
- During a tick only `LifecycleSystem` kills. All others call `Humans.hurt`.
- Study: 5.6 wins. Study days are one number per person and help with every node.
- Farming: a yearly harvest depends on how many days the field was worked. A field rests only after a whole year without work.
- Who does, counts and raises what is listed in 4.17, 5.3 and 5.4.

## Answered by the user
- Wild animals may attack people (3.4). Guarding, walls, arms, homes and company protect them.
- The star (★) stays with the life, not with the soul. A list of Perpetuals (10.8), open at any time, finds a reborn one again.
