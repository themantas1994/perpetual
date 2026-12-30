package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.SiteType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** SUPPLY_WATER to RESHAPE, each against its formula in spec 4.8. */
class WaterWarmthShelterTest {
    private fun sites(kit: Kit, type: SiteType): List<Int> =
        (0 until kit.s.world.tiles).filter { kit.s.world.siteType[it].toInt() == type.ordinal }

    @Test
    fun `SUPPLY_WATER digs a well in 10 worker-days over E`() {
        val kit = Kit()
        val slot = kit.person("digWell")
        assertTrue(kit.canStart(slot, "digWell"))
        repeat(4) { kit.work(slot, "digWell", 2f) }
        assertEquals(0, sites(kit, SiteType.WELL).size)
        assertEquals(2f, kit.s.jobs.single().workLeft, 0.001f)
        assertEquals(kit.s.jobs.single().tile, kit.target(slot, "digWell"))
        kit.work(slot, "digWell", 2f)
        val well = sites(kit, SiteType.WELL).single()
        assertEquals(2, kit.s.world.siteLevel[well].toInt())
        assertEquals(100, kit.s.world.siteCondition[well].toInt())
        assertTrue(kit.s.jobs.isEmpty())
        // A well of level 2 serves 400 people: the day after adds no well, it keeps this one
        kit.work(slot, "digWell", 2f)
        assertEquals(1, sites(kit, SiteType.WELL).size)
        assertTrue(kit.s.jobs.isEmpty())
        assertFalse(kit.canStart(slot, "digWell"), "kept for today")
    }

    @Test
    fun `SUPPLY_WATER serves 200 x E people, and more need more`() {
        val kit = Kit()
        val slot = kit.person("digWell")
        repeat(400) { kit.person() }
        repeat(10) { kit.work(slot, "digWell", 1f) }
        assertEquals(1, sites(kit, SiteType.WELL).size)
        assertTrue(kit.canStart(slot, "digWell"), "401 people, one well of level 1")
        repeat(10) { kit.work(slot, "digWell", 1f) }
        assertTrue(kit.canStart(slot, "digWell"))
        repeat(10) { kit.work(slot, "digWell", 1f) }
        assertEquals(3, sites(kit, SiteType.WELL).size)
        kit.work(slot, "digWell", 1f)
        assertTrue(kit.s.jobs.isEmpty(), "all 401 are served: the works are only kept")
        assertFalse(kit.canStart(slot, "digWell"))
    }

    @Test
    fun `SUPPLY_WATER digs a well beside fresh water too, and a well needs wet ground`() {
        val kit = Kit()
        val slot = kit.person("digWell")
        kit.water(kit.home + 5)
        assertTrue(kit.canStart(slot, "digWell"), "the works serve people, whatever nature gives")
        val dry = Kit()
        val digger = dry.person("digWell")
        dry.s.world.moisture.fill(19)
        assertFalse(dry.canStart(digger, "digWell"))
        dry.s.world.moisture[dry.home + 2] = 20
        dry.changed()
        assertTrue(dry.canStart(digger, "digWell"))
        assertEquals(dry.home + 2, dry.target(digger, "digWell"))
    }

    @Test
    fun `SUPPLY_WATER lays a channel from fresh water at 3 worker-days over E a tile`() {
        val kit = Kit()
        val slot = kit.person("channelWater")
        kit.water(kit.home + 8)
        repeat(3) { kit.work(slot, "channelWater", 1f) }
        assertEquals(listOf(kit.home + 7 - 32), sites(kit, SiteType.CHANNEL))
        repeat(6) { kit.work(slot, "channelWater", 1f) }
        assertEquals(3, sites(kit, SiteType.CHANNEL).size, "it has come within 5 tiles")
        kit.work(slot, "channelWater", 1f)
        assertEquals(3, sites(kit, SiteType.CHANNEL).size, "it is only kept from now on")
        assertTrue(kit.s.jobs.isEmpty())
        assertFalse(kit.canStart(slot, "channelWater"))
    }

    @Test
    fun `SUPPLY_WATER desalt starts from salt water`() {
        val kit = Kit()
        val slot = kit.person("channelWater", "desalt")
        kit.water(kit.home + 7, salt = 8f)
        assertFalse(kit.canStart(slot, "channelWater"))
        assertTrue(kit.canStart(slot, "desalt"))
    }

    @Test
    fun `CLEAN_WATER covers 100 x E people with a cut of 1 - 1 over 1 + E`() {
        val kit = Kit()
        val slot = kit.person("purify")
        kit.work(slot, "purify", 3f)
        assertEquals(300f, kit.town.aidToday[Aid.CLEANED.ordinal])
        assertEquals(3f, kit.town.aidToday[Aid.CLEANING.ordinal])
        assertFalse(kit.canStart(slot, "purify"))
        kit.nextDay()
        assertTrue(kit.canStart(slot, "purify"))
    }

    @Test
    fun `FIRE lightFire starts a hearth in 1 day, given fuel and oxygen`() {
        val kit = Kit()
        val slot = kit.person("lightFire")
        assertFalse(kit.canStart(slot, "lightFire"), "no fuel")
        kit.stock(Good.WOOD, 1f)
        assertTrue(kit.canStart(slot, "lightFire"))
        kit.work(slot, "lightFire", 0.3f)
        assertTrue(kit.town.hearthLit)
        assertFalse(kit.canStart(slot, "lightFire"))
    }

    @Test
    fun `FIRE tendFire fetches a hearth only from a burning tile and keeps it`() {
        val kit = Kit()
        val slot = kit.person("tendFire")
        kit.stock(Good.WOOD, 1f)
        assertFalse(kit.canStart(slot, "tendFire"))
        kit.s.world.fireDays[kit.home + 4] = 2
        kit.changed()
        assertTrue(kit.canStart(slot, "tendFire"))
        kit.work(slot, "tendFire")
        assertTrue(kit.town.hearthLit)
        assertFalse(kit.canStart(slot, "tendFire"), "one keeper a day")
        kit.s.world.fireDays[kit.home + 4] = 0
        kit.nextDay()
        assertTrue(kit.canStart(slot, "tendFire"))
    }

    @Test
    fun `FIRE carryFire moves a lit hearth up to 20 tiles`() {
        val kit = Kit(side = 64)
        val slot = kit.person("carryFire")
        kit.stock(Good.WOOD, 1f)
        val other = kit.town(kit.home + 21)
        other.hearthLit = true
        assertFalse(kit.canStart(slot, "carryFire"))
        other.home = kit.home + 20
        kit.changed()
        assertTrue(kit.canStart(slot, "carryFire"))
        kit.work(slot, "carryFire")
        assertTrue(kit.town.hearthLit)
        assertTrue(other.hearthLit)
    }

    @Test
    fun `FIRE light adds a tenth to work time`() {
        val kit = Kit()
        val slot = kit.person("light")
        kit.work(slot, "light")
        assertEquals(0.1f, kit.town.aidToday[Aid.LIGHT.ordinal])
        assertTrue(kit.town.hearthLit)
        assertFalse(kit.canStart(slot, "light"))
    }

    @Test
    fun `INSULATE clothes 3 x E people at 0,8 x E to the 0,6 with 2 hide or fibre each`() {
        val kit = Kit()
        val slot = kit.person("wearHides")
        repeat(9) { kit.person() }
        kit.stock(Good.HIDE, 7f)
        kit.stock(Good.FIBRE, 100f)
        assertTrue(kit.canStart(slot, "wearHides"))
        kit.work(slot, "wearHides", 2f)
        val warmth = (0.8 * StrictMath.pow(2.0, 0.6)).toFloat()
        val clothed = (0 until 10).filter { kit.s.humans.clothing[it] > 0 }
        assertEquals(6, clothed.size)
        clothed.forEach { assertEquals(warmth, kit.s.humans.clothing[it], 0.0001f) }
        assertEquals(95f, kit.stock(Good.HIDE) + kit.stock(Good.FIBRE), 0.001f)
        assertEquals(0f, kit.stock(Good.HIDE), "hide is used first")
    }

    @Test
    fun `INSULATE gives at most 3 and stops when the store is empty`() {
        val kit = Kit()
        val slot = kit.person("wearHides")
        repeat(9) { kit.person() }
        kit.stock(Good.FIBRE, 5f)
        kit.work(slot, "wearHides", 20f)
        assertEquals(2, (0 until 10).count { kit.s.humans.clothing[it] == 3f })
        assertEquals(1f, kit.stock(Good.FIBRE), 0.001f)
        assertFalse(kit.canStart(slot, "wearHides"))
    }

    private val homes = listOf(
        Home("buildHut", SiteType.HUT, 10, 6),
        Home("buildHouse", SiteType.HOUSE, 40, 10),
        Home("buildStone", SiteType.STONE_HOUSE, 120, 12),
        Home("pourConcrete", SiteType.CONCRETE_HOUSE, 80, 30),
        Home("buildTower", SiteType.TOWER, 400, 200),
    )

    private class Home(val action: String, val type: SiteType, val days: Int, val beds: Int)

    @Test
    fun `BUILD_HOME takes its worker-days over E and 20 units per 10 beds`() {
        for (home in homes) {
            val kit = Kit()
            val slot = kit.person(home.action)
            kit.stock(Good.WOOD, 100f)
            kit.stock(Good.STONE, 600f)
            assertTrue(kit.canStart(slot, home.action))
            repeat(home.days / 2 - 1) { kit.work(slot, home.action, 2f) }
            assertEquals(0, sites(kit, home.type).size, home.action)
            kit.work(slot, home.action, 2f)
            val built = sites(kit, home.type).single()
            assertEquals(2, kit.s.world.siteLevel[built].toInt())
            assertEquals(700f - 2 * home.beds, kit.stock(Good.WOOD) + kit.stock(Good.STONE), 0.001f, home.action)
            assertFalse(kit.canStart(slot, home.action), "one member has a bed")
        }
    }

    @Test
    fun `BUILD_HOME wants materials, and beds for all`() {
        val kit = Kit()
        val slot = kit.person("buildHut")
        kit.stock(Good.CLAY, 11f)
        assertFalse(kit.canStart(slot, "buildHut"))
        kit.stock(Good.CLAY, 24f)
        repeat(6) { kit.person() }
        repeat(10) { kit.work(slot, "buildHut", 1f) }
        assertTrue(kit.canStart(slot, "buildHut"), "seven people, six beds")
        repeat(10) { kit.work(slot, "buildHut", 1f) }
        assertEquals(2, sites(kit, SiteType.HUT).size)
        assertFalse(kit.canStart(slot, "buildHut"))
    }

    @Test
    fun `BUILD_AID speeds building by 1 + 0,2 x E for that day`() {
        val kit = Kit()
        val builder = kit.person("buildHut")
        val helper = kit.person("makeBrick")
        kit.stock(Good.WOOD, 24f)
        assertFalse(kit.canStart(helper, "makeBrick"), "nothing is being built")
        kit.work(builder, "buildHut", 1f)
        assertTrue(kit.canStart(helper, "makeBrick"))
        kit.work(helper, "makeBrick", 2f)
        assertEquals(0.4f, kit.town.aidToday[Aid.BUILDING.ordinal], 0.00001f)
        kit.nextDay()
        kit.work(builder, "buildHut", 1f)
        assertEquals(10f - 1f - 1.4f, kit.s.jobs.single().workLeft, 0.001f)
    }

    @Test
    fun `HABITAT sends up to 10 x E people off the world for 100 days`() {
        val kit = Kit()
        val slot = kit.person("liveInOrbit")
        repeat(39) { kit.person() }
        assertFalse(kit.canStart(slot, "liveInOrbit"), "no food to take along")
        kit.stock(Good.FOOD, 100_000f)
        assertTrue(kit.canStart(slot, "liveInOrbit"))
        kit.work(slot, "liveInOrbit", 1.2f)
        val away = (0 until 40).filter { kit.s.humans.awayUntil[it] > kit.s.tick }
        assertEquals(12, away.size)
        away.forEach { assertEquals(kit.s.tick + 100, kit.s.humans.awayUntil[it]) }
    }

    @Test
    fun `RESHAPE turns the least fertile land within reach into loam in 200 worker-days over E`() {
        val kit = Kit()
        val slot = kit.person("reshapeWorld")
        assertFalse(kit.canStart(slot, "reshapeWorld"), "all is loam")
        kit.ground(3f, 1f, kit.home + 2)
        kit.ground(1f, 1f, kit.home + 4)
        kit.ground(0f, 1f, kit.home + 9)
        kit.changed()
        assertTrue(kit.canStart(slot, "reshapeWorld"))
        assertEquals(kit.home + 4, kit.target(slot, "reshapeWorld"))
        repeat(24) { kit.work(slot, "reshapeWorld", 8f) }
        assertTrue(kit.s.world.material[kit.home + 4].toInt() != 0)
        kit.work(slot, "reshapeWorld", 8f)
        assertEquals(0, kit.s.world.material[kit.home + 4].toInt())
        assertTrue(kit.s.jobs.isEmpty())
    }
}
