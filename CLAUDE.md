# Rules for agents

- Read `docs/spec/README.md` first. Spec 13 wins on names and types, spec 06 and the data file on tech requirements.
- Edit only the files your assignment owns (spec 15). Only the overseer changes `contracts/`.
- Write the tests first. Never weaken a test value to make it pass.
- No `kotlin.random` or clock reads in `core`; use the simulation's random numbers.
- Never add a tech-tree route only to open a path.
- Do not add a licence; the owner has not chosen one.
- Models: the overseer and reviewer is Sonnet, escalating to Opus only on the triggers in spec 15.
- Branch and commit rules: `CONTRIBUTING.md`.
