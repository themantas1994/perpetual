package game.perpetual.core.knowledge

import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Practice and disuse (spec 5.8). Skills are whole numbers from 0 to 100, and fractions even out over the days. */
class SkillTest {
    private fun SimState.people(many: Int, memory: Float = 0.5f): IntArray = IntArray(many) {
        soulless(it % 32, it / 32, knows = arrayOf("keep-fire")).also { slot -> memory(slot, memory) }
    }

    private fun SimState.mean(slots: IntArray): Double = slots.sumOf { skill(it, "keep-fire") }.toDouble() / slots.size

    @Test
    fun `a day of practice adds 0,5 x what is left to learn x memory`() {
        val s = transferState()
        val slots = s.people(400, memory = 0.75f)
        for (slot in slots) s.setSkill(slot, "keep-fire", 20)
        s.tick = 70
        for (slot in slots) practise(s, slot, s.node("keep-fire"), 1f)
        // 0.5 x 0.8 x 1.25
        assertEquals(20.5, s.mean(slots), 0.08)
        assertEquals(2.toShort(), s.humans.lastUsed[slots[0] * s.tree.nodes.size + s.node("keep-fire")])
    }

    @Test
    fun `half a day adds half, and small gains add up over the days`() {
        val s = transferState()
        val slots = s.people(100)
        for (slot in slots) s.setSkill(slot, "keep-fire", 90)
        repeat(100) {
            for (slot in slots) practise(s, slot, s.node("keep-fire"), 0.5f)
            s.tick++
        }
        // Each day a quarter of what is left, over 100: 100 - 10 x 0.9975^100 = 92.2
        assertEquals(92.2, s.mean(slots), 0.4)
    }

    @Test
    fun `practice never passes 100, and what is not known is not practised`() {
        val s = transferState()
        val slot = s.soulless(knows = arrayOf("keep-fire"))
        s.memory(slot, 1f)
        s.setSkill(slot, "keep-fire", 99)
        repeat(3000) {
            practise(s, slot, s.node("keep-fire"), 5f)
            assertTrue(s.skill(slot, "keep-fire") in 99..100)
            s.tick++
        }
        assertEquals(100, s.skill(slot, "keep-fire"))
        practise(s, slot, s.node("make-fire"), 1f)
        assertEquals(0, s.skill(slot, "make-fire"))
        practise(s, slot, -1, 1f)
        practise(s, slot, s.tree.nodes.size, 1f)
        practise(s, -1, s.node("keep-fire"), 1f)
        practise(s, slot, s.node("keep-fire"), -5f)
        assertEquals(100, s.skill(slot, "keep-fire"))
    }

    @Test
    fun `a skill unused for a year fades by 0,3 x (1,5 - memory) a check, never below 5`() {
        val s = transferState()
        val system = TransferSystem(Answers())
        val slots = s.people(64)
        for (slot in slots) s.setSkill(slot, "keep-fire", 50)
        s.tick = 600
        s.run(system, makeContext(1, s), days = 3000)
        // 100 checks at 0.3 each
        assertEquals(20.0, s.mean(slots), 2.0)
        s.run(system, makeContext(2, s), days = 6000)
        for (slot in slots) assertEquals(5, s.skill(slot, "keep-fire"))
    }

    @Test
    fun `a skill used within the year keeps, and one below 5 is not raised`() {
        val s = transferState()
        val system = TransferSystem(Answers())
        val slots = s.people(64, memory = 0f)
        for (slot in slots) s.setSkill(slot, "keep-fire", 50)
        s.tick = 3000
        for (slot in slots) s.humans.lastUsed[slot * s.tree.nodes.size + s.node("keep-fire")] = 100
        val low = s.soulless(1, 20, knows = arrayOf("keep-fire"))
        s.setSkill(low, "keep-fire", 3)
        s.run(system, makeContext(1, s), days = 360)
        for (slot in slots) assertEquals(50, s.skill(slot, "keep-fire"))
        assertEquals(3, s.skill(low, "keep-fire"))
        s.run(system, makeContext(1, s), days = 300)
        assertTrue(s.mean(slots) < 49.0)
        assertEquals(3, s.skill(low, "keep-fire"))
    }

    @Test
    fun `a Perpetual's skills never fade`() {
        val s = transferState()
        val slot = s.soulless(knows = arrayOf("keep-fire"))
        s.humans.soul[slot] = 7
        s.setSkill(slot, "keep-fire", 70)
        s.tick = 30_000
        s.run(TransferSystem(Answers()), makeContext(1, s), days = 3000)
        assertEquals(70, s.skill(slot, "keep-fire"))
    }

    @Test
    fun `skills stay from 0 to 100 whatever happens`() {
        val s = transferState()
        val system = TransferSystem(Answers())
        val ctx = s.everywhere()
        val slots = IntArray(40) { s.soulless(16 + it % 4, 16 + it % 3) }
        val rng = game.perpetual.core.engine.createRng(5, game.perpetual.core.contracts.Stream.GOD)
        val nodes = s.tree.nodes.size
        for (day in 0 until 1500) {
            for (slot in slots) {
                val node = rng.int(40)
                when (rng.int(5)) {
                    0 -> grant(s, s.humans.id[slot], node, ctx)
                    1 -> forget(s, s.humans.id[slot], node)
                    2 -> learn(s, slot, node, ctx, Answers())
                    3 -> teach(s, slot, slots[rng.int(slots.size)], node, ctx, Answers())
                    else -> practise(s, slot, node, rng.float() * 40)
                }
            }
            s.events.clear()
            system.update(s, ctx)
            s.tick += 1 + rng.int(40)
            for (slot in slots) {
                for (n in 0 until nodes) {
                    val skill = s.humans.skill[slot * nodes + n].toInt()
                    check(skill in 0..100) { "skill $skill" }
                    check(knowsNode(s.humans, slot, n) || skill == 0) { "skill $skill without the node" }
                }
            }
        }
    }
}
