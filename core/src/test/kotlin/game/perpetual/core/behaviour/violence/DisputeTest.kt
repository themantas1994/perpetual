package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Disputes and the fights they become (spec 4.14). */
class DisputeTest {
    private val parts = FakeParts()

    private fun SimState.experience(slot: Int, counter: Counter) = humans.experience[slot * 10 + counter.ordinal].toInt()

    private fun SimState.hunger(slot: Int, value: Float) {
        humans.needs[slot * 5 + Need.HUNGER.ordinal] = value
    }

    /** A settlement of [members] whose first has temper 0.8 and hunger 25. */
    private fun town(members: Int = 40, patch: SimState.() -> Unit = {}): SimState {
        val s = makeState(tree = violenceTree)
        val town = s.addTown()
        town.order = 25f
        s.addMembers(town, members)
        s.trait(0, Trait.TEMPER.ordinal, 0.8f)
        s.hunger(0, 25f)
        s.patch()
        return s
    }

    private fun SimState.run(rng: ScriptRng): ScriptContext {
        val ctx = ScriptContext(this, rng)
        ViolenceSystem(parts).update(this, ctx)
        return ctx
    }

    private val p = 0.02f * 0.8f * 1.5f * 0.8f

    @Test
    fun `a settlement is checked every 10 days, for a twentieth of its members in pairs`() {
        val rng = ScriptRng()
        val s = town()
        for (day in 0..9) {
            s.tick = day
            s.run(rng)
        }
        assertEquals(2, rng.asked.size)
        s.tick = 10
        s.run(rng)
        assertEquals(4, rng.asked.size)

        val small = ScriptRng()
        town(10).run(small)
        assertEquals(listOf(0.5f), small.asked)
    }

    @Test
    fun `the chance of a dispute follows temper, hunger, bond and order`() {
        val rng = ScriptRng()
        parts.bond = 0f
        town().run(rng)
        assertEquals(p, rng.asked[0], 1e-7f)

        parts.bond = 50f
        val friends = ScriptRng()
        town().run(friends)
        assertEquals(p * 0.5f, friends.asked[0], 1e-7f)

        parts.bond = -100f
        val foes = ScriptRng()
        town().run(foes)
        assertEquals(p * 2f, foes.asked[0], 1e-7f)
    }

    @Test
    fun `it is three times as likely between settlements when one lacks food`() {
        /** The first chance asked: the first of 20 and one stranger beside them, with the average hunger of each settlement. */
        fun chance(own: Float, theirs: Float): Float {
            val s = makeState(tree = violenceTree)
            val a = s.addTown()
            val b = s.addTown(901)
            a.order = 25f
            s.addMembers(a, 20)
            val stranger = s.addMembers(b, 1).single()
            s.trait(0, Trait.TEMPER.ordinal, 0.8f)
            s.hunger(0, 25f)
            s.hunger(stranger, theirs)
            // The other 19 make the average of their own settlement, out of the block
            for (slot in 1 until 20) {
                s.hunger(slot, (own * 20 - 25f) / 19)
                s.humans.tile[slot] = 0
            }
            val rng = ScriptRng()
            s.run(rng)
            return rng.asked.first()
        }
        assertEquals(p, chance(own = 59f, theirs = 60f), 1e-7f)
        assertEquals(3 * p, chance(own = 59f, theirs = 61f), 1e-7f)
        assertEquals(3 * p, chance(own = 61f, theirs = 0f), 1e-7f)
    }

    @Test
    fun `a dispute sours the bond and is seen by the block`() {
        val s = town()
        s.humans.tile[5] = 0
        s.run(ScriptRng { it > 0.01f && it < 0.02f })
        val (first, second) = s.humans.id[0] to s.humans.id[1]
        assertTrue(parts.changes.contains(Triple(first, second, -15f)))
        assertEquals(2, s.experience(0, Counter.DISPUTES_SEEN))
        assertEquals(2, s.experience(7, Counter.DISPUTES_SEEN))
        assertEquals(0, s.experience(5, Counter.DISPUTES_SEEN))
        assertEquals(0, s.experience(0, Counter.LAND_DISPUTES))
        assertEquals(0, s.injuries().size, "no fight without the second roll")
    }

    @Test
    fun `a dispute with someone who works a field is a land dispute for both`() {
        val s = town(20)
        s.humans.doing[1] = (Instinct.entries.size + 6).toShort()
        s.run(ScriptRng { it > 0.01f && it < 0.02f })
        assertEquals(1, s.experience(0, Counter.LAND_DISPUTES))
        assertEquals(1, s.experience(1, Counter.LAND_DISPUTES))
        assertEquals(0, s.experience(2, Counter.LAND_DISPUTES))
    }

    /** Yes to the dispute and to the fight of temper 0.8. */
    private val quarrel = ScriptRng { (it > 0.01f && it < 0.02f) || it == 0.8f * 0.3f }

    @Test
    fun `the second roll makes a fight, which the stronger wins`() {
        val s = town(20) {
            trait(0, Trait.STRENGTH.ordinal, 0.4f)
            trait(1, Trait.STRENGTH.ordinal, 0.6f)
        }
        val ctx = s.run(quarrel)
        assertTrue(quarrel.asked.contains(0.8f * 0.3f))
        // 30 x 0.6 / 0.4, and a third of it
        assertEquals(55f, s.humans.health[0], 1e-4f)
        assertEquals(85f, s.humans.health[1], 1e-4f)
        assertEquals(45f, s.humans.harm[DeathCause.VIOLENCE.ordinal], 1e-4f)
        val (first, second) = s.humans.id[0] to s.humans.id[1]
        val events = s.injuries()
        assertEquals(listOf(first to second, second to first), events.map { it.actor to it.other })
        for (event in events) {
            assertEquals("VIOLENCE", event.tag)
            assertEquals(s.humans.tile[0], event.tile)
            assertEquals("Person ${event.actor}", event.actorName)
            assertEquals("Person ${event.other}", event.otherName)
        }
        assertEquals(listOf(s.humans.tile[0] to Phenomenon.VIOLENCE_SEEN.ordinal), (ctx.signs).raised)
        assertEquals(2f / 20, s.settlements[0].violenceRate, 1e-6f)
    }

    @Test
    fun `a far stronger winner takes at most 100`() {
        val s = town(20) {
            trait(0, Trait.STRENGTH.ordinal, 1f)
            trait(1, Trait.STRENGTH.ordinal, 0f)
        }
        s.run(quarrel)
        assertEquals(0f, s.humans.health[1])
        assertEquals(100f - 100f / 3, s.humans.health[0], 1e-3f)
    }

    @Test
    fun `age weakens, but not a Perpetual past 30`() {
        fun healthOfTheOld(soul: Int): Float {
            val s = town(20) {
                trait(0, Trait.STRENGTH.ordinal, 0.5f)
                trait(1, Trait.STRENGTH.ordinal, 0.4f)
                humans.bornTick[0] = tick - 90 * 365
                humans.soul[0] = soul
            }
            s.run(quarrel)
            return s.humans.health[0]
        }
        // At 90 the factor is 0.5, so 0.25 against 0.4 loses 30 x 0.4 / 0.25
        assertEquals(52f, healthOfTheOld(-1), 1e-3f)
        // The same body at 30: 0.5 against 0.4 wins and loses a third of 30 x 0.5 / 0.4
        assertEquals(87.5f, healthOfTheOld(7), 1e-3f)
    }

    @Test
    fun `arms count for those who know them`() {
        parts.arms = 3f
        val s = town(20) { humans.known[1 * 6] = 1L shl 2 }
        s.run(quarrel)
        assertEquals(setOf(1), parts.armsAsked.toSet())
        // Power 0.5 against 0.5 x 4
        assertEquals(0f, s.humans.health[0])
        assertEquals(100f - 100f / 3, s.humans.health[1], 1e-3f)
    }

    @Test
    fun `children and those away neither start nor join`() {
        for (patch in listOf<SimState.() -> Unit>(
            { humans.bornTick[1] = tick - 17 * 365 },
            { humans.awayUntil[1] = tick + 1 },
            { humans.health[1] = 0f },
        )) {
            val s = town(20, patch)
            s.run(ScriptRng { it > 0.01f && it < 0.02f })
            assertTrue(parts.changes.none { it.second == s.humans.id[1] || it.first == s.humans.id[1] })
            parts.changes.clear()
        }
    }

    @Test
    fun `the violence rate fades by a thirtieth a day and each fight adds 2 over the members up to 1`() {
        val s = town(20)
        s.tick = 1
        s.settlements[0].violenceRate = 0.6f
        s.run(ScriptRng())
        assertEquals(0.58f, s.settlements[0].violenceRate, 1e-6f)

        s.tick = 10
        s.settlements[0].violenceRate = 1f
        s.run(quarrel)
        assertEquals(1f, s.settlements[0].violenceRate)
    }

    @Test
    fun `violence falls with order`() {
        fun fights(order: Float): Int {
            val s = makeState(tree = violenceTree)
            val town = s.addTown()
            town.order = order
            s.addMembers(town, 100)
            parts.bond = -100f
            for (slot in 0 until 100) {
                s.trait(slot, Trait.TEMPER.ordinal, 1f)
                s.hunger(slot, 60f)
            }
            val ctx = makeContext(state = s)
            val system = ViolenceSystem(parts)
            var fights = 0
            for (day in 0 until 3_650) {
                s.tick = day
                system.update(s, ctx)
                fights += s.injuries().size / 2
                s.events.clear()
                s.humans.health.fill(100f)
            }
            return fights
        }
        val none = fights(0f)
        val half = fights(50f)
        val full = fights(100f)
        assertTrue(none > half && half > full, "$none, $half, $full")
        // The chance is 0.2 of what it was at 100
        assertTrue(full < none * 0.35f, "$none, $full")
        // The second of a pair is drawn from the block without the first
        assertTrue(parts.changes.isNotEmpty() && parts.changes.none { it.first == it.second })
    }

    @Test
    fun `nobody alone in a block has a dispute`() {
        val s = makeState(tree = violenceTree)
        val town = s.addTown()
        town.order = 0f
        s.makeHuman { slot -> settlement[slot] = town.id }
        val rng = ScriptRng { true }
        s.run(rng)
        assertEquals(0, parts.changes.size)
    }
}
