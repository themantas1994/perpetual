# 7. Perpetuals

Owner package: `core.perpetual`. Tunables: `PerpetualRates`.

## 7.1 Rules
1. A Perpetual never dies of old age. The body ages normally to 30, then stays 30 in strength and looks. A woman stays able to bear children.
2. Everything else can kill them.
3. A Perpetual has a **soul**: its own id, name of the first life, memories, node skills, exposures, counters, languages, past lives, and the tick it began waiting (or none).
4. While alive, the body holds the live data. On death, it is copied to the soul in one step, before the body is removed.
5. On rebirth the child gets: new parents, new sex, new genes, new name and look; and the soul's memories, nodes, skills, exposures, counters and languages.
6. Perpetual memories never fade and are not limited.
7. Perpetuals count towards the 10,000. A waiting soul does not; the pregnancy that carries it already does.
8. Ordinary people have no soul. When they die, their memories are gone.

## 7.2 The soul queue
Waiting souls stand in a queue, oldest first.
- **On death:** if there is a pregnancy without a soul, the soul enters one now, chosen at random among those with more than 30 days left. If there is none, it joins the back of the queue.
- **On conception:** the soul at the front takes the new pregnancy.
- With twins, each child can carry one soul.

A pregnancy can hold one soul per child. If the pregnancy ends without a living child, its soul goes to the **front** of the queue, keeping its original waiting tick: a soul keeps the tick it began waiting while it is in a womb, and loses it only when the child is born. A soul that enters a pregnancy straight from death gets the tick of the death. A newborn that dies counts as a death (the soul is claimed again).

## 7.3 Growing into old skills
| Age | What returns |
|---|---|
| 0 | Memories exist but cannot be acted on |
| 2 | Nodes with `minAge` 2: gestures, speech. The child can teach what it can say |
| 6 | Nodes with `minAge` 6, at the body factor (4.7) |
| 12 | Nodes with `minAge` 12 |
| 18 | Full strength |

`bodyCan(human, node, tick) = ageYears ≥ node.minAge`. Output uses the body factor. Skills keep their stored level, so an old smith reborn is skilled but weak at 6. Resources must still be within reach.
Teaching from age 2 uses the usual rules; listeners' understanding applies.

## 7.4 Behaviour
Bonds are part of a person's memories: on rebirth, bonds to people still alive return at half strength and are marked `FRIEND`. They may not partner with someone who was their parent, child or sibling in the present life; past lives do not count.
A Perpetual aged 12+ who dreams of an old home (highest positive memory place) gets travel utility +20 towards it if within 40 tiles.
Others do not know who is a Perpetual. There is no worship system.

## 7.5 Edge cases
| Case | Result |
|---|---|
| Mother dies while carrying a soul | Soul goes to the front of the queue, unless the child survives (4.11) |
| All humans are dead | Souls wait for ever. The game says "N souls are waiting". Placing two fertile adults can end the wait |
| Population is at 10,000 | No new pregnancies, so souls wait until births restart |
| Nobody fertile | Souls wait |
| Perpetual killed while pregnant | Her own soul and the child's soul are handled separately; the child's goes to the front |
| Perpetual dies as an unborn or newborn | Counts as one more past life only if it was born |
| A soul's language is extinct | It still speaks it; it learns the new one in 5 years like anyone |
| Node removed from a later tree version | Dropped on load, listed in the load report |
| Player removes Perpetual status from a living person | Soul deleted. The person keeps their nodes and memories. If over their maximum age, they get a new maximum of current age + 1 day to 5 years, capped at 132; if over 132, they die of age that day. The game warns first |
| Player removes a waiting soul | Asked to confirm; the soul, and any knowledge only it held, is lost |
| Player gives Perpetual status to an ordinary person | New soul with their current mind |
| Player places a Perpetual | Adult aged 20 with a new soul |
| Two Perpetuals have a child | An ordinary child, unless a soul is waiting |
| Perpetual off-world (HABITAT, SPACE) dies | Same rules; reborn on the ground |
| Oxygen set to 0 | All die; souls wait |
| Save made while a soul waits | Queue order and waiting ticks are saved exactly |

## 7.6 Life history view
Lists each life: name, years, place, cause of death, notable memories, and nodes learned in that life. Those nodes come from the DISCOVERY, LESSON and GIFT memories between the two ticks of that life.
