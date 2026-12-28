> **Archived.** This is the browser version; replaced by docs/spec/15-build-plan.md.

# Perpetual: Parallel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan. Where this plan says assignments run in parallel, it overrides the one-at-a-time rule: each worker has its own git worktree and its own files.

**Goal:** Build the god-simulation in the game plan, with independent assignments running side by side under one overseer.

**Architecture:** A TypeScript simulation that runs in a Web Worker, separate from a 2D canvas screen. One first assignment fixes all shared types; every later assignment builds one module against them and owns its own files.

**Tech Stack:** TypeScript (strict), Node 22, Vite, Vitest, Canvas 2D. No runtime libraries.

**Spec:** `perpetual-game-plan.md` (read it with this plan).

## Global Constraints

- 1 tick = 1 game day. 365 days = 1 year.
- Living humans plus unborn children never exceed 10,000. Births taper from 8,000.
- Animals never exceed 20,000. World side is 128, 192 or 256 tiles.
- Maximum age is 108 to 132 years, set per person.
- All property sliders run 0 to 10. Breathing needs oxygen 3; fire needs oxygen 5.
- With 10,000 people, at least 30 ticks per second.
- Every human action is an instinct or is allowed by a tech node.
- Tech requirements describe material properties, never material names.
- A prerequisite or alternative goes into the tree only if it is realistic, never just to pass a check or open a locked path.
- The tech tree has at least 300 nodes. `perpetual-tech-tree.json` is the starting data.
- Simulation code never calls `Math.random` or `Date.now`. All chance comes from `ctx.rng`.
- Tuning numbers live in each module's `rates.ts`.
- A worker edits only the files its assignment owns. Nobody but the overseer changes `src/contracts/`.

## Review Focus

| Situation | What a player would expect | Owner |
|---|---|---|
| Fuel runs out after people learned fire | The knowledge stays; the action stops until fuel returns | B2 |
| A change kills everything (oxygen set to 0) | The game keeps running and records the loss | B1, B3 |
| Water painted over people | They move to land, or drown if none is near | B2 |
| A mother dies while carrying a Perpetual's soul | The soul returns to the front of the queue | B7 |
| A damaged or old save is loaded | A clear message; the current world is untouched | A1, A4 |
| Placing people or animals at the limit | Refused with a reason; the count never exceeds it | B1, B9 |

---

## 1. Who does what

### Models

| Model | Used for | List price per 1M tokens (in / out) |
|---|---|---|
| Opus 5.6 | Design-heavy and cross-module work; second review when needed | $4 / $20 |
| Sonnet 5.6 | Overseer and reviews; well-specified modules | $2 / $10 |
| Haiku 5.5 | Small, tightly specified work | $0.10 / $0.50 (prompts up to 100K) |

Prices are API list prices as of 10 December 2026. A Claude subscription counts usage differently. Effort levels are `low`, `medium`, `high`, `xhigh`, `max`.

### Overseer

**Sonnet 5.6, effort `high`.** The overseer is the main session. It starts workers, sends each delivery to a **fresh Sonnet 5.6 reviewer** at the effort in the table below, issues the verdict, merges approved work and runs the stage checks. It does not write module code.

The reviewer never sees the worker's reasoning, only the plan, the diff and the tests. **Opus 5.6 reviews only when one of the triggers in section 2 applies**, at the same effort. Sonnet may miss subtle faults in Opus-built work, so try the game yourself at each stage check.

### Assignments

At most 5 workers run at once, so reviews don't pile up.

| ID | Assignment | Worker | Effort | Review effort | Needs |
|---|---|---|---|---|---|
| **Wave 0: alone** | | | | | |
| W0 | Project setup and shared types | Opus 5.6 | xhigh | max |  |
| **Wave 1: parallel (the world)** | | | | | |
| A1 | Engine, saving, speed test | Sonnet 5.6 | high | high | W0 |
| A2 | World rules and consequences | Sonnet 5.6 | high | high | W0 |
| A3 | World generation and painting | Sonnet 5.6 | medium | high | W0 |
| A4 | Map screen and controls | Sonnet 5.6 | medium | high | W0 |
| A5 | Tech tree loader and checks | Sonnet 5.6 | high | high | W0 |
| A6 | Genes and names | Haiku 5.5 | high | high | W0 |
| **Wave 2: parallel (life, people, knowledge)** | | | | | |
| B1 | Plants, animals, adaptation | Opus 5.6 | high | xhigh | W0 |
| B2 | Human needs and behaviour | Opus 5.6 | high | xhigh | W0 |
| B3 | Birth, death, disease, the limit | Sonnet 5.6 | high | high | W0 |
| B4 | Memories | Haiku 5.5 | high | high | W0 |
| B5 | Exposure and discovery | Opus 5.6 | high | xhigh | W0 |
| B6 | Teaching, skills, records | Sonnet 5.6 | high | high | W0 |
| B7 | Perpetuals | Sonnet 5.6 | high | high | W0 |
| B8 | Inspector, follow, chronicle | Sonnet 5.6 | medium | high | W0 |
| B9 | God powers | Sonnet 5.6 | medium | high | W0 |
| B10 | God tool screens | Sonnet 5.6 | medium | high | W0 |
| **Wave 3: one after another (joining)** | | | | | |
| C1 | Join world and nature | Opus 5.6 | high | xhigh | A1–A4, B1 |
| C2 | Join people, knowledge, Perpetuals | Opus 5.6 | xhigh | max | C1, A5, A6, B2–B10 |
| **Wave 4: parallel, except D2 after D3** | | | | | |
| D1 | One test per world property | Sonnet 5.6 | high | high | C2 |
| D3 | Speed tuning | Opus 5.6 | xhigh | max | C2 |
| D2 | Balance runs and tuning | Opus 5.6 | high | xhigh | D3 |
| D4 | Eras 3–4 in play (metals, classical) | Sonnet 5.6 | high | high | C2 |
| D5 | Eras 5–7 in play (medieval to industrial) | Sonnet 5.6 | high | high | C2 |
| D6 | Eras 8–10 in play (electric to space) | Sonnet 5.6 | high | high | C2 |

Wave 2 depends only on W0, so it can start before Wave 1 finishes if there is a free worker.

---

## 2. Oversight: approve, revise or escalate

### Every worker follows this cycle
1. Work in its own worktree, on branch `work/<ID>`.
2. Write the tests listed for the assignment.
3. Run `npx vitest run <its tests>` and confirm they fail.
4. Implement until they pass.
5. Run `npx vitest run && npx tsc --noEmit`.
6. Commit, then report: `DONE`, `BLOCKED` or `NEEDS_CONTRACT_CHANGE`, with the test output and any departure from the plan.

### The reviewer checks each delivery
1. Runs the tests and type check itself. A report is not proof.
2. `git diff --name-only` shows only owned files.
3. Every listed test exists and its values were not weakened.
4. No `Math.random` or `Date.now` in simulation code.
5. Reads the code against the game plan.
6. For simulation modules, times the module against its share of the 33 ms tick: world 3, nature 10, people 12, knowledge 5, everything else 3.

### Verdicts

| Verdict | When | What happens |
|---|---|---|
| **APPROVE** | All checks pass | Merge to `main`, run the whole suite |
| **REVISE** | Fixable faults | Back to the same worker with the findings; at most 2 rounds |
| **ESCALATE (review)** | A trigger below applies | A fresh Opus 5.6 reviewer checks the same delivery; its verdict stands |
| **ESCALATE (model)** | 2 rounds failed, or the approach is wrong | A fresh worker one step up, given the findings |
| **ESCALATE (to you)** | See below | Overseer stops that assignment and asks; others continue |

**Opus review triggers:**
- The Sonnet reviewer cannot tell whether the code matches the game plan.
- The same fault is still there after a revision.
- Someone asks to change `src/contracts/` after W0.
- A stage check fails.
- A module misses its share of the 33 ms tick.

**Worker ladder:** Haiku 5.5 high → Sonnet 5.6 high → Opus 5.6 high → Opus 5.6 xhigh → Opus 5.6 max → you. Start one step above the failed worker's model and effort. Work done at `max` is reviewed at `max`, and if it fails it comes to you.

**Comes to you:** the game plan is unclear or contradicts itself; a fix would change a behaviour you approved; the speed target can't be met; a stage check still fails after escalation; anything that costs money or reaches outside the repository.

**Contract changes:** the worker stops and describes the change. The overseer decides, edits `src/contracts/`, runs the suite and tells every running worker.

---

## 3. Assignments

Each lists the files it **owns**, what it **produces** for others, and the **tests** that prove it.

### W0: Project setup and shared types

**Owns:** `package.json`, `tsconfig.json`, `vite.config.ts`, `src/contracts/`, `tests/fixtures.ts`

**Produces:** `src/contracts/index.ts`:

```ts
export type Id = number; export type Tick = number; export type TileIndex = number; // y*width+x
export const LIMITS = { maxHumans: 10_000, taperFrom: 8_000, maxAnimals: 20_000, maxSide: 256,
  daysPerYear: 365, maxAgeLow: 108, maxAgeHigh: 132, ordinaryMemories: 100 } as const;
export const THRESHOLDS = { breatheOxygen: 3, fireOxygen: 5 } as const;
export const INSTINCTS = ['eat','drink','sleep','move','shelterNatural','flee','fightBody',
  'mate','careForYoung','callOut','imitate'] as const;

export interface Rng { next(): number; int(n: number): number; chance(p: number): boolean; state(): number }

export interface Material { id: Id; name: string; hardness: number; edge: number; fertility: number;
  poison: number; fuel: number; ore: number; meltingHeat: number }
export interface WaterBody { id: Id; salt: number; poison: number; acid: number; nourishment: number }
export interface Air { oxygen: number; carbonDioxide: number; poison: number; warmth: number; rain: number }
export interface World { width: number; height: number; materials: Material[]; tiles: Uint16Array;
  water: Int32Array /* body id, -1 = land */; waterBodies: WaterBody[]; fire: Uint8Array; air: Air }

export interface Tolerance { oxygenMin: number; warmthMin: number; warmthMax: number;
  poisonMax: number; saltMax: number }
export interface Species { id: Id; name: string; kind: 'plant'|'animal'; diet: Id[]; size: number;
  temper: number; woody: number; fibre: number; edible: number /* plants, 0..10 */; tolerance: Tolerance }
export interface Animal { id: Id; species: Id; tile: TileIndex; ageDays: number; energy: number;
  tolerance: Tolerance }

export interface Genes { strength: number; endurance: number; dexterity: number; curiosity: number;
  memory: number; sociability: number; temper: number; fertility: number; // traits 0..1
  maxAgeYears: number; tolerance: Tolerance }
export interface Needs { hunger: number; thirst: number; fatigue: number; cold: number; social: number }
export interface Memory { tick: Tick; kind: EventKind; other?: Id; tile?: TileIndex; tag?: string;
  feeling: number; weight: number }
export interface Pregnancy { father: Id; dueTick: Tick; soul: Id | null }
export interface Human { id: Id; name: string; sex: 'f'|'m'; mother: Id|null; father: Id|null;
  bornTick: Tick; genes: Genes; tile: TileIndex; health: number; needs: Needs;
  known: Record<string, number> /* node id -> skill 0..100 */; exposures: string[];
  counters: Record<string, number>; memories: Memory[]; soul: Id|null; pregnancy: Pregnancy|null }
export interface Soul { id: Id; waitingSince: Tick|null; memories: Memory[];
  known: Record<string, number>; exposures: string[]; pastLives: Id[] }
export interface Written { id: Id; node: string; tile: TileIndex; material: Id; condition: number }

export type DeathCause = 'hunger'|'thirst'|'cold'|'heat'|'poison'|'suffocation'|'disease'
  |'accident'|'violence'|'childbirth'|'age'|'god';
export type EventKind = 'birth'|'death'|'rebirth'|'injury'|'discovery'|'lesson'|'gift'
  |'firstSight'|'journey'|'disaster'|'recordLost'|'knowledgeLost';
export interface SimEvent { tick: Tick; kind: EventKind; actor?: Id; other?: Id; tile?: TileIndex; tag?: string }

export type MaterialProp = 'hardness'|'edge'|'fertility'|'poison'|'fuel'|'ore'|'meltingHeat';
export type ExposureReq =
  | { kind: 'material'; how: 'seen'|'handled'; min: Partial<Record<MaterialProp, number>> }
  | { kind: 'phenomenon'; id: string }   // 'naturalFire', 'sparks', 'seedSprouting', 'oreChanged'
  | { kind: 'experience'; id: string; atLeast: number };  // 'groupYears', 'storesKept'
export type ResourceIndex = Uint32Array; // one bit per tag, per 8x8 block
export type ResourceTag = 'fire'|'hotFire'|'coal'|'oil'|'stone'|'sharpStone'|'clay'|'sand'|'soil'
  |'ore3'|'ore5'|'ore6'|'ore7'|'ore8'|'ore9'|'ore10'|'water'|'freshWater'|'saltWater'|'fishWater'|'river'
  |'wood'|'fibre'|'edible'|'animal'|'bigAnimal'|'tameAnimal';
export interface TechNode { id: string; name: string; era: string; knowledge: string[]; exposure: ExposureReq[];
  needs: ResourceTag[][] /* every group present; any one tag satisfies a group */;
  allows: string[] /* 'x' = new action, '+x' = better at x */; visible: boolean; minAge: number; dailyChance: number }
export type Purpose = 'food'|'water'|'warmth'|'shelter'|'health'|'safety'|'travel'|'make'|'record'
  |'teach'|'study'|'power';
export interface ActionDef { id: string; serves: Purpose }

export interface SimState { seed: number; tick: Tick; nextId: Id; world: World; species: Species[];
  plants: Float32Array /* tile*plantSpecies */; animals: Animal[]; humans: Map<Id, Human>;
  souls: Soul[]; records: Written[]; chronicle: SimEvent[]; rng: Record<string, number> }
export interface Ctx { tick: Tick; rng: Rng; events: SimEvent[]; tree: TechNode[]; actions: ActionDef[] }
export interface System { name: string; update(s: SimState, ctx: Ctx): void }

export type Command =
  | { type: 'paint'; tiles: TileIndex[]; material: Id }
  | { type: 'paintWater'; tiles: TileIndex[]; body: Id | null }
  | { type: 'setAir'; patch: Partial<Air> }
  | { type: 'setWaterBody'; body: WaterBody }
  | { type: 'defineMaterial'; material: Material }
  | { type: 'defineSpecies'; species: Species }
  | { type: 'spawn'; species: Id; tile: TileIndex; count: number }
  | { type: 'placeHuman'; tile: TileIndex; perpetual: boolean }
  | { type: 'editHuman'; id: Id; patch: Partial<Human> }
  | { type: 'grant'; id: Id; node: string }
  | { type: 'kill'; id: Id }
  | { type: 'editAnimal'; id: Id; patch: Partial<Animal> }
  | { type: 'removeAnimal'; id: Id }
  | { type: 'clearPlants'; tiles: TileIndex[] }
  | { type: 'removeRecord'; id: Id }
  | { type: 'heal'; id: Id }
  | { type: 'setPerpetual'; id: Id; value: boolean }
  | { type: 'disaster'; kind: 'storm'|'drought'|'fire'|'disease'; tile: TileIndex; radius: number };
export type CommandResult = { ok: true } | { ok: false; reason: string };
export type Handlers = { [K in Command['type']]?: (s: SimState, c: Extract<Command, { type: K }>, ctx: Ctx) => CommandResult };

export type ToWorker = { type: 'command'; command: Command } | { type: 'speed'; ticksPerSecond: number }
  | { type: 'new'; seed: number; side: 128|192|256 }
  | { type: 'save' } | { type: 'load'; text: string } | { type: 'inspect'; ref: Ref };
export interface Frame { tick: Tick; world: World; plantCover: Float32Array /* per tile */;
  animals: Uint32Array /* id,tile */; humans: Uint32Array /* id,tile,flags */; news: SimEvent[] }
export type FromWorker = { type: 'frame'; frame: Frame } | { type: 'saved'; text: string }
  | { type: 'result'; result: CommandResult } | { type: 'inspected'; view: InspectView };
export type Ref = { kind: 'tile'|'animal'|'human'; id: number };
export interface InspectView { title: string; rows: [string, string][]; memories: string[] }
```

`tests/fixtures.ts` exports `makeWorld(side = 16)`, `makeHuman(patch?)`, `makeState(patch?)`, `makeCtx(patch?)` and `fixtureTree: TechNode[]` (`sharp-stone` allows `cut`; `speech`; `keep-fire`; `make-fire` needs `fire`) and matching `fixtureActions: ActionDef[]`.

**Tests:** `makeState()` has oxygen 7 and no humans; `npx tsc --noEmit` passes.

### A1: Engine, saving, speed test
**Owns:** `src/core/`, `tools/bench.ts`, `tests/core/`
**Produces:** `createRng(seed: number): Rng`; `step(s, systems: System[], tree: TechNode[], commands: Command[], handlers: Handlers): CommandResult[]`; `serialize(s: SimState): string`; `deserialize(text: string): SimState` (throws `SaveError`).
**Tests:**
- Same seed gives the same first 100 numbers.
- `deserialize(serialize(s))` deep-equals `s`.
- 500 ticks, save, load, 500 ticks equals 1,000 ticks straight.
- `'garbage'` and a wrong version number throw `SaveError`.
- `tools/bench.ts` moves 10,000 stand-in people and reports ticks per second (30 or more).
- With each of them knowing 322 nodes, save and load still work; the bench reports memory and save size.

### A2: World rules and consequences
**Owns:** `src/world/rules/`, `tests/world/rules/`
**Produces:** `environment: System`; `canBreathe(air: Air): boolean`; `canBurn(w: World, t: TileIndex): boolean`; `waterHarm(b: WaterBody): number` (0..1); `growthFactor(w: World, t: TileIndex): number`; `effectiveWarmth(air: Air): number`; `buildResourceIndex(s: SimState): ResourceIndex` (cached per 8×8 block, rebuilt every 30 ticks); `withinReach(ix: ResourceIndex, t: TileIndex, reach: number, tag: ResourceTag): boolean`; `reachOf(h: Human): number` (5; 10 knowing `wheel`, 25 `keel-ship`, 60 `railway`, whole world `jet-engine`); `meetsNeeds(ix: ResourceIndex, h: Human, node: TechNode): boolean`.
**Tests:**
- `canBreathe`: false at oxygen 2, true at 3. `canBurn`: false at 4, true at 5; false on water.
- `growthFactor` is higher at fertility 8 than 2, and 0 at poison 10.
- Fire spreads to a fuel neighbour at oxygen 7 and goes out when oxygen is set to 4.
- With rain 6 a natural fire occurs within 5 years; with rain 0, none.
- `waterHarm` rises with each of salt, poison and acid.
- `effectiveWarmth` is higher at carbon dioxide 9 than 2.
- `withinReach`: `fire` is false with no fuel, false at oxygen 4, true with fuel 1 and oxygen 5; woody plants count as fuel.
- `withinReach`: `ore5` is false at distance 6 with reach 5 and true with reach 10.

**Resource rules** (tags the index computes): `fire` fuel 1+ or woody plants, and oxygen 5; `hotFire` fuel or woody 5+, and oxygen 5; `coal` fuel 7+; `oil` fuel 9+; `stone` hardness 5+; `sharpStone` hardness and edge 6+; `clay` hardness 3 or less beside water; `sand` hardness 3 or less and fertility 2 or less; `soil` fertility 4+; `oreN` ore N+; `freshWater` salt 3 or less and poison 2 or less; `saltWater` salt 6+; `fishWater` nourishment 3+ and acid 3 or less; `river` water with rain 3+; `wood`, `fibre`, `edible` plant value 5+, 5+, 3+; `bigAnimal` size 5+; `tameAnimal` temper 3 or less.
- At rain 10, land beside water floods within a year; at rain 0, `growthFactor` is 0.

### A3: World generation and painting
**Owns:** `src/world/generate/`, `tests/world/generate/`
**Produces:** `generateWorld(seed: number, side: 128|192|256): World`; `worldHandlers: Handlers` (`paint`, `paintWater`, `setAir`, `setWaterBody`, `defineMaterial`).
**Tests:** same seed gives the same world; side 257 throws; values clamp to 0..10; `paint` changes only the listed tiles; `paintWater` with `body: null` restores land.

### A4: Map screen and controls
**Owns:** `index.html`, `src/ui/app.ts`, `src/ui/map.ts`, `src/ui/paint.ts`, `src/ui/controls.ts`, `src/worker/`, `tests/ui/`
**Produces:** a screen that draws the world, paints, edits sliders, sets speed (pause, 1, 7, 30, max), saves and loads; `createHost(deps: { systems: System[]; handlers: Handlers; tree: TechNode[]; describe: (s: SimState, ref: Ref) => InspectView }): WorkerHost`; `handleMessage(host: WorkerHost, msg: ToWorker): FromWorker | null`.
**Consumes:** `serialize`, `deserialize` (A1); `generateWorld` (A3). Stub both in tests.
**Tests:** water, land and fire tiles get different colours; a bad load returns `{type:'result', result:{ok:false}}` and leaves the state unchanged; a Playwright screenshot shows a painted world.

### A5: Tech tree loader and checks
**Owns:** `src/knowledge/tree.ts`, `data/tech/tree.json` (copied from `perpetual-tech-tree.json`), `tests/knowledge/tree.test.ts`
**Produces:** `loadTree(raw: unknown): { tree: TechNode[]; actions: ActionDef[] }` (throws `TreeError`); `reqKey(req: ExposureReq): string`; `ancestors(tree: TechNode[], id: string): string[]` (earliest first).
**Tests:**
- At least 300 nodes, no cycles, every listed `knowledge` id exists.
- Every node has at least one exposure and allows at least one thing.
- Every tag in `needs` is a `ResourceTag`; `make-fire` needs `fire`.
- With every tag present all nodes are reachable; without fuel tags `make-fire` is not.
- Every `did:x` requirement names an instinct or an action given by an earlier node. Every `+x` effect names an instinct or an action in the tree; it does not force a prerequisite.
- No requirement names a material.
- `sharp-stone`, `keep-fire`, `make-fire`, `speech`, `farming`, `pottery`, `writing` and `smelting` have the requirements in the game plan's table.

### A6: Genes and names
**Owns:** `src/humans/genes.ts`, `src/humans/names.ts`, `tests/humans/genes.test.ts`
**Produces:** `randomGenes(rng: Rng): Genes`; `inheritGenes(mother: Genes, father: Genes, rng: Rng): Genes`; `makeName(rng: Rng): string`; `appearanceOf(h: Human): string`.
**Tests:** over 10,000 draws `maxAgeYears` stays in 108..132, traits stay in 0..1 and no two sets are identical; the average child trait is within 0.05 of the parents' average; `appearanceOf` is the same on every call for one person.

### B1: Plants, animals, adaptation
**Owns:** `src/nature/`, `tests/nature/`
**Produces:** `nature: System`; `natureHandlers: Handlers` (`defineSpecies`, `spawn`, `editAnimal`, `removeAnimal`, `clearPlants`).
**Tests:** a grazer with no plants starves; harmful water kills drinkers; a spawn passing 20,000 is refused; offspring tolerances differ from the parent's by at most 0.2; at oxygen 0, animals that need it die within 30 days and nothing throws; animals on poison 8 land lose energy; water at nourishment 8 supports more fish than at 2.

### B2: Human needs and behaviour
**Owns:** `src/humans/behaviour/`, `tests/humans/behaviour/`
**Consumes:** `kill` (B3); `buildResourceIndex`, `meetsNeeds` (A2). Stub them in tests.
**Produces:** `behaviour: System`; `canDo(h: Human, action: string, tree: TechNode[], ix: ResourceIndex): boolean`; `PURPOSES: Record<Purpose, PurposeHandler>`, one behaviour per purpose, used by every action in `ctx.actions`. Each time a person performs an action, `counters['did:' + action]` rises by 1.
**Tests:** every instinct is allowed with empty `known`; `cut` is refused without `sharp-stone` and allowed with it; all 12 purposes have a handler; performing `cut` raises `did:cut`; knowing a `+cut` node makes cutting faster; a thirsty person beside water drinks; a person on a newly watered tile moves to land within 3 tiles or dies; digging at hardness 9 takes longer than at 2; `lightFire` is refused with no fuel within reach even when the node is known, and the knowledge is kept.

### B3: Birth, death, disease, the limit
**Owns:** `src/humans/lifecycle/`, `tests/humans/lifecycle/`
**Consumes:** `inheritGenes`, `makeName` (A6); `onDeath`, `claimSoul`, `releaseSoul`, `inhabit` (B7). Stub all in tests.
**Produces:** `lifecycle: System`; `conceptionFactor(livingPlusUnborn: number): number`; `kill(s: SimState, id: Id, cause: DeathCause, ctx: Ctx): void`.
**Tests:**
- `conceptionFactor`: 8000 → 1, 9000 → 0.5, 10000 → 0.
- At 10,000 no pregnancy starts in 1,000 ticks.
- An ordinary person at maximum age dies of `'age'`; a Perpetual aged 200 does not.
- Daily death chance from age is higher at 90 than at 40.
- At oxygen 2 everyone dies of `'suffocation'` and the system keeps running.
- Health falls on poison 8 land.
- When a mother carrying a soul dies, `releaseSoul` is called.

### B4: Memories
**Owns:** `src/humans/memory/`, `tests/humans/memory/`
**Produces:** `memorySystem: System`; `remember(h: Human, m: Memory): void`; `describeMemory(m: Memory, names: Map<Id, string>): string`.
**Tests:** an ordinary person keeps at most 100, dropping the lowest weight; a Perpetual keeps all of 1,000; a birth event gives the mother a memory; every `EventKind` yields a non-empty sentence.

### B5: Exposure and discovery
**Owns:** `src/knowledge/discovery/`, `src/knowledge/phenomena/index.ts` and `early.ts`, empty `metal.ts`, `middle.ts`, `late.ts`, `tests/knowledge/discovery/`
**Consumes:** `reqKey` (A5); `buildResourceIndex`, `meetsNeeds` (A2).
**Produces:** `discovery: System`; `type Detector = (s: SimState, h: Human) => boolean`; `PHENOMENA: Record<string, Detector>`, covering the Stone and Farming eras.
Check only nodes whose earlier nodes the person already knows, and each person once every 30 ticks with the chance scaled to match.
**Tests:**
- Unmet requirements: no discovery in 10,000 ticks.
- Someone who has seen fire and sparks but has no fuel within reach never discovers `make-fire`; with fuel added, they do.
- Exposures years apart both count.
- Over 200 trials, curiosity 0.9 discovers sooner on average than 0.1.
- A newly defined material with edge 8 and hardness 8 satisfies `sharp-stone`.
- With oxygen 4 nobody discovers `make-fire`.
- `oreChanged` needs a fire on a tile with ore above 0 and fuel at least equal to `meltingHeat`.
- Every phenomenon named in the first two eras has a detector.
- 10,000 people with the full tree stay within 5 ms per tick (the reviewer measures this).

### B6: Teaching, skills, records
**Owns:** `src/knowledge/transfer/`, `tests/knowledge/transfer/`
**Consumes:** `ancestors` (A5); `meetsNeeds` (A2).
**Produces:** `teaching: System`; `teach(teacher: Human, learner: Human, node: string, tree: TechNode[]): boolean`; `grant(h: Human, node: string, tree: TechNode[]): string[]`; `practise(h: Human, node: string): void`.
**Tests:**
- `teach` fails without the earlier nodes.
- `teach` of `make-fire` fails with no fuel within the learner's reach; `grant` still succeeds.
- Without `speech`, only `visible` nodes pass.
- `grant` also adds every missing earlier node.
- Skill rises with practice, fades with disuse and stays in 0..100.
- When the last holder dies with no record, `knowledgeLost` is emitted.
- A record is destroyed by fire and worn by acid water.

### B7: Perpetuals
**Owns:** `src/perpetual/`, `tests/perpetual/`
**Produces:** `perpetual: System`; `onDeath(s: SimState, h: Human): void`; `claimSoul(s: SimState): Id | null`; `releaseSoul(s: SimState, soul: Id): void`; `inhabit(s: SimState, child: Human, soul: Id): void`; `bodyCan(h: Human, node: TechNode, tick: Tick): boolean`; `setPerpetual(s: SimState, id: Id, value: boolean): boolean`.
**Tests:**
- A soul joins an unclaimed pregnancy, otherwise the next one; waiting souls go oldest first.
- A released soul returns to the front.
- The reborn child keeps memories, known nodes, skills and exposures, with new genes.
- `bodyCan` for `speech` (`minAge` 2) is false at age 1 and true at 2.
- `setPerpetual` true creates a soul; false deletes it.

### B8: Inspector, follow, chronicle
**Owns:** `src/ui/inspector.ts`, `src/ui/chronicle.ts`, `tests/ui/inspector.test.ts`
**Consumes:** `describeMemory` (B4).
**Produces:** `describeThing(s: SimState, ref: Ref): InspectView`.
**Tests:** a human's view lists name, age, traits, known nodes and memories; a Perpetual's view lists past lives; an unknown id returns the title `'Gone'`.

### B9: God powers
**Owns:** `src/god/`, `tests/god/`
**Consumes:** `kill` (B3), `grant` (B6), `setPerpetual` (B7), `canBurn` (A2).
**Produces:** `godHandlers: Handlers` (`placeHuman`, `editHuman`, `grant`, `kill`, `heal`, `setPerpetual`, `disaster`, `removeRecord`).
**Tests:** placing a person at 10,000 is refused with a reason; an unknown id is refused; removing Perpetual status deletes the soul; a fire disaster lights only tiles that can burn.

### B10: God tool screens
**Owns:** `src/ui/tools.ts`, `tests/ui/tools.test.ts`
**Produces:** controls for placing people, adding and editing species and materials, editing, gifts, healing, killing and disasters; `commandFromForm(type: Command['type'], values: Record<string, string>): Command` (throws on a missing value).
**Tests:** every `Command['type']` can be built from form values; a missing value throws.

### C1: Join world and nature
**Owns:** `src/sim/`, `tests/integration/nature.test.ts`; may fix joining faults in files of approved assignments.
**Produces:** `SYSTEMS: System[]` in the order environment, nature, behaviour, discovery, teaching, lifecycle, perpetual, memory; `HANDLERS: Handlers`.
**Tests (stage checks 1 and 2):** a painted world reloads unchanged; all starting species survive 200 years; poisoning the water halves water life within a year.

### C2: Join people, knowledge, Perpetuals
**Owns:** as C1, plus `tests/integration/people.test.ts`
**Tests (stage checks 3a, 3b, 4):**
- 30 founders in a kind world survive 300 years on 5 seeds and never pass 10,000.
- With no help, at least 1 of 10 seeds discovers fire; with oxygen 4 or no fuel anywhere, none do.
- Every action in the real tree is locked until its node is known, and serves a purpose with a handler.
- A Perpetual is killed, reborn and uses an old skill once grown.

### D1: One test per world property
**Owns:** `tests/consequences.test.ts`
**Tests:** 16 cases, one per property (7 land, 4 water, 5 air). Each changes only that property and shows a measurable difference within 10 years. A failure goes to the overseer, who sends it to the module's owner.

### D3: Speed tuning
**Owns:** simulation code under `src/` except `rates.ts` and `contracts/`, and `tools/bench.ts`
**Tests:** the bench with 10,000 real people reaches 30 ticks per second; the whole suite still passes.

### D2: Balance runs and tuning
**Owns:** every `rates.ts`, the `dailyChance` values in `data/tech/tree.json`, `tools/balance.ts`
**Tests:** `tools/balance.ts` runs 20 seeds and reports extinctions and the year of fire, farming and writing. Proposed targets for kind worlds: under 20% die out in 500 years, and at least 70% have fire by year 500.

### D4, D5, D6: Later eras in play
**Owns:** one each: D4 `src/knowledge/phenomena/metal.ts` (eras 3–4), D5 `middle.ts` (eras 5–7), D6 `late.ts` (eras 8–10), with their tests
**Consumes:** `Detector` (B5).
**Tests:** every phenomenon named in those eras has a detector; a test run that supplies the exposures reaches every node in them. A fault in the tree data goes to the overseer. A node needing a new purpose reports `NEEDS_CONTRACT_CHANGE`.

---

## 4. Starting it

1. Create a git repository holding this plan and the game plan.
2. Open the overseer session on Sonnet 5.6 at `high`.
3. The overseer runs W0, approves it, then starts Wave 1 as subagents, each with the model, effort and worktree from the table.
4. After each wave it reports: approved, revised, sent to Opus and why, escalated, and what needs you.
