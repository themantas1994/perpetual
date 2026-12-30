package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.humans.changeBond
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A bond is held by both people with the same strength, through a long run of a crowded village (4.10). */
class TwoWayBondsTest {
    private fun SimState.living(): List<Int> = List(humans.count) { humans.id[it] }

    private fun SimState.checkBonds(tick: Int) {
        for (id in minds.keys) assertTrue(humans.slotOf(id) >= 0, "tick $tick: a mind of $id, who is not alive")
        for ((id, mind) in minds) {
            assertTrue(mind.bonds.size <= 16, "tick $tick: $id has ${mind.bonds.size} bonds")
            assertEquals(mind.bonds.size, mind.bonds.map { it.other }.toSet().size, "tick $tick: $id has a bond twice")
            assertTrue(mind.bonds.count { it.kind == BondKind.PARTNER } <= 1, "tick $tick: $id has two partners")
            for (b in mind.bonds) {
                val back = minds[b.other]?.bonds?.firstOrNull { it.other == id }
                assertNotNull(back, "tick $tick: $id holds a bond to ${b.other} that is not held back")
                assertEquals(b.strength, back!!.strength, "tick $tick: $id and ${b.other} differ in strength")
                val mirror = when (b.kind) {
                    BondKind.PARENT -> BondKind.CHILD
                    BondKind.CHILD -> BondKind.PARENT
                    else -> b.kind
                }
                assertEquals(mirror, back.kind, "tick $tick: $id and ${b.other} differ in kind")
            }
        }
    }

    /** Each pair with a bond, once, with its kind. */
    private fun SimState.pairs(): Map<Pair<Int, Int>, BondKind> = buildMap {
        for ((id, mind) in minds) for (b in mind.bonds) if (id < b.other) put(id to b.other, b.kind)
    }

    @Test
    fun `bonds stay equal on both sides through births, deaths, disputes and dropped bonds`() {
        val state = makeState(side = 16)
        val rng = createRng(11, Stream.BEHAVIOUR)
        for (t in 1..3) state.addSettlement(t)
        repeat(90) { i ->
            state.person(
                sex = if (i % 2 == 0) Sex.F else Sex.M,
                tile = rng.int(state.world.tiles),
                settlement = if (i % 10 == 9) -1 else 1 + i % 3,
                ageYears = 18 + rng.int(20),
            )
        }
        for (a in state.living()) {
            repeat(10) {
                val b = state.living()[rng.int(state.humans.count)]
                if (a != b) changeBond(state, a, b, rng.float() * 70f - 15f)
            }
        }

        var dropped = 0
        var quarrels = 0
        var partnerships = 0
        var diedAtBirth = 0
        fun die(id: Int, tick: Int, cause: String) {
            val slot = state.slot(id)
            state.events += SimEvent(tick, EventKind.DEATH, actor = id, tile = state.humans.tile[slot], tag = cause, actorName = "Old")
            state.humans.remove(slot)
        }
        for (tick in 1..600) {
            state.tick = tick
            val before = state.pairs()
            val dead = HashSet<Int>()

            // Teaching and healing make strong bonds and push weak ones out; disputes and quarrels lower them
            repeat(12) {
                val a = state.living()[rng.int(state.humans.count)]
                val b = state.living()[rng.int(state.humans.count)]
                changeBond(state, a, b, 25f)
            }
            repeat(6) {
                val a = state.living()[rng.int(state.humans.count)]
                val bonds = state.mindOf(a).bonds
                if (bonds.isNotEmpty()) {
                    val partner = bonds.firstOrNull { it.kind == BondKind.PARTNER }
                    val target = if (partner != null && rng.chance(0.3f)) partner else bonds[rng.int(bonds.size)]
                    changeBond(state, a, target.other, -30f)
                }
            }

            if (tick % 3 == 0) {
                val mother = state.living()[rng.int(state.humans.count)]
                val father = state.living()[rng.int(state.humans.count)]
                val child = state.person(
                    sex = if (rng.chance(0.5f)) Sex.F else Sex.M,
                    tile = state.humans.tile[state.slot(mother)],
                    settlement = state.humans.settlement[state.slot(mother)],
                    ageYears = 0,
                )
                state.humans.mother[state.slot(child)] = mother
                state.humans.father[state.slot(child)] = if (father == mother) -1 else father
                state.mindOf(child)
                state.events += SimEvent(tick, EventKind.BIRTH, actor = child, other = mother, actorName = "New")
                if (tick % 9 == 0) {
                    dead += child
                    diedAtBirth++
                    die(child, tick, "CHILDBIRTH")
                }
                if (tick % 15 == 0) {
                    dead += mother
                    die(mother, tick, "CHILDBIRTH")
                }
            }
            // Adults die less often than new ones come of age would make up, so some older people stay for partnerships
            if (tick % 6 == 0) {
                val victim = state.living()[rng.int(state.humans.count)]
                dead += victim
                die(victim, tick, "ACCIDENT")
            }

            state.runMemory(tick)

            partnerships += state.events.count { it.kind == EventKind.PARTNERED }
            state.events.clear()
            state.checkBonds(tick)
            val after = state.pairs()
            for ((pair, kind) in before) {
                if (pair.first in dead || pair.second in dead) continue
                val now = after[pair]
                if (now == null) {
                    dropped++
                } else if (kind == BondKind.PARTNER && now == BondKind.FRIEND) {
                    quarrels++
                }
            }
        }

        // The run did what it set out to try
        assertTrue(dropped > 100, "only $dropped bonds dropped")
        assertTrue(partnerships > 10, "only $partnerships partnerships")
        assertTrue(quarrels > 0, "no quarrel ended a partnership")
        assertTrue(diedAtBirth > 10)
    }
}
