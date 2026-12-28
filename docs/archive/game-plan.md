> **Archived.** This is the approved design; the specification in docs/spec now gives the exact rules.

# Perpetual (working title): game plan

## 1. What it is and why

A god-simulation. You make a world, fill it with life and people, then either watch or change anything you like. There is no winning or losing. The point is to see what kind of civilization grows out of the world you made, and to follow the Perpetuals as they carry memory through history.

## 2. Goals and limits

**Goals**
- Everything in the world can be inspected and altered, at any time.
- Every change to land, water or air has a consequence.
- Every human is unique.
- Nothing a human does beyond animal ability happens without the knowledge for it.

**Not in this game**
- No multiplayer, 3D graphics, or realistic chemistry.
- No AI-written dialogue. Memories read as short sentences built from recorded events.
- No win conditions or quests.

**What would make it fail**
- History feels scripted: technology arriving on a timer rather than from what people saw and did.
- People feel interchangeable.
- A change to the world has no visible effect.

**Hard limits**
- Never more than 10,000 living humans.
- Maximum age is between 108 and 132 years, set individually.

## 3. The world

A 2D top-down grid, at most 256 by 256 tiles (smaller sizes are also offered). Make it randomly from a seed, or paint it. You can keep painting while it runs.

### Makeup and consequences

Each property is a slider from 0 to 10. The rule for the whole game: **a property that affects nothing does not get added.**

| Where | Property | What changing it does |
|---|---|---|
| Land (per material) | Hardness | Which tools and buildings it can make; how hard it is to dig |
| | Edge (breaks sharp) | Whether cutting tools are possible |
| | Fertility | Plant growth, so food for everything |
| | Poison | Sickens plants, animals and people living on it |
| | Fuel | Whether it burns, and how long |
| | Ore (and melting heat) | Which metals can be worked, and how hard that is |
| Water (per body of water) | Salt | Too much and it can't be drunk or used on crops |
| | Poison | Illness and death for drinkers and water life |
| | Acid | Kills water life, wears down stone and metal |
| | Nourishment | How much fish and water plants it supports |
| Air (whole world) | Oxygen | Breathing and fire |
| | Carbon dioxide | Plant growth; high levels trap heat |
| | Poison | Lung disease and death |
| | Warmth | Freezing, drought, which species survive where |
| | Rain | Rivers, floods, deserts, natural fires from storms |

Fire needs more oxygen than breathing does. There is a range where people live but can never make fire, which closes off much of the tech tree.

You can create your own land materials by naming them and setting their properties. Changes ripple: salty water kills plants, grazers starve, hunters move or die.

## 4. Life

- **Plants** are tracked as how much of each species grows on a tile, not one by one.
- **Animals** are individuals (at most 20,000) that eat, breed, flee, hunt and die.
- **Species** can be designed or edited: what they eat, size, temperament, and what conditions they tolerate. Plants also have how woody, fibrous and edible they are, which decides what people can make from them.
- **Adaptation:** children inherit tolerances with small random changes. Slow change in the world can be survived; sudden change kills.

## 5. Humans

### What makes each one unique
Name, sex, parents, appearance, inherited traits (strength, endurance, dexterity, curiosity, memory, sociability, temper, fertility, maximum age, tolerances), relationships, memories, known technologies and skill levels.

### Starting ability
A new human can do what a typical mammal can: eat, drink, sleep, move, shelter in natural places, flee, fight with the body, mate, care for young, call out, and imitate. No tools, fire, building or language.

### Memories
Notable events only (births, deaths, first sights, injuries, discoveries, journeys, lessons), each with who, where, when and how it felt. Ordinary people forget minor ones over time.

### Death
Hunger, thirst, cold, heat, poison, suffocation, disease, accident, violence, childbirth, or age. Frailty rises with age, so without medicine few come near their maximum.

### The 10,000 limit
A smaller world alone cannot guarantee the limit, because farming and other technology let the same land feed far more people. So there are two controls:
1. Food and space naturally slow growth.
2. A hard cap: births taper from 8,000, and new pregnancies stop when living people plus unborn children reach 10,000. You cannot place people past it either.

## 6. Knowledge and the tech tree

**The rule:** every human action is either an animal instinct (the list above) or locked behind a tech node. There is no third kind.

A node lists:
- **Knowledge needed:** earlier nodes.
- **Exposure needed:** things the person must have seen, handled or done. Materials are described by their properties, never by name.
- **What it allows:** new actions or better results.

Exposures are remembered for life, so they can happen years apart.

### Resources within reach
Remembering is not enough. A node that works with something from the world also lists what must be **present**: fuel and enough oxygen, a grade of ore, water, a kind of plant or animal. Someone who once saw fire cannot learn to make it where there is no fuel.

- The resources are needed to discover the node, to be taught it, and to use it.
- Knowledge already learned is kept when resources run out, but cannot be used or taught until they return.
- A gift from you is the exception: the person knows it at once, but still cannot use it without the resources.
- Reach is 5 tiles on foot, 10 with wheels, 25 with ships, 60 with railways and the whole world with jets.

| Example node | Knowledge needed | Exposure needed | Allows |
|---|---|---|---|
| Sharp stone | none | Handled something with high edge and hardness | Cutting, butchering |
| Keeping fire | none | Seen natural fire, near fuel | Warmth, light |
| Making fire | Keeping fire, sharp stone | Seen sparks or heat from friction | Fire anywhere with enough oxygen |
| Speech | Gestures | Lived in a group for years | Teaching things that can't be shown |
| Farming | Sharp stone | Seen seeds sprout where dropped, on fertile land | Fields |
| Writing | Speech, counting | Kept stores or debts that needed tracking | Records that outlive people |
| Smelting | Pottery, making fire | Seen ore change in a hot fire | Metal |

### Three ways to get a node
1. **Discover it.** Once all requirements are met, there is a small daily chance, higher with curiosity, need and time spent on related things.
2. **Learn it from someone.** The learner needs the earlier nodes first, so teachers start with basics. Before speech, only visible skills pass, by imitation.
3. **Receive it from you.** You grant any node to anyone; missing earlier nodes come with it.

### Skill
Knowing is not being good at it. Each known node has a skill level that rises with practice and fades a little with disuse.

### Losing knowledge
If the last person who knows something dies and nothing records it, it is gone. Written records are objects in the world that can burn, flood or be buried.

### Size of the tree
At least 300 nodes. The current tree (`perpetual-tech-tree.md`) has 322 in ten eras, from gestures to interstellar probes. It is kept as editable data and can grow without limit, but it only contains what someone has written into it.

Each new action serves one of twelve purposes: food, water, warmth, shelter, health, safety, travel, making, records, teaching, study or power. The game gives each purpose its behaviour, so a later action is mostly a stronger or different way to serve a purpose, not a separate feature of its own.

## 7. Perpetuals

- Never die of old age.
- When killed, the soul passes to an unborn child, or to the next one conceived. If none is coming, it waits. A waiting soul takes the next pregnancy first.
- The new body has new parents and new inherited traits. It keeps every recorded memory, all known nodes and skill levels.
- It must grow before using them: speaking around age 2, skills needing strength or fine hands later.
- Their memories never fade.
- They count toward the 10,000.
- You can make anyone a Perpetual, or take it away.

Ordinary humans have no reincarnation: when they die, their memories are gone apart from what they passed on.

## 8. What you do as god

- **Watch:** pause; run at 1 day, 7 days or 30 days per second, or as fast as possible.
- **Inspect:** click any tile, plant, animal or person to see everything about it.
- **Alter:** change anything you can inspect.
- **Create:** paint land and water, add species, place people or Perpetuals.
- **Intervene:** storms, drought, fire, disease, healing, death, gifts of knowledge.
- **Follow:** pin a person or Perpetual, and read a world chronicle of firsts, disasters and losses.

## 9. How it gets built

### Approaches considered

| Approach | For | Against |
|---|---|---|
| **A. Browser game (TypeScript, 2D canvas)** | No install; quick to build and change; simulation can be tested without graphics | Less speed headroom |
| B. Godot engine | Good 2D tools, desktop app | Simulating 10,000 detailed people would likely need a second, faster language |
| C. Rust simulation with a web interface | Fastest | Slowest to build and change |

**Chosen: A** (the builder's recommendation, not yet confirmed by you). The simulation runs separately from the screen, so slow parts can be rewritten in a faster language later.

### Speed target
With 10,000 people, at least 30 game days per second on an ordinary laptop (a century in about 20 minutes). This is a target to test in stage 1, not a measured result.

### Build order

| Stage | You get | Done when |
|---|---|---|
| 1. World | Random and painted worlds, material, water and air controls, save and load | You can paint a world and reload it unchanged; a stand-in test of 10,000 moving people meets the speed target |
| 2. Nature | Plants, animals, adaptation | An ecosystem lasts 200 years untouched; poisoning its water visibly damages it |
| 3a. People | Unique humans, needs, memories, birth, death, the cap | A founding group survives for generations in a kind world and never passes 10,000 |
| 3b. Knowledge | Tech tree, discovery, teaching, skills, records | With no help, some groups discover fire and others don't, depending on their world |
| 4. Perpetuals | Rebirth and life-history view | A Perpetual is killed, reborn and uses an old skill once grown |
| 5. Later eras | Metals through to space | Every node is reachable in a test run |

### Risks
- **Speed at 10,000 people.** Tested first, in stage 1. If it fails, lower the speed target or move the heavy parts to Rust.
- **Balance.** People may die out or never discover anything. Run many seeded worlds without graphics and tune from the results.
- **Tree size.** Every node needs requirements and an effect. Grow it one era at a time.

## 10. Left to the builder
Screen layout and art, exact formulas and rates, save format, random-world generation method, and changes to the tech tree found in testing.
