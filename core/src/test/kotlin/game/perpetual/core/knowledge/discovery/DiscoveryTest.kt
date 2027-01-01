package game.perpetual.core.knowledge

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.phenomenonIds
import game.perpetual.core.fixtures.tagMask
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.pow
import kotlin.math.sqrt

/** How people find things out (spec 5.6). */
class DiscoveryTest {
    /** Has been eating for 0 days or more: everyone has met this. */
    private val nothing = Exposure.Did(0, 0)

    private fun node(
        index: Int,
        chance: Float,
        knowledge: IntArray = IntArray(0),
        any: List<IntArray> = emptyList(),
        needs: IntArray = IntArray(0),
        minAge: Int = 6,
        gives: IntArray = IntArray(0),
        improves: IntArray = IntArray(0),
        exposure: Exposure = nothing,
    ) = TechNode(index, "node-$index", "Node", 0, knowledge, any, listOf(exposure), needs, gives, improves, true, minAge, chance)

    private fun treeOf(vararg nodes: TechNode) = TechTree(
        nodes.toList(),
        listOf(
            ActionDef(0, "hunt", Purpose.FOOD, Mode.HARVEST_ANIMAL, 0, 0),
            ActionDef(1, "talk", Purpose.TEACH, Mode.TALK, 0, 0),
        ),
        phenomenonIds,
        2,
    )

    private fun stateOf(tree: TechTree, patch: SimState.() -> Unit = {}) = makeState(tree = tree) {
        // Nothing to see at night, so that the only events are discoveries
        setAir { copy(rain = 10f, warmth = 9f) }
        world.moisture.fill(50)
        tick = 30_000
        patch()
    }

    /** The share of 6,000 people who find node [node] at one check. */
    private fun share(tree: TechTree, node: Int = 0, need: Float = 0f, patch: SimState.(slot: Int) -> Unit = {}): Double {
        val s = stateOf(tree)
        val people = 6_000
        repeat(people) { s.makeHuman { slot -> s.patch(slot) } }
        val ctx = makeContext(seed = 11, state = s)
        val system = DiscoverySystem(Answers(need = need))
        repeat(30) {
            system.update(s, ctx)
            s.tick++
        }
        return s.events.count { it.kind == EventKind.DISCOVERY && it.tag == "node-$node" } / people.toDouble()
    }

    private fun assertShare(daily: Double, found: Double) {
        val expected = 1 - (1 - daily).pow(30)
        assertEquals(expected, found, 4.5 * sqrt(expected * (1 - expected) / 6_000), "daily $daily")
    }

    @Test
    fun `the chance grows with curiosity, need, study and skill in what comes before`() {
        val alone = treeOf(node(0, 0.01f))
        assertShare(0.01, share(alone))
        assertShare(0.014, share(alone) { humans.traits[it * 8 + Trait.CURIOSITY.ordinal] = 0.9f })
        assertShare(0.005, share(alone) { humans.traits[it * 8 + Trait.CURIOSITY.ordinal] = 0f })

        // 100 study days fade a little before the check, 1/365 a day for 0 to 29 days and that day
        val studied = share(alone) { humans.studyDays[it] = 100f }
        assertTrue(studied > share(alone) { humans.studyDays[it] = 50f })
        assertShare(0.03, share(alone) { humans.studyDays[it] = 5_000f })

        val pressing = treeOf(node(0, 0.01f, gives = intArrayOf(1, 0)))
        assertShare(0.0125, share(pressing, need = 50f))
        val better = treeOf(node(0, 0.01f, improves = intArrayOf(0)))
        assertShare(0.015, share(better, need = 100f))

        val later = treeOf(node(0, 0f), node(1, 0f), node(2, 0.01f, knowledge = intArrayOf(0, 1)))
        val skilled = share(later, node = 2) { slot ->
            humans.known[slot * 6] = 3
            humans.skill[slot * 3] = 100
            humans.skill[slot * 3 + 1] = 40
        }
        assertShare(0.0135, skilled)
    }

    @Test
    fun `study is worth 0,5 for each 50 days`() {
        val s = stateOf(treeOf(node(0, 0.01f)))
        s.makeHuman { humans -> studyDays[humans] = 50f * 365 / 364 }
        // The day's fading brings it to 50, so the daily chance is 0.015
        assertEquals(1 - 0.985.pow(30), DiscoverySystem.chanceOfCheck(0.015f).toDouble(), 1e-6)
        s.check(DiscoverySystem(Answers()), makeContext(state = s))
        assertEquals(50f, s.humans.studyDays[0], 0.001f)
        val studied = share(treeOf(node(0, 0.01f))) { slot ->
            // Undoes the fading up to the day of the check
            humans.studyDays[slot] = (50 / (1 - 1 / 365.0).pow(slot % 30 + 1)).toFloat()
        }
        assertShare(0.015, studied)
    }

    @Test
    fun `the purpose asked about is that of the first action`() {
        val answers = Answers()
        val s = stateOf(treeOf(node(0, 0.5f, gives = intArrayOf(1, 0)), node(1, 0.5f, improves = intArrayOf(0)), node(2, 0.5f)))
        s.makeHuman()
        s.check(DiscoverySystem(answers), makeContext(state = s))
        assertEquals(setOf(Purpose.TEACH, Purpose.FOOD), answers.asked)
    }

    @Test
    fun `one find a check, each of those that passed as likely as the others`() {
        val tree = treeOf(*Array(5) { node(it, 1f) })
        val s = stateOf(tree)
        repeat(6_000) { s.makeHuman() }
        val ctx = makeContext(seed = 5, state = s)
        val system = DiscoverySystem(Answers())
        repeat(30) {
            system.update(s, ctx)
            s.tick++
        }
        assertEquals(6_000, s.events.size)
        val each = s.events.groupingBy { it.tag }.eachCount()
        assertEquals(5, each.size)
        // 1,200 each, with a spread of 31
        for ((tag, count) in each) assertTrue(count in 1_060..1_340, "$tag: $count")
        s.events.clear()
        s.check(system, ctx, times = 1)
        assertEquals(200, s.events.size)
        assertTrue((0 until 200).all { java.lang.Long.bitCount(s.humans.known[it * 30 * 6]) == 2 })
    }

    @Test
    fun `a find gives skill 10 and an event, and the first ever goes into the chronicle`() {
        val s = stateOf(treeOf(node(0, 0f), node(1, 1f)))
        repeat(2) { s.makeHuman { slot -> tile[slot] = 40 + slot } }
        val ctx = makeContext(state = s)
        val system = DiscoverySystem(Answers())
        repeat(2) {
            system.update(s, ctx)
            s.tick++
        }
        val (first, second) = s.events
        assertEquals(
            listOf(EventKind.DISCOVERY, 1, 40, "node-1", "Person 1"),
            listOf(first.kind, first.actor, first.tile, first.tag, first.actorName),
        )
        assertEquals(listOf(30_000, 30_001), listOf(first.tick, second.tick))
        assertEquals(listOf(true, false), listOf(first.keep, second.keep))
        assertEquals(listOf(-1, 30_000), s.firstKnown.toList())
        assertEquals(listOf<Byte>(0, 10), s.humans.skill.take(2))
        assertEquals(1000, s.humans.lastUsed[1])
        assertEquals(2L, s.humans.known[0])
        repeat(60) {
            system.update(s, ctx)
            s.tick++
        }
        assertEquals(2, s.events.size, "nobody finds out what they know")
    }

    @Test
    fun `every earlier node is needed, and one of each list of choices`() {
        val tree = treeOf(
            *Array(70) { node(it, 0f) },
            node(70, 1f, knowledge = intArrayOf(1, 69), any = listOf(intArrayOf(2, 68), intArrayOf(3, 4))),
        )
        fun finds(vararg known: Int): Boolean {
            val s = stateOf(tree)
            s.makeHuman()
            for (node in known) s.humans.known[node / 64] = s.humans.known[node / 64] or (1L shl (node % 64))
            s.check(DiscoverySystem(Answers()), makeContext(state = s))
            return s.events.any { it.tag == "node-70" }
        }
        assertTrue(finds(1, 69, 68, 3))
        assertTrue(finds(1, 69, 2, 4))
        assertFalse(finds(1, 69, 2, 68))
        assertFalse(finds(1, 69, 3, 4))
        assertFalse(finds(1, 2, 3))
        assertFalse(finds(69, 2, 3))
    }

    @Test
    fun `skill counts for the earlier nodes that they know`() {
        val tree = treeOf(node(0, 0f), node(1, 0f), node(2, 0f), node(3, 1f, knowledge = intArrayOf(0), any = listOf(intArrayOf(1, 2))))
        val s = stateOf(tree)
        s.makeHuman { slot -> known[slot * 6] = 0b101 }
        s.humans.skill[0] = 30
        s.humans.skill[1] = 90
        s.humans.skill[2] = 60
        assertEquals(45f, NodeRules(tree).earlierSkill(s.humans, 0, 3))
        assertEquals(0f, NodeRules(tree).earlierSkill(s.humans, 0, 0))
    }

    @Test
    fun `nobody finds out what they are too young for`() {
        fun finds(ageDays: Int): Boolean {
            val s = stateOf(treeOf(node(0, 1f, minAge = 6)))
            s.makeHuman { slot -> bornTick[slot] = s.tick - ageDays }
            s.check(DiscoverySystem(Answers()), makeContext(state = s))
            return s.events.isNotEmpty()
        }
        assertFalse(finds(6 * 365 - 1))
        assertTrue(finds(6 * 365))
    }

    @Test
    fun `needs count from where they are, and from their home while they are near it`() {
        val stone = tagMask(ResourceTag.STONE)
        val wood = tagMask(ResourceTag.WOOD)
        val tree = treeOf(node(0, 1f, needs = intArrayOf(stone or wood, tagMask(ResourceTag.CLAY))))
        fun meets(at: Int, home: Int? = null, reach: Int = 5): Boolean {
            val s = makeState(side = 32, tree = tree)
            s.makeHuman { slot -> tile[slot] = at }
            if (home != null) s.humans.settlement[0] = s.addSettlement(home).id
            val ctx = RealContext(s)
            s.supply[s.tile(2, 2)] = stone
            s.supply[s.tile(20, 2)] = tagMask(ResourceTag.CLAY)
            ctx.resources.restore(s)
            return meetsNeeds(s, 0, tree.nodes[0], ctx, Answers(reach))
        }
        fun t(x: Int) = 2 * 32 + x
        assertFalse(meets(t(7)))
        assertFalse(meets(t(15)))
        assertTrue(meets(t(11), reach = 9))
        // Clay near home, stone within reach of the person
        assertTrue(meets(t(11), home = t(15), reach = 9))
        assertTrue(meets(t(10), home = t(15), reach = 8))
        assertFalse(meets(t(9), home = t(15), reach = 8), "6 tiles from home")
        assertFalse(meets(t(10), reach = 8))
    }

    @Test
    fun `the first sight of each phenomenon is an event, and it lasts a lifetime`() {
        val s = stateOf(treeOf(node(0, 0f)))
        s.makeHuman()
        val ctx = makeContext(state = s)
        ctx.signs.current = (1L shl Phenomenon.FLOOD.ordinal) or (1L shl Phenomenon.POLLUTION.ordinal)
        val system = DiscoverySystem(Answers())
        s.check(system, ctx, times = 2)
        ctx.signs.current = 1L shl Phenomenon.STEAM.ordinal
        s.check(system, ctx, times = 1)
        assertEquals(listOf("flood", "pollution", "steam"), s.events.map { it.tag })
        assertTrue(s.events.all { it.kind == EventKind.FIRST_SIGHT && it.actor == 1 && it.actorName == "Person 1" && !it.keep })
        val three = listOf(Phenomenon.FLOOD, Phenomenon.POLLUTION, Phenomenon.STEAM).fold(0L) { set, p -> set or (1L shl p.ordinal) }
        assertEquals(three, s.humans.phenomena[0])
    }

    @Test
    fun `study days lose a 365th of their value a day, for everyone`() {
        val s = stateOf(treeOf(node(0, 0f)))
        repeat(3) { s.makeHuman { slot -> studyDays[slot] = 100f * slot } }
        s.humans.awayUntil[2] = Int.MAX_VALUE
        val system = DiscoverySystem(Answers())
        val ctx = makeContext(state = s)
        repeat(365) {
            system.update(s, ctx)
            s.tick++
        }
        val left = (1 - 1 / 365.0).pow(365).toFloat()
        assertEquals(0f, s.humans.studyDays[0])
        assertEquals(100 * left, s.humans.studyDays[1], 0.01f)
        assertEquals(200 * left, s.humans.studyDays[2], 0.02f)
    }

    @Test
    fun `land that changes around someone who stays is seen at the next check`() {
        val s = stateOf(treeOf(node(0, 1f, exposure = Exposure.MaterialSeen(false, mapOf("fertility" to 5f)))))
        s.makeHuman()
        s.check(DiscoverySystem(Answers()), makeContext(state = s))
        assertTrue(knowsNode(s.humans, 0, 0))
    }
}
