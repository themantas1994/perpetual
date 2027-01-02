package game.perpetual.core.knowledge

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.FakeContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Imitation: at their check, a person may learn what others in their block are seen doing (spec 5.7). */
class ImitationTest {
    /** [many] people in the block at (16, 16) who do nothing, with memory 0.5. Their slots are spread over all 30 turns. */
    private fun SimState.watchers(many: Int, vararg knows: String): IntArray = IntArray(many) {
        soulless(16 + it % 8, 16 + (it / 8) % 8, knows = knows)
    }

    private fun SimState.worker(action: String, vararg knows: String, x: Int = 17, y: Int = 17): Int {
        val slot = soulless(x, y, knows = knows)
        humans.doing[slot] = (Instinct.entries.size + tree.action(action).index).toShort()
        return slot
    }

    private fun SimState.share(slots: IntArray, node: String): Double = slots.count { knows(it, node) }.toDouble() / slots.size

    private fun SimState.turns(ctx: FakeContext, days: Int = 30) = run(TransferSystem(Answers()), ctx, days)

    @Test
    fun `watching a visible node's action teaches it at 0,05 x memory a check, with no speech`() {
        val s = transferState()
        val watchers = s.watchers(3000)
        s.worker("tendFire", "keep-fire")
        s.turns(s.everywhere())
        assertEquals(0.05, s.share(watchers, "keep-fire"), 0.012)
        val learner = watchers.first { s.knows(it, "keep-fire") }
        assertEquals(5, s.skill(learner, "keep-fire"))
        val event = s.events.of(EventKind.LESSON).first { it.actor == s.humans.id[learner] }
        assertEquals(-1, event.other)
        assertEquals("keep-fire", event.tag)
    }

    @Test
    fun `more practitioners teach faster, at most twice as fast`() {
        for ((workers, expected) in listOf(3 to 0.075, 5 to 0.1, 40 to 0.1)) {
            val s = transferState()
            val watchers = s.watchers(3000)
            repeat(workers) { s.worker("tendFire", "keep-fire", x = 16 + it % 8, y = 18) }
            s.turns(s.everywhere())
            assertEquals(expected, s.share(watchers, "keep-fire"), 0.017, "$workers at work")
        }
    }

    @Test
    fun `memory helps`() {
        val s = transferState()
        val watchers = s.watchers(3000)
        for (slot in watchers) s.memory(slot, 1f)
        s.worker("tendFire", "keep-fire")
        s.turns(s.everywhere())
        assertEquals(0.075, s.share(watchers, "keep-fire"), 0.015)
    }

    @Test
    fun `a node that cannot be seen, or that is done in another block, is not learned`() {
        val s = transferState()
        val watchers = s.watchers(600, "gestures")
        // talk is the action of speech, which is not visible
        s.worker("talk", "gestures", "speech")
        s.worker("tendFire", "keep-fire", x = 24, y = 17)
        s.turns(s.everywhere(), days = 300)
        assertTrue(watchers.none { s.knows(it, "speech") || s.knows(it, "keep-fire") })
    }

    @Test
    fun `doing nothing, or by instinct, or away from the world, shows nothing`() {
        val s = transferState()
        val watchers = s.watchers(600)
        val idle = s.soulless(17, 17, knows = arrayOf("keep-fire"))
        val instinct = s.soulless(18, 17, knows = arrayOf("keep-fire"))
        s.humans.doing[instinct] = Instinct.EAT.ordinal.toShort()
        val gone = s.worker("tendFire", "keep-fire")
        s.humans.awayUntil[gone] = 1_000_000
        assertEquals(-1, s.humans.doing[idle].toInt())
        s.turns(s.everywhere(), days = 300)
        assertTrue(watchers.none { s.knows(it, "keep-fire") })
    }

    @Test
    fun `those who lack an earlier node, are too young or lack the resources watch in vain`() {
        val s = transferState()
        val without = s.watchers(200)
        val young = IntArray(200) { s.soulless(16 + it % 8, 20, years = 4, knows = arrayOf("keep-fire")) }
        s.worker("lightFire", "keep-fire", "make-fire")
        s.turns(s.everywhere(), days = 600)
        assertTrue(without.none { s.knows(it, "make-fire") }, "no keep-fire")
        assertTrue(young.none { s.knows(it, "make-fire") }, "too young")

        val dry = transferState()
        val watchers = dry.watchers(200, "keep-fire")
        dry.worker("lightFire", "keep-fire", "make-fire")
        val ctx = dry.everywhere()
        ctx.resources.distances.remove(ResourceTag.FIRE)
        dry.turns(ctx, days = 600)
        assertTrue(watchers.none { dry.knows(it, "make-fire") }, "no fire")
    }

    @Test
    fun `one check teaches one step, not a node and the one after it`() {
        val s = transferState()
        val watchers = s.watchers(3000)
        s.worker("lightFire", "keep-fire", "make-fire")
        s.worker("tendFire", "keep-fire")
        s.turns(s.everywhere())
        assertTrue(watchers.any { s.knows(it, "keep-fire") })
        assertFalse(watchers.any { s.knows(it, "make-fire") })
    }

    @Test
    fun `a node that only betters an action is learned by watching someone who has it`() {
        val s = transferState()
        // metal-tools makes cut and chop better
        val watchers = s.watchers(3000, "keep-fire", "make-fire", "pottery", "smelting", "metal-casting")
        s.worker("cut", "sharp-stone", "metal-tools")
        s.turns(s.everywhere())
        assertTrue(s.tree.node("metal-tools").visible)
        assertEquals(0.05, s.share(watchers, "metal-tools"), 0.012)
        assertEquals(0.05, s.share(watchers, "sharp-stone"), 0.012)
    }
}
