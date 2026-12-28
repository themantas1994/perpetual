# 0001. Contract changes before W0

**Date:** 2026-12-28. **Decided by:** the overseer, after an Opus 5.6 design review; the user asked for that review to decide.

## Problem
The signatures in spec 13 could not build stage 1: a world needed a tech tree it was never given, the save header had nowhere to live,
random states could not be saved or restored, saving and loading would have changed a world, and several types shared by parallel
assignments were not declared.

## Decision
The changes are written into spec 13 (including the new 13.3 for app interfaces), 9.4, 14.1 and 15. No game behaviour changes.
Assignment A9, a read-only tile inspector, is added at the user's choice because T-UI-1 includes an inspect step.

## Afterwards
The points left open here, a second contract pass and the two rules for study, are settled in [0003](0003-contracts-for-waves-2-to-5.md).
