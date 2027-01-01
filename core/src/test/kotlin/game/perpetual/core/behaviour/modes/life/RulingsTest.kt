package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The rulings on water work, prevention, trade, carrying far and tracking. */
class RulingsTest {
    private fun sites(kit: Kit, type: SiteType): List<Int> =
        (0 until kit.s.world.tiles).filter { kit.s.world.siteType[it].toInt() == type.ordinal }

    private fun site(kit: Kit, t: Int, type: SiteType, level: Int, condition: Int = 100) {
        kit.s.world.siteType[t] = type.ordinal.toByte()
        kit.s.world.siteLevel[t] = level.toByte()
        kit.s.world.siteCondition[t] = condition.toByte()
        kit.changed()
    }

    /** A river down the whole map, 3 tiles east of home. */
    private fun riverside(): Kit {
        val kit = Kit()
        val side = kit.s.world.side
        val river = kit.water(kit.tile(side / 2 + 3, 0))
        for (y in 0 until side) kit.s.world.water[kit.tile(side / 2 + 3, y)] = river.toByte()
        kit.changed()
        return kit
    }

    // ---- SUPPLY_WATER

    @Test
    fun `beside a river a village digs one well and one channel, then only keeps them`() {
        val kit = riverside()
        val first = kit.person("digWell", "channelWater", "pump")
        val second = kit.person("pump", "channelWater")
        assertTrue(kit.canStart(first, "digWell"), "a river is no reason to have no well")
        repeat(5) { kit.work(first, "digWell", 2f) }
        assertTrue(kit.canStart(first, "channelWater"))
        repeat(3) { kit.work(first, "channelWater", 1f) }
        assertEquals(1, sites(kit, SiteType.WELL).size)
        assertEquals(1, sites(kit, SiteType.CHANNEL).size)
        kit.nextDay()
        for (action in listOf("pump", "channelWater")) {
            assertTrue(kit.canStart(first, action), "one a day keeps the works: $action")
            assertEquals(sites(kit, if (action == "pump") SiteType.WELL else SiteType.CHANNEL).single(), kit.target(first, action))
            kit.work(first, action, 2f)
            assertFalse(kit.canStart(second, action), "only one: $action")
            assertEquals(-1, kit.target(second, action))
        }
        repeat(20) {
            kit.work(first, "pump", 2f)
            kit.work(first, "channelWater", 2f)
        }
        assertEquals(1, sites(kit, SiteType.WELL).size, "nothing more is built")
        assertEquals(1, sites(kit, SiteType.CHANNEL).size)
        assertTrue(kit.s.jobs.isEmpty())
    }

    @Test
    fun `50 days give one person 50 days of pumping`() {
        val kit = riverside()
        val slot = kit.person("pump")
        repeat(5) { kit.work(slot, "pump", 2f) }
        assertEquals(1, sites(kit, SiteType.WELL).size)
        var days = 0
        repeat(50) {
            kit.nextDay()
            if (kit.canStart(slot, "pump")) {
                kit.work(slot, "pump", 2f)
                days++
            }
        }
        assertEquals(50, days)
        assertEquals(1, sites(kit, SiteType.WELL).size)
    }

    @Test
    fun `keeping the works raises a level, never lowers it, and costs nothing`() {
        val kit = riverside()
        val slot = kit.person("pump")
        site(kit, kit.home + 1, SiteType.WELL, level = 2, condition = 40)
        kit.stock(Good.STONE, 5f)
        assertEquals(kit.home + 1, kit.target(slot, "pump"))
        kit.work(slot, "pump", 4.6f)
        assertEquals(5, kit.s.world.siteLevel[kit.home + 1].toInt())
        assertEquals(100, kit.s.world.siteCondition[kit.home + 1].toInt())
        kit.nextDay()
        kit.s.world.siteCondition[kit.home + 1] = 10
        kit.work(slot, "pump", 1f)
        assertEquals(5, kit.s.world.siteLevel[kit.home + 1].toInt())
        assertEquals(100, kit.s.world.siteCondition[kit.home + 1].toInt())
        assertEquals(5f, kit.stock(Good.STONE))
        assertEquals(1, sites(kit, SiteType.WELL).size)
        assertTrue(kit.s.jobs.isEmpty())
    }

    @Test
    fun `wells and channels are counted apart`() {
        val kit = riverside()
        val slot = kit.person("digWell", "channelWater")
        repeat(300) { kit.person() }
        site(kit, kit.home + 1, SiteType.WELL, level = 2)
        assertEquals(kit.home + 1, kit.target(slot, "digWell"), "301 people, one well of level 2: it serves all, so it is only kept")
        assertTrue(kit.canStart(slot, "channelWater"), "no channel yet")
        repeat(3) { kit.work(slot, "channelWater", 1f) }
        assertEquals(1, sites(kit, SiteType.CHANNEL).size, "a channel of level 1 serves 200")
        assertTrue(kit.canStart(slot, "channelWater"))
        repeat(3) { kit.work(slot, "channelWater", 1f) }
        assertEquals(2, sites(kit, SiteType.CHANNEL).size)
    }

    @Test
    fun `a well below moisture 10 is neither dug nor counted`() {
        val kit = riverside()
        val slot = kit.person("digWell", "pump")
        kit.s.world.moisture.fill(5)
        kit.changed()
        assertFalse(kit.canStart(slot, "digWell"), "water near is not enough in ground this dry")
        site(kit, kit.home + 1, SiteType.WELL, level = 10)
        assertFalse(kit.canStart(slot, "pump"), "a dry well is not kept")
        kit.s.world.moisture[kit.home + 2] = 10
        kit.changed()
        assertTrue(kit.canStart(slot, "digWell"), "the dry well serves nobody")
        assertEquals(kit.home + 2, kit.target(slot, "digWell"))
    }

    @Test
    fun `where there is no place for another, the works are kept`() {
        val kit = Kit()
        val slot = kit.person("channelWater")
        repeat(500) { kit.person() }
        assertFalse(kit.canStart(slot, "channelWater"), "no water to lead and no channel to keep")
        site(kit, kit.home + 1, SiteType.CHANNEL, level = 1, condition = 50)
        kit.s.world.water.fill(0)
        // Every other tile that could take a channel is built on
        for (t in listOf(kit.home, kit.home + 2)) site(kit, t, SiteType.HUT, level = 1)
        for (dx in -1..1) for (dy in listOf(-1, 1)) site(kit, kit.home + 1 + dy * 32 + dx, SiteType.HUT, level = 1)
        assertTrue(kit.canStart(slot, "channelWater"), "501 people, one channel, no place for another")
        kit.work(slot, "channelWater", 1f)
        assertEquals(100, kit.s.world.siteCondition[kit.home + 1].toInt())
        assertFalse(kit.canStart(slot, "channelWater"))
    }

    @Test
    fun `desalt keeps channels only with salt water within 10`() {
        val kit = Kit()
        val slot = kit.person("channelWater", "desalt")
        site(kit, kit.home + 1, SiteType.CHANNEL, level = 3)
        assertTrue(kit.canStart(slot, "channelWater"))
        assertFalse(kit.canStart(slot, "desalt"))
        kit.water(kit.home + 11, salt = 8f)
        kit.changed()
        assertFalse(kit.canStart(slot, "desalt"), "11 is too far")
        kit.water(kit.home + 10, salt = 8f)
        kit.changed()
        assertTrue(kit.canStart(slot, "desalt"))
    }

    // ---- PREVENT

    @Test
    fun `PREVENT works once a day under better help, which stays`() {
        val kit = Kit()
        val slot = kit.person("drain")
        val other = kit.person("drain")
        kit.town.aid[Aid.PREVENTION.ordinal] = 20f
        kit.town.aidUntil[Aid.PREVENTION.ordinal] = kit.s.tick + 30
        assertTrue(kit.canStart(slot, "drain"))
        kit.work(slot, "drain", 2f)
        assertFalse(kit.canStart(other, "drain"), "once a day")
        kit.nextDay()
        assertEquals(20f, kit.town.aid[Aid.PREVENTION.ordinal])
        assertTrue(kit.canStart(other, "drain"))
    }

    // ---- TRADE

    private fun swapped(ledger: Float): Float {
        val kit = Kit()
        val slot = kit.person("trade")
        val other = kit.town(kit.home + 12)
        kit.person(of = other)
        kit.stock(Good.FOOD, 100f)
        other.stock[Good.FOOD.ordinal] = 100f
        kit.stock(Good.WOOD, 100f)
        other.stock[Good.HIDE.ordinal] = 100f
        kit.town.aid[Aid.LEDGER.ordinal] = ledger
        kit.work(slot, "trade", 2f)
        return kit.stock(Good.HIDE)
    }

    @Test
    fun `TRADE swaps more by the ledger of the trader's settlement, at most by half`() {
        assertEquals(10f, swapped(0f), 0.001f)
        assertEquals(12f, swapped(0.2f), 0.001f)
        assertEquals(15f, swapped(0.5f), 0.001f)
        assertEquals(15f, swapped(2f), 0.001f)
    }

    @Test
    fun `TRADE reaches a settlement linked to either side`() {
        for (side in listOf("ours", "theirs", "neither")) {
            val kit = Kit(side = 64)
            val slot = kit.person("trade")
            val other = kit.town(kit.home + 30)
            kit.person(of = other)
            assertFalse(kit.canStart(slot, "trade"), "30 is beyond 3 x 5")
            if (side == "ours") kit.town.aid[Aid.LINK.ordinal] = 30f
            if (side == "theirs") other.aid[Aid.LINK.ordinal] = 30f
            kit.nextDay0()
            assertEquals(side != "neither", kit.canStart(slot, "trade"), side)
        }
        val kit = Kit(side = 64)
        val slot = kit.person("trade")
        val other = kit.town(kit.home + 30)
        kit.person(of = other)
        kit.town.aid[Aid.LINK.ordinal] = 29f
        assertFalse(kit.canStart(slot, "trade"), "the link is 29 tiles")
    }

    // ---- CARRY beyond 10

    private fun wooded(reach: Int, vararg at: Int): Triple<Kit, Int, Int> {
        val kit = Kit(side = 64)
        val tree = kit.plant(woody = 9f)
        val slot = kit.person("carry")
        kit.stock(Good.FOOD, 1000f)
        kit.parts.reach = reach
        for (away in at) kit.grow(kit.home + away, tree, 25)
        DistanceResourceIndex().rebuild(kit.s)
        return Triple(kit, slot, tree)
    }

    @Test
    fun `CARRY fetches from the full reach when nothing is within 10, working at home`() {
        val (kit, slot, tree) = wooded(25, 20, 22, 25)
        assertTrue(kit.canStart(slot, "carry"))
        assertEquals(kit.home, kit.target(slot, "carry"), "nobody walks 20 tiles")
        kit.work(slot, "carry", 4f)
        // 10 units a tile from the one found and from the one 2 tiles on; the one 5 on is left
        assertEquals(20f, kit.stock(Good.WOOD), 0.001f)
        assertEquals(5, kit.biomass(kit.home + 20, tree))
        assertEquals(5, kit.biomass(kit.home + 22, tree))
        assertEquals(25, kit.biomass(kit.home + 25, tree))
        assertEquals(listOf(kit.home + 20), kit.parts.handled)
    }

    @Test
    fun `CARRY with the whole map in reach finds what is furthest, and none with less reach`() {
        val (near, one, _) = wooded(10, 31)
        assertFalse(near.canStart(one, "carry"))
        val (short, two, _) = wooded(25, 31)
        assertFalse(short.canStart(two, "carry"))
        val (kit, slot, _) = wooded(64, 31)
        assertTrue(kit.canStart(slot, "carry"))
        kit.work(slot, "carry", 1f)
        assertEquals(10f, kit.stock(Good.WOOD), 0.001f)
    }

    @Test
    fun `CARRY with reach 5 takes nothing beyond 5`() {
        val (kit, slot, tree) = wooded(5, 4, 6, 12)
        assertTrue(kit.canStart(slot, "carry"))
        assertEquals(kit.home + 4, kit.target(slot, "carry"))
        kit.work(slot, "carry", 8f)
        assertEquals(10f, kit.stock(Good.WOOD), 0.001f)
        assertEquals(25, kit.biomass(kit.home + 6, tree))
        assertFalse(kit.canStart(slot, "carry"), "there is no more within 5")
    }

    // ---- TRACK

    @Test
    fun `TRACK takes one tracker a day for each 20 members, at least one`() {
        for ((members, most) in listOf(1 to 1, 19 to 1, 39 to 1, 40 to 2, 100 to 5)) {
            val kit = Kit()
            kit.animal(kit.animalSpecies(), kit.home + 1)
            val trackers = IntArray(8) { kit.person("track") }
            repeat(members - trackers.size) { kit.person() }
            if (members < trackers.size) for (i in members until trackers.size) kit.s.humans.settlement[trackers[i]] = -1
            var tracked = 0
            for (slot in trackers) {
                if (!kit.canStart(slot, "track")) continue
                kit.work(slot, "track", 1f)
                tracked++
            }
            assertEquals(minOf(most, members), tracked, "$members members")
            kit.nextDay()
            assertTrue(kit.canStart(trackers[0], "track"), "a new day")
        }
    }

    @Test
    fun `TRACK stops at a bonus of 1`() {
        val kit = Kit()
        kit.animal(kit.animalSpecies(), kit.home + 1)
        val slot = kit.person("track")
        repeat(99) { kit.person() }
        kit.work(slot, "track", 20f)
        assertFalse(kit.canStart(slot, "track"))
    }
}
