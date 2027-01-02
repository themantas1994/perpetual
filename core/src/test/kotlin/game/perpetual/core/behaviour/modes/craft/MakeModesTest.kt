package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MakeModesTest {
    private fun CraftKit.sites(type: SiteType): List<Int> = (0 until s.world.tiles).filter { s.world.siteType[it].toInt() == type.ordinal }

    @Test
    fun `EXTRACT takes 2 x E x 2 over 1 plus half the hardness and raises mined`() {
        val kit = CraftKit()
        val ore = kit.tile(18, 16)
        kit.ground(0f, 6f, ore, deposits = mapOf(Deposit.IRON to 8f))
        val miner = kit.person("mine")
        assertEquals(ore, kit.target(miner, "mine"))
        kit.work(miner, "mine", 2f)
        // 2 x 2 x 2 / (1 + 6 / 2) = 2 units, and each raises mined by 4 / 8
        assertEquals(2f, kit.stock(Good.IRON), 1e-5f)
        assertEquals(1, kit.s.world.mined[ore].toInt())
        assertEquals(listOf(ore), kit.parts.handled)
    }

    @Test
    fun `EXTRACT digs stone, sand and clay, and no mineral`() {
        val kit = CraftKit()
        val stone = kit.tile(19, 16)
        kit.ground(0f, 6f, stone, deposits = mapOf(Deposit.IRON to 8f))
        val digger = kit.person("dig")
        kit.work(digger, "dig", 2f)
        assertEquals(2f, kit.stock(Good.STONE), 1e-5f)
        assertEquals(0f, kit.stock(Good.IRON))
        assertEquals(0, kit.s.world.mined[stone].toInt())
    }

    @Test
    fun `EXTRACT digs coal alone in a coal mine, and only within reach`() {
        val kit = CraftKit()
        kit.ground(0f, 6f, kit.tile(18, 16), deposits = mapOf(Deposit.IRON to 8f))
        val collier = kit.person("mineCoal")
        assertFalse(kit.canStart(collier, "mineCoal"))
        kit.nextDay()
        val coal = kit.tile(25, 16)
        kit.ground(0f, 2f, coal, deposits = mapOf(Deposit.COAL to 10f))
        assertFalse(kit.canStart(collier, "mineCoal"))
        assertEquals(-1, kit.target(collier, "mineCoal"))
        kit.parts.reach = 10
        assertTrue(kit.canStart(collier, "mineCoal"))
        kit.work(collier, "mineCoal", 1f)
        assertEquals(2f, kit.stock(Good.COAL), 1e-5f)
    }

    @Test
    fun `EXTRACT fetches from far with work at home, and stops when the tile is empty`() {
        val kit = CraftKit(side = 64)
        kit.parts.reach = 64
        val coal = kit.tile(60, 32)
        kit.ground(0f, 0f, coal, deposits = mapOf(Deposit.COAL to 3f))
        val collier = kit.person("mineCoal")
        assertEquals(kit.home, kit.target(collier, "mineCoal"))
        // A richness of 3 holds 75 units
        kit.work(collier, "mineCoal", 1000f)
        assertEquals(75f, kit.stock(Good.COAL), 1e-4f)
        assertEquals(100, kit.s.world.mined[coal].toInt())
        assertFalse(kit.canStart(collier, "mineCoal"))
    }

    @Test
    fun `EXTRACT goes on with one a day once the store is full`() {
        val kit = CraftKit()
        kit.ground(0f, 6f, kit.tile(18, 16), deposits = mapOf(Deposit.IRON to 8f))
        val first = kit.person("dig")
        val second = kit.person("dig")
        kit.stock(Good.STONE, 100f)
        kit.work(first, "dig")
        assertFalse(kit.canStart(second, "dig"))
        kit.nextDay()
        assertTrue(kit.canStart(second, "dig"))
    }

    @Test
    fun `CRAFT makes half of E tools from 0_2 material`() {
        val kit = CraftKit()
        val maker = kit.person("cut")
        kit.stock(Good.WOOD, 1f)
        assertTrue(kit.canStart(maker, "cut"))
        assertEquals(kit.home, kit.target(maker, "cut"))
        kit.work(maker, "cut", 3f)
        assertEquals(1.5f, kit.stock(Good.TOOLS), 1e-5f)
        assertEquals(0.8f, kit.stock(Good.WOOD), 1e-5f)
    }

    @Test
    fun `CRAFT gathers by hand what the store does not have, where it is in reach`() {
        val kit = CraftKit()
        val maker = kit.person("cut")
        assertFalse(kit.canStart(maker, "cut"))
        kit.work(maker, "cut", 2f)
        assertEquals(0f, kit.stock(Good.TOOLS))
        kit.ctx.resources.distances[ResourceTag.STONE] = 2
        assertTrue(kit.canStart(maker, "cut"))
        kit.work(maker, "cut", 2f)
        assertEquals(1f, kit.stock(Good.TOOLS), 1e-5f)
        assertEquals(0f, kit.stock(Good.STONE))
    }

    @Test
    fun `SMELT makes E tools from 0_2 metal and half a unit of fuel, and a fifth more in a workshop`() {
        val kit = CraftKit()
        val smith = kit.person("smelt")
        kit.stock(Good.COPPER, 1f)
        assertFalse(kit.canStart(smith, "smelt"))
        kit.stock(Good.COAL, 1f)
        assertTrue(kit.canStart(smith, "smelt"))
        kit.work(smith, "smelt", 2f)
        assertEquals(2f, kit.stock(Good.TOOLS), 1e-5f)
        assertEquals(0.8f, kit.stock(Good.COPPER), 1e-5f)
        assertEquals(0.5f, kit.stock(Good.COAL), 1e-5f)
        val workshop = kit.sites(SiteType.WORKSHOP).single()
        assertEquals(2, kit.s.world.siteLevel[workshop].toInt())
        kit.nextDay()
        assertEquals(workshop, kit.target(smith, "smelt"))
        kit.work(smith, "smelt", 2f)
        assertEquals(4.4f, kit.stock(Good.TOOLS), 1e-5f)
        assertEquals(1, kit.sites(SiteType.WORKSHOP).size)
    }

    @Test
    fun `SMELT wants the metal of its node`() {
        val kit = CraftKit()
        val smith = kit.person("smeltIron")
        kit.stock(Good.COPPER, 5f)
        kit.stock(Good.COAL, 5f)
        assertFalse(kit.canStart(smith, "smeltIron"))
        kit.stock(Good.IRON, 1f)
        kit.work(smith, "smeltIron", 1f)
        assertEquals(0.8f, kit.stock(Good.IRON), 1e-5f)
        assertEquals(5f, kit.stock(Good.COPPER))
    }

    @Test
    fun `FACTORY makes 2 x E tools from 0_2 iron with power or machines`() {
        val kit = CraftKit()
        val hand = kit.person("turnLathe")
        kit.stock(Good.IRON, 1f)
        assertFalse(kit.canStart(hand, "turnLathe"))
        kit.ctx.resources.distances[ResourceTag.POWER] = 3
        assertTrue(kit.canStart(hand, "turnLathe"))
        kit.work(hand, "turnLathe", 2f)
        assertEquals(4f, kit.stock(Good.TOOLS), 1e-5f)
        assertEquals(0.8f, kit.stock(Good.IRON), 1e-5f)
        kit.ctx.resources.distances.remove(ResourceTag.POWER)
        kit.town.aid[Aid.MACHINES.ordinal] = 1f
        assertTrue(kit.canStart(hand, "turnLathe"))
    }

    @Test
    fun `a factory pollutes air and ground once a day, however many work there`() {
        val kit = CraftKit()
        val first = kit.person("runFactory")
        val second = kit.person("runFactory")
        kit.town.aid[Aid.MACHINES.ordinal] = 1f
        val before = kit.s.world.air
        var taint = 0
        repeat(1000) {
            kit.stock(Good.IRON, 1f)
            kit.work(first, "runFactory")
            val once = kit.s.world.air
            kit.work(second, "runFactory")
            assertEquals(once, kit.s.world.air)
            val workshop = kit.sites(SiteType.WORKSHOP).single()
            taint += kit.s.world.taint[workshop]
            kit.s.world.taint.fill(0)
            kit.nextDay()
            kit.town.aid[Aid.MACHINES.ordinal] = 1f
        }
        assertEquals(before.carbonDioxide + 1000 * 0.00002f, kit.s.world.air.carbonDioxide, 0.001f)
        assertEquals(before.poison + 1000 * 0.000005f, kit.s.world.air.poison, 1e-5f)
        assertTrue(taint in 150..250) { "$taint in 1,000 days, about 200 expected" }
    }

    @Test
    fun `FUEL_MAKE makes 1_5 x E of coal from a unit of wood`() {
        val kit = CraftKit()
        val burner = kit.person("burnCharcoal")
        kit.stock(Good.WOOD, 2f)
        kit.work(burner, "burnCharcoal", 2f)
        assertEquals(3f, kit.stock(Good.COAL), 1e-5f)
        assertEquals(1f, kit.stock(Good.WOOD), 1e-5f)
    }

    @Test
    fun `FUEL_MAKE refines E of fuel from a unit of oil`() {
        val kit = CraftKit()
        val refiner = kit.person("refine")
        kit.ctx.resources.distances[ResourceTag.WOOD] = 0
        assertFalse(kit.canStart(refiner, "refine"))
        kit.stock(Good.OIL, 1f)
        kit.work(refiner, "refine", 2f)
        assertEquals(2f, kit.stock(Good.COAL), 1e-5f)
        assertEquals(0f, kit.stock(Good.OIL), 1e-5f)
    }

    @Test
    fun `FUEL_MAKE rests when the store is full, but for one a day`() {
        val kit = CraftKit()
        val first = kit.person("burnCharcoal")
        val second = kit.person("burnCharcoal")
        kit.stock(Good.COAL, 100f)
        kit.stock(Good.WOOD, 10f)
        kit.work(first, "burnCharcoal")
        assertFalse(kit.canStart(second, "burnCharcoal"))
    }

    @Test
    fun `MACHINE adds E of machine power while its driver is there`() {
        val kit = CraftKit()
        val miller = kit.person("turnWindmill")
        assertFalse(kit.canStart(miller, "turnWindmill"))
        kit.s.world.windy = true
        kit.work(miller, "turnWindmill", 2f)
        kit.work(miller, "turnWindmill", 3f)
        assertEquals(5f, kit.town.aidToday[Aid.MACHINES.ordinal], 1e-5f)
        val farmer = kit.person("yoke")
        assertFalse(kit.canStart(farmer, "yoke"))
        kit.ctx.resources.distances[ResourceTag.TAME_ANIMAL] = 2
        kit.ctx.resources.distances[ResourceTag.BIG_ANIMAL] = 2
        assertTrue(kit.canStart(farmer, "yoke"))
    }

    @Test
    fun `MACHINE burns half a unit of fuel a day where fire drives it`() {
        val kit = CraftKit()
        val stoker = kit.person("runSteam")
        assertFalse(kit.canStart(stoker, "runSteam"))
        kit.stock(Good.COAL, 1f)
        kit.work(stoker, "runSteam", 2f)
        assertEquals(0.5f, kit.stock(Good.COAL), 1e-5f)
        assertEquals(2f, kit.town.aidToday[Aid.MACHINES.ordinal], 1e-5f)
    }

    @Test
    fun `ELECTRIC builds a works with 200 worker-days over E, which then supplies power`() {
        val kit = CraftKit()
        val engineer = kit.person("generate")
        kit.stock(Good.COAL, 10f)
        val index = DistanceResourceIndex()
        val at = kit.target(engineer, "generate")
        assertTrue(at >= 0)
        kit.days(19, engineer, "generate", 10f)
        assertTrue(kit.sites(SiteType.POWER_WORKS).isEmpty())
        index.rebuild(kit.s)
        assertEquals(255, index.distance(ResourceTag.POWER, at))
        kit.days(1, engineer, "generate", 10f)
        val works = kit.sites(SiteType.POWER_WORKS).single()
        assertEquals(10, kit.s.world.siteLevel[works].toInt())
        assertEquals(30, kit.s.world.powered[works].toInt())
        // It burnt half a unit of coal and helps with 3 x E
        assertEquals(9.5f, kit.stock(Good.COAL), 1e-5f)
        assertEquals(30f, kit.town.aidToday[Aid.MACHINES.ordinal], 1e-5f)
        index.rebuild(kit.s)
        assertEquals(0, index.distance(ResourceTag.POWER, works))
    }

    @Test
    fun `ELECTRIC is run by one a day for each action and needs what feeds it`() {
        val kit = CraftKit()
        val first = kit.person("generate")
        val second = kit.person("generate")
        kit.stock(Good.COAL, 10f)
        kit.days(1, first, "generate", 200f)
        val works = kit.sites(SiteType.POWER_WORKS).single()
        assertFalse(kit.canStart(second, "generate"))
        kit.nextDay()
        kit.s.world.powered[works] = 3
        kit.stock(Good.COAL, 0f)
        assertFalse(kit.canStart(second, "generate"))
        kit.ctx.resources.distances[ResourceTag.RIVER] = 4
        assertTrue(kit.canStart(second, "generate"))
        val air = kit.s.world.air
        kit.work(second, "generate", 2f)
        assertEquals(30, kit.s.world.powered[works].toInt())
        assertEquals(6f, kit.town.aidToday[Aid.MACHINES.ordinal], 1e-5f)
        // A river pollutes nothing
        assertEquals(air, kit.s.world.air)
        assertEquals(1, kit.sites(SiteType.POWER_WORKS).size)
    }

    @Test
    fun `ELECTRIC of the sun needs nothing and uranium only leaves a little taint`() {
        val kit = CraftKit()
        val sunny = kit.person("catchSun")
        kit.days(1, sunny, "catchSun", 200f)
        val works = kit.sites(SiteType.POWER_WORKS).single()
        assertEquals(30, kit.s.world.powered[works].toInt())
        val atomic = kit.person("splitAtom")
        assertFalse(kit.canStart(atomic, "splitAtom"))
        kit.ctx.resources.distances[ResourceTag.URANIUM] = 2
        var taint = 0
        repeat(2000) {
            kit.nextDay()
            kit.work(atomic, "splitAtom", 1f)
            taint += kit.s.world.taint[works]
            kit.s.world.taint.fill(0)
        }
        assertTrue(taint in 10..80) { "$taint in 2,000 days, about 40 expected" }
    }
}
