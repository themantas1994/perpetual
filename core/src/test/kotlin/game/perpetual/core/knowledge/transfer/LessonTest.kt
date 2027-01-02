package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.humans.bondBetween
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** `teach`, `learn` and `nextLesson` (spec 5.7, 4.16). */
class LessonTest {
    private val parts = Answers()

    /** Makes the teacher at work with [action], which gives the tier of the lesson. */
    private fun SimState.doing(slot: Int, action: String) {
        humans.action[slot] = tree.action(action).index.toShort()
    }

    /** Teaches the same node [trials] times to a pupil who forgets it again, and counts the lessons that took. */
    private fun successes(s: SimState, teacher: Int, pupil: Int, node: String, trials: Int = 4000, seed: Long = 1): Int {
        val ctx = s.everywhere(makeContext(seed, s))
        var taken = 0
        repeat(trials) {
            if (teach(s, teacher, pupil, s.node(node), ctx, parts)) {
                taken++
                forget(s, s.humans.id[pupil], s.node(node))
            }
            s.events.clear()
        }
        return taken
    }

    @Test
    fun `a lesson gives the node at skill 5, an event, a closer bond and a pupil taught`() {
        val s = transferState()
        val teacher = s.soulless(knows = arrayOf("keep-fire"))
        s.setSkill(teacher, "keep-fire", 100)
        s.doing(teacher, "lecture")
        val pupil = s.soulless(17, 16)
        val tongue = s.language()
        s.speaks(teacher, tongue)
        s.speaks(pupil, tongue)
        s.tick = 900
        val ctx = s.everywhere()
        var lessons = 0
        while (!teach(s, teacher, pupil, s.node("keep-fire"), ctx, parts)) check(++lessons < 500)

        assertTrue(s.knows(pupil, "keep-fire"))
        assertEquals(5, s.skill(pupil, "keep-fire"))
        assertEquals(30.toShort(), s.humans.lastUsed[pupil * s.tree.nodes.size + s.node("keep-fire")])
        val event = s.events.single()
        assertEquals(EventKind.LESSON, event.kind)
        assertEquals(s.humans.id[pupil], event.actor)
        assertEquals(s.humans.id[teacher], event.other)
        assertEquals("keep-fire", event.tag)
        assertEquals(s.humans.tile[pupil], event.tile)
        assertEquals(s.humans.name[pupil], event.actorName)
        assertEquals(s.humans.name[teacher], event.otherName)
        assertFalse(event.keep)
        assertEquals(5f, bondBetween(s, s.humans.id[teacher], s.humans.id[pupil]))
        assertEquals(1, s.humans.experience[teacher * Counter.entries.size + Counter.PUPILS_TAUGHT.ordinal].toInt())
        assertEquals(900, s.firstKnown[s.node("keep-fire")])
        assertEquals(1, s.nodeState[s.node("keep-fire")].toInt())
        // A node that they have is not taught again
        assertFalse(teach(s, teacher, pupil, s.node("keep-fire"), ctx, parts))
    }

    @Test
    fun `the chance of a lesson is 0,05 x tier x skill x memory x understanding`() {
        val s = transferState()
        val teacher = s.soulless(knows = arrayOf("keep-fire"))
        val pupil = s.soulless(17, 16)
        val tongue = s.language()
        s.speaks(teacher, tongue)
        s.speaks(pupil, tongue)
        s.setSkill(teacher, "keep-fire", 80)
        s.memory(pupil, 0.5f)
        s.doing(teacher, "lecture") // tier 4: TIER 3
        // 0.05 x 3 x (0.5 + 0.8) x (0.5 + 0.5) = 0.195
        assertEquals(0.195, successes(s, teacher, pupil, "keep-fire") / 4000.0, 0.025)
        // Tier 0, skill 20, memory 1: 0.05 x 1 x 0.7 x 1.5 = 0.0525
        s.doing(teacher, "talk")
        s.setSkill(teacher, "keep-fire", 20)
        s.memory(pupil, 1f)
        assertEquals(0.0525, successes(s, teacher, pupil, "keep-fire") / 4000.0, 0.012)
    }

    @Test
    fun `understanding is the best over the languages that both speak, 0,2 without a root`() {
        val s = transferState()
        s.tick = 400 * 365
        val root = s.language()
        val other = s.language()
        // Two daughters that parted 400 and 200 years ago: apart since the earlier
        val early = s.language(root, split = 0)
        val late = s.language(root, split = 200 * 365)
        val teacher = s.soulless(knows = arrayOf("keep-fire"))
        val pupil = s.soulless(17, 16)
        s.setSkill(teacher, "keep-fire", 100)
        s.memory(pupil, 1f)
        s.doing(teacher, "lecture")
        val base = 0.05 * 3 * 1.5 * 1.5

        fun rate(teacherSpeaks: IntArray, pupilSpeaks: IntArray): Double {
            s.speaks(teacher, *teacherSpeaks)
            s.speaks(pupil, *pupilSpeaks)
            return successes(s, teacher, pupil, "keep-fire") / 4000.0 / base
        }

        assertEquals(1.0, rate(intArrayOf(root), intArrayOf(root)), 0.07)
        // The root and its daughter, apart for 200 years: 1 - 200/800
        assertEquals(0.75, rate(intArrayOf(root), intArrayOf(late)), 0.07)
        assertEquals(0.5, rate(intArrayOf(early), intArrayOf(late)), 0.07)
        assertEquals(0.2, rate(intArrayOf(root), intArrayOf(other)), 0.05)
        assertEquals(0.2, rate(intArrayOf(), intArrayOf(root)), 0.05)
        assertEquals(0.2, rate(intArrayOf(), intArrayOf()), 0.05)
        // The best pair counts
        assertEquals(1.0, rate(intArrayOf(other, late), intArrayOf(early, late)), 0.07)
    }

    @Test
    fun `a language older than 640 years apart is still understood at 0,2`() {
        val s = transferState()
        s.tick = 2000 * 365
        val root = s.language()
        val far = s.language(root, split = 0)
        assertEquals(0.2f, understanding(s, intArrayOf(root), intArrayOf(far)))
    }

    @Test
    fun `without speech in both only visible nodes are taught`() {
        val s = transferState()
        val ctx = s.everywhere()
        // pottery is visible, counting is not
        val teacher = s.soulless(knows = arrayOf("gestures", "speech", "counting", "keep-fire", "make-fire", "cooking"))
        val mute = s.soulless(17, 16, knows = arrayOf("gestures", "keep-fire"))
        val speaker = s.soulless(18, 16, knows = arrayOf("gestures", "speech", "keep-fire", "make-fire", "cooking"))
        val muteTeacher = s.soulless(19, 16, knows = arrayOf("gestures", "counting"))
        for (slot in 0 until s.humans.count) s.memory(slot, 1f)
        for (slot in intArrayOf(teacher, muteTeacher)) {
            s.doing(slot, "lecture")
            s.setSkill(slot, "counting", 100)
        }

        for (learner in intArrayOf(mute)) {
            val node = nextLesson(s, teacher, learner, ctx, parts)
            assertTrue(node >= 0 && s.tree.nodes[node].visible, "got $node")
            repeat(300) { assertFalse(teach(s, teacher, learner, s.node("counting"), ctx, parts)) }
            assertFalse(learn(s, learner, s.node("counting"), ctx, parts))
        }
        // Speech in the pupil alone is not enough
        assertEquals(-1, nextLesson(s, muteTeacher, speaker, ctx, parts))
        repeat(300) { assertFalse(teach(s, muteTeacher, speaker, s.node("counting"), ctx, parts)) }
        // Both speak
        assertEquals(s.node("counting"), nextLesson(s, teacher, speaker, ctx, parts))
        assertTrue((0 until 300).any { teach(s, teacher, speaker, s.node("counting"), ctx, parts) })
        // Speech itself cannot be taught, as it is not visible
        assertFalse(s.tree.node("speech").visible)
        repeat(300) { assertFalse(teach(s, teacher, mute, s.node("speech"), ctx, parts)) }
    }

    @Test
    fun `signs teach what can be seen only`() {
        val s = transferState()
        val ctx = s.everywhere()
        val teacher = s.soulless(knows = arrayOf("gestures", "speech", "counting"))
        val pupil = s.soulless(17, 16, knows = arrayOf("gestures", "speech"))
        s.setSkill(teacher, "counting", 100)
        s.memory(pupil, 1f)
        s.doing(teacher, "signal")
        assertEquals(-1, nextLesson(s, teacher, pupil, ctx, parts))
        repeat(600) { assertFalse(teach(s, teacher, pupil, s.node("counting"), ctx, parts)) }
        s.doing(teacher, "talk")
        assertEquals(s.node("counting"), nextLesson(s, teacher, pupil, ctx, parts))
    }

    @Test
    fun `the next lesson is the earliest node that the pupil could learn now`() {
        val s = transferState()
        val ctx = s.everywhere()
        // woodworking (Farming) needs stone-axe, which needs more; the pupil has none of them
        val teacher = s.soulless(
            knows = arrayOf("sharp-stone", "knots", "cordage", "stone-axe", "woodworking"),
        )
        val pupil = s.soulless(17, 16)
        val taught = ArrayList<String>()
        while (true) {
            val node = nextLesson(s, teacher, pupil, ctx, parts)
            if (node < 0) break
            val n = s.tree.nodes[node]
            assertTrue(n.knowledge.all { knowsNode(s.humans, pupil, it) }, "${n.id} before its earlier nodes")
            taught += n.id
            s.teach(pupil, n.id)
        }
        assertEquals(listOf("sharp-stone", "knots", "cordage", "stone-axe", "woodworking").sorted(), taught.sorted())
        assertEquals("woodworking", taught.last())
        val eras = taught.map { s.tree.node(it).era }
        assertEquals(eras.sorted(), eras)
    }

    @Test
    fun `a lesson waits for age and for resources within reach`() {
        val s = transferState()
        val ctx = s.everywhere()
        // keep-fire is for 6 and needs fire; gestures for 2 and needs nothing
        val teacher = s.soulless(knows = arrayOf("gestures", "keep-fire"))
        val child = s.soulless(17, 16, years = 3)
        assertEquals(s.node("gestures"), nextLesson(s, teacher, child, ctx, parts))
        assertFalse(learn(s, child, s.node("keep-fire"), ctx, parts))
        val infant = s.soulless(18, 16, years = 1)
        assertEquals(-1, nextLesson(s, teacher, infant, ctx, parts))

        ctx.resources.distances.remove(ResourceTag.FIRE)
        val grown = s.soulless(19, 16, knows = arrayOf("gestures"))
        assertEquals(-1, nextLesson(s, teacher, grown, ctx, parts))
        repeat(300) { assertFalse(teach(s, teacher, grown, s.node("keep-fire"), ctx, parts)) }
        assertFalse(learn(s, grown, s.node("keep-fire"), ctx, parts))
        // Near home counts as well as here
        val town = s.town(19, 16)
        s.humans.settlement[grown] = town.id
        ctx.resources.distances[ResourceTag.FIRE] = 5
        assertTrue(learn(s, grown, s.node("keep-fire"), ctx, parts))
    }

    @Test
    fun `learning without a teacher gives skill 5 once, if the earlier nodes are there`() {
        val s = transferState()
        val ctx = s.everywhere()
        val pupil = s.soulless()
        assertFalse(learn(s, pupil, s.node("make-fire"), ctx, parts))
        assertTrue(learn(s, pupil, s.node("keep-fire"), ctx, parts))
        assertEquals(5, s.skill(pupil, "keep-fire"))
        val event = s.events.single()
        assertEquals(EventKind.LESSON, event.kind)
        assertEquals(-1, event.other)
        assertEquals("keep-fire", event.tag)
        assertFalse(learn(s, pupil, s.node("keep-fire"), ctx, parts))
        assertTrue(learn(s, pupil, s.node("make-fire"), ctx, parts))
        // Nothing for the dead, or a node that there is not
        val dead = s.soulless(17, 16)
        s.humans.health[dead] = 0f
        assertFalse(learn(s, dead, s.node("keep-fire"), ctx, parts))
        assertFalse(learn(s, pupil, -1, ctx, parts))
        assertFalse(learn(s, pupil, s.tree.nodes.size, ctx, parts))
        assertFalse(learn(s, -1, s.node("keep-fire"), ctx, parts))
    }

    @Test
    fun `a teacher teaches only what they know`() {
        val s = transferState()
        val ctx = s.everywhere()
        val teacher = s.soulless()
        val pupil = s.soulless(17, 16)
        s.memory(pupil, 1f)
        repeat(500) { assertFalse(teach(s, teacher, pupil, s.node("keep-fire"), ctx, parts)) }
        assertEquals(-1, nextLesson(s, teacher, pupil, ctx, parts))
    }
}
