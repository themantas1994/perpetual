package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What is kept through a day is only there to save time: a run that looks everything up anew comes out the same. */
class KeptAnswersTest {
    private val actions = listOf(
        "dig", "mine", "cut", "fireClay", "smelt", "runFactory", "burnCharcoal", "turnWindmill", "catchSun", "buildRoad",
        "buildBridge", "boreTunnel", "write", "print", "archive", "count", "flash", "talk", "school", "publish", "calculate",
        "compute", "launchRocket", "ride", "raft", "map",
    )

    private fun run(keeps: Boolean): CraftKit {
        val kit = CraftKit(keeps = keeps)
        kit.water(*IntArray(32) { kit.tile(20, it) })
        kit.ground(0f, 8f, *IntArray(32) { kit.tile(9, it) })
        kit.ground(0f, 6f, kit.tile(14, 14), kit.tile(14, 15), deposits = mapOf(Deposit.IRON to 3f, Deposit.COPPER to 4f))
        kit.ground(0f, 2f, kit.tile(18, 18), deposits = mapOf(Deposit.COAL to 3f))
        val other = kit.town(kit.tile(26, 24))
        for (town in listOf(kit.town, other)) {
            for (good in listOf(Good.WOOD, Good.STONE, Good.IRON, Good.OIL, Good.BAUXITE)) town.stock[good.ordinal] = 60f
        }
        repeat(52) { i -> kit.person(actions[i % actions.size], of = if (i / 26 == 0) kit.town else other) }
        for (slot in 0 until kit.s.humans.count) kit.teachNode(slot, "gestures")
        repeat(30) {
            kit.nextDay()
            kit.s.world.windy = it % 2 == 0
            for (slot in 0 until kit.s.humans.count) {
                if (kit.s.humans.health[slot] <= 0f) continue
                val id = actions[slot % 26 % actions.size]
                if (kit.canStart(slot, id)) {
                    kit.target(slot, id)
                    kit.work(slot, id, 8f)
                }
            }
        }
        return kit
    }

    @Test
    fun `a run of 30 days is the same with and without kept answers`() {
        val kept = run(keeps = true)
        val anew = run(keeps = false)
        assertEquals(stateHash(anew.s), stateHash(kept.s))
        val world = kept.s.world
        // The run did the things whose answers are kept
        for (type in listOf(SiteType.ROAD, SiteType.BRIDGE, SiteType.WORKSHOP, SiteType.SCHOOL, SiteType.POWER_WORKS)) {
            assertTrue((0 until world.tiles).any { world.siteType[it].toInt() == type.ordinal }, "no $type")
        }
        assertTrue(world.mined.any { it > 0 })
        assertTrue(kept.s.records.isNotEmpty())
    }
}
