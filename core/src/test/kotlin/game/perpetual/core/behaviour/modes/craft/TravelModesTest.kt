package game.perpetual.core.behaviour.craft

import game.perpetual.core.behaviour.landSpeedFactor
import game.perpetual.core.behaviour.waterRange
import game.perpetual.core.behaviour.waterSpeed
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SiteType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TravelModesTest {
    @Test
    fun `there is a rule for every mode from CROSS_WATER to ELECTRIC`() {
        assertEquals(Mode.entries.filter { it.ordinal >= Mode.CROSS_WATER.ordinal }, CraftKit().rules.keys.toList())
    }

    @Test
    fun `CROSS_WATER goes 6 times the root of E tiles a day`() {
        val kit = CraftKit()
        kit.everythingInReach()
        val walker = kit.person()
        val sailor = kit.person("raft")
        kit.parts.effect = 4f
        assertEquals(12f, waterSpeed(kit.s, sailor, kit.ctx, kit.parts), 1e-5f)
        assertEquals(0f, waterSpeed(kit.s, walker, kit.ctx, kit.parts))
    }

    @Test
    fun `CROSS_WATER reaches as far from land as the best vessel that they can have now`() {
        val kit = CraftKit()
        kit.everythingInReach()
        val expected = mapOf(
            "raft" to 3, "paddle" to 3, "sail" to 15, "buildBoat" to 15, "buildShip" to 60, "crossOcean" to 32,
            "steamShip" to 32, "sound" to 32, "shipContainers" to 32,
        )
        for ((action, range) in expected) {
            val slot = kit.person(action)
            assertEquals(range, waterRange(kit.s, slot, kit.ctx, kit.parts), action)
        }
        val both = kit.person("raft", "sail")
        assertEquals(15, waterRange(kit.s, both, kit.ctx, kit.parts))
        assertEquals(0, waterRange(kit.s, kit.person(), kit.ctx, kit.parts))
        kit.nothingInReach()
        assertEquals(0, waterRange(kit.s, both, kit.ctx, kit.parts))
        assertEquals(0f, waterSpeed(kit.s, both, kit.ctx, kit.parts))
    }

    @Test
    fun `CROSS_WATER drowns with a chance of 0_004 over E a day`() {
        val kit = CraftKit()
        val sailor = kit.person("raft")
        kit.ctx.resources.distances[ResourceTag.WATER] = 0
        kit.work(sailor, "raft", 0.004f)
        assertEquals(0f, kit.s.humans.health[sailor])
        assertEquals(1000f, kit.s.humans.harm[sailor * DeathCause.entries.size + DeathCause.ACCIDENT.ordinal])

        var drowned = 0
        repeat(100_000) {
            kit.s.humans.health[sailor] = 100f
            kit.work(sailor, "raft", 1f)
            if (kit.s.humans.health[sailor] <= 0f) drowned++
        }
        assertTrue(drowned in 320..480) { "$drowned of 100,000, about 400 expected" }
    }

    @Test
    fun `CROSS_WATER drowns nobody who had no water within a day of travel`() {
        val kit = CraftKit()
        val sailor = kit.person("raft")
        kit.work(sailor, "raft", 0.004f)
        assertEquals(100f, kit.s.humans.health[sailor])
    }

    @Test
    fun `CROSS_WATER leaves the choice of the place to whoever travels`() {
        val kit = CraftKit()
        val sailor = kit.person("raft")
        assertTrue(kit.canStart(sailor, "raft"))
        assertEquals(-1, kit.target(sailor, "raft"))
    }

    @Test
    fun `MOVE_FAST makes travel 1 plus half of E times as fast`() {
        val kit = CraftKit()
        kit.everythingInReach()
        val walker = kit.person()
        val rider = kit.person("ride")
        kit.parts.effect = 3f
        assertEquals(2.5f, landSpeedFactor(kit.s, rider, kit.ctx, kit.parts), 1e-5f)
        assertEquals(1f, landSpeedFactor(kit.s, walker, kit.ctx, kit.parts))
        // The best of the vehicles that they have counts, not their sum
        val driver = kit.person("ride", "driveCart")
        kit.parts.effects["driveCart"] = 5f
        assertEquals(3.5f, landSpeedFactor(kit.s, driver, kit.ctx, kit.parts), 1e-5f)
        kit.nothingInReach()
        assertEquals(1f, landSpeedFactor(kit.s, driver, kit.ctx, kit.parts))
    }

    @Test
    fun `MOVE_FAST with a compass or a map is no faster`() {
        val kit = CraftKit()
        kit.everythingInReach()
        val guide = kit.person("navigate", "map")
        kit.parts.effect = 8f
        assertEquals(1f, landSpeedFactor(kit.s, guide, kit.ctx, kit.parts))
    }

    @Test
    fun `MOVE_FAST goes where the traveller likes, and one a day maps the home`() {
        val kit = CraftKit()
        val rider = kit.person("ride")
        assertTrue(kit.canStart(rider, "ride"))
        assertEquals(-1, kit.target(rider, "ride"))
        val first = kit.person("map")
        val second = kit.person("map")
        kit.nextDay()
        assertEquals(kit.home, kit.target(first, "map"))
        kit.work(first, "map")
        assertFalse(kit.canStart(second, "map"))
        kit.nextDay()
        assertTrue(kit.canStart(second, "map"))
    }

    @Test
    fun `BUILD_WAY makes a tile of road with 5 worker-days over E`() {
        val kit = CraftKit()
        val other = kit.town(kit.tile(26, 16))
        val builder = kit.person("buildRoad")
        kit.person("buildRoad", of = other)
        val first = kit.target(builder, "buildRoad")
        // The road goes towards the neighbours, from beside the home
        assertEquals(kit.tile(17, 16), first)
        kit.work(builder, "buildRoad", 2.5f)
        assertEquals(SiteType.NONE.ordinal, kit.s.world.siteType[first].toInt())
        kit.days(1, builder, "buildRoad", 2.5f)
        assertEquals(SiteType.ROAD.ordinal, kit.s.world.siteType[first].toInt())
        assertEquals(3, kit.s.world.siteLevel[first].toInt())
        assertEquals(100, kit.s.world.siteCondition[first].toInt())
        assertTrue(first in kit.parts.handled)
        assertTrue(kit.s.jobs.isEmpty())
        assertEquals(kit.tile(18, 16), kit.target(builder, "buildRoad"))
    }

    @Test
    fun `BUILD_WAY builds roads out of a lone village and ends when they are done`() {
        val kit = CraftKit()
        val builder = kit.person("buildRoad")
        var days = 0
        while (kit.canStart(builder, "buildRoad") && days < 200) {
            kit.work(builder, "buildRoad", 5f)
            kit.nextDay()
            days++
        }
        assertEquals(40, days)
        assertEquals(40, (0 until kit.s.world.tiles).count { kit.s.world.siteType[it].toInt() == SiteType.ROAD.ordinal })
    }

    @Test
    fun `BUILD_WAY bridges a river with 30 worker-days over E a tile`() {
        val kit = CraftKit()
        val river = IntArray(32 * 2) { kit.tile(20 + it % 2, it / 2) }
        kit.water(*river)
        val builder = kit.person("buildBridge")
        val first = kit.target(builder, "buildBridge")
        assertEquals(kit.tile(20, 16), first)
        kit.days(2, builder, "buildBridge", 10f)
        assertEquals(SiteType.NONE.ordinal, kit.s.world.siteType[first].toInt())
        kit.days(1, builder, "buildBridge", 10f)
        assertEquals(SiteType.BRIDGE.ordinal, kit.s.world.siteType[first].toInt())
        // The crossing goes on to the other bank, and then a second one is not built beside it
        assertEquals(kit.tile(21, 16), kit.target(builder, "buildBridge"))
        kit.days(3, builder, "buildBridge", 10f)
        assertFalse(kit.canStart(builder, "buildBridge"))
    }

    @Test
    fun `BUILD_WAY does not bridge out into the open water`() {
        val kit = CraftKit()
        val sea = ArrayList<Int>()
        for (y in 0 until 32) for (x in 20 until 32) sea += kit.tile(x, y)
        kit.water(*sea.toIntArray())
        assertFalse(kit.canStart(kit.person("buildBridge"), "buildBridge"))
    }

    @Test
    fun `BUILD_WAY bores a tunnel through hard ground with 30 worker-days over E`() {
        val kit = CraftKit()
        val ridge = IntArray(32) { kit.tile(19, it) }
        kit.ground(0f, 8f, *ridge)
        val builder = kit.person("boreTunnel")
        val at = kit.target(builder, "boreTunnel")
        assertEquals(kit.tile(19, 16), at)
        kit.days(3, builder, "boreTunnel", 10f)
        assertEquals(SiteType.BRIDGE.ordinal, kit.s.world.siteType[at].toInt())
        assertFalse(kit.canStart(builder, "boreTunnel"))
    }

    @Test
    fun `CROSS_WATER needs its materials to set out, not to go on`() {
        val kit = CraftKit()
        val sailor = kit.person("sail")
        val walker = kit.person()
        val sea = kit.tile(25, 16)
        kit.water(sea)
        kit.parts.effect = 4f
        kit.nothingInReach()
        fun at(tile: Int) = listOf(sailor, walker).forEach { kit.s.humans.tile[it] = tile }
        fun speed(slot: Int) = waterSpeed(kit.s, slot, kit.ctx, kit.parts)
        fun range(slot: Int) = waterRange(kit.s, slot, kit.ctx, kit.parts)

        at(sea)
        assertEquals(12f, speed(sailor), 1e-5f)
        assertEquals(15, range(sailor))
        assertEquals(0f, speed(walker))
        assertEquals(0, range(walker))
        // On a bridge they stand on dry ground
        kit.s.world.siteType[sea] = SiteType.BRIDGE.ordinal.toByte()
        assertEquals(0f, speed(sailor))
        assertEquals(0, range(sailor))
        at(kit.home)
        assertEquals(0f, speed(sailor))
        assertEquals(0, range(sailor))
    }

    @Test
    fun `CROSS_WATER goes no further with one who is too young for the vessel`() {
        val kit = CraftKit()
        val child = kit.person("sail")
        kit.s.humans.bornTick[child] = kit.s.tick - 5 * 365
        kit.everythingInReach()
        assertEquals(0, waterRange(kit.s, child, kit.ctx, kit.parts))
        kit.water(kit.home)
        assertEquals(0, waterRange(kit.s, child, kit.ctx, kit.parts))
        assertEquals(0f, waterSpeed(kit.s, child, kit.ctx, kit.parts))
    }

    @Test
    fun `BUILD_WAY passes over a tile where somebody else has just begun to build`() {
        val kit = CraftKit()
        kit.town(kit.tile(26, 16))
        val builder = kit.person("buildRoad")
        val first = kit.target(builder, "buildRoad")
        assertEquals(kit.tile(17, 16), first)
        val hut = Job(first, kit.action("buildHut").index, kit.town.id, 10f)
        kit.s.jobs += hut
        kit.work(builder, "buildRoad", 1f)
        assertEquals(listOf(hut), kit.s.jobs.filter { it.tile == first })
        assertEquals(kit.tile(18, 16), kit.s.jobs.single { it !== hut }.tile)
    }

    @Test
    fun `BUILD_WAY gives up for the day if the next tile is taken as well`() {
        val kit = CraftKit()
        kit.town(kit.tile(26, 16))
        val builder = kit.person("buildRoad")
        kit.target(builder, "buildRoad")
        val hut = kit.action("buildHut").index
        val others = listOf(Job(kit.tile(17, 16), hut, kit.town.id, 10f), Job(kit.tile(18, 16), hut, kit.town.id, 10f))
        kit.s.jobs += others
        kit.work(builder, "buildRoad", 1f)
        assertEquals(others, kit.s.jobs.toList())
        kit.nextDay()
        assertEquals(kit.tile(19, 16), kit.target(builder, "buildRoad"))
    }

    @Test
    fun `SPACE is a mission of 50 people-days, 20 oil and 20 bauxite`() {
        val kit = CraftKit()
        val engineer = kit.person("launchRocket")
        assertFalse(kit.canStart(engineer, "launchRocket"))
        kit.stock(Good.OIL, 20f)
        kit.stock(Good.BAUXITE, 20f)
        assertTrue(kit.canStart(engineer, "launchRocket"))
        kit.days(49, engineer, "launchRocket", 100f)
        assertEquals(0f, kit.stock(Good.OIL))
        assertEquals(0f, kit.stock(Good.BAUXITE))
        assertEquals(1, kit.s.jobs.size)
        assertEquals(1f, kit.s.jobs[0].workLeft, 1e-4f)
        assertTrue(kit.ctx.events.isEmpty())
        kit.days(1, engineer, "launchRocket", 100f)
        assertTrue(kit.s.jobs.isEmpty())
    }

    @Test
    fun `SPACE success is kept in the chronicle and gives the crew 20 study days`() {
        val kit = CraftKit()
        val engineer = kit.person("launchRocket")
        val helper = kit.person("launchRocket")
        var successes = 0
        repeat(2000) {
            kit.stock(Good.OIL, 20f)
            kit.stock(Good.BAUXITE, 20f)
            kit.s.humans.studyDays[engineer] = 0f
            kit.s.humans.studyDays[helper] = 0f
            kit.ctx.events.clear()
            repeat(25) {
                kit.work(helper, "launchRocket", 0f)
                kit.work(engineer, "launchRocket", 0f)
            }
            kit.nextDay()
            val event = kit.ctx.events.singleOrNull() ?: return@repeat
            successes++
            assertEquals(EventKind.JOURNEY, event.kind)
            assertEquals("launchRocket", event.tag)
            assertEquals(kit.s.humans.id[engineer], event.actor)
            assertTrue(event.keep)
            assertEquals(20f, kit.s.humans.studyDays[engineer])
            assertEquals(20f, kit.s.humans.studyDays[helper])
        }
        // 0.5 + 0.05 x E with E = 0
        assertTrue(successes in 900..1100) { "$successes of 2,000" }
    }

    @Test
    fun `SPACE succeeds at most 98 times in 100 and mining brings iron and precious metal`() {
        val kit = CraftKit()
        val engineer = kit.person("mineSpace")
        var successes = 0
        repeat(2000) {
            kit.stock(Good.OIL, 20f)
            kit.stock(Good.BAUXITE, 20f)
            kit.stock(Good.IRON, 0f)
            kit.stock(Good.PRECIOUS_METAL, 0f)
            repeat(50) { kit.work(engineer, "mineSpace", 100f) }
            kit.nextDay()
            if (kit.stock(Good.IRON) > 0f) {
                successes++
                assertEquals(50f, kit.stock(Good.IRON))
                assertEquals(5f, kit.stock(Good.PRECIOUS_METAL))
            }
            assertEquals(100f, kit.s.humans.health[engineer])
        }
        assertTrue(successes in 1930..1990) { "$successes of 2,000, about 1,960 expected" }
    }

    @Test
    fun `SPACE failure of a crewed mission kills a crew of up to 3`() {
        val kit = CraftKit()
        val crew = IntArray(5) { kit.person("crewOrbit") }
        var deaths = -1
        var missions = 0
        while (deaths < 0 && missions < 100) {
            missions++
            kit.stock(Good.OIL, 20f)
            kit.stock(Good.BAUXITE, 20f)
            repeat(10) { for (slot in crew) kit.work(slot, "crewOrbit", 0f) }
            val dead = crew.count { kit.s.humans.health[it] <= 0f }
            if (dead > 0) deaths = dead
            kit.nextDay()
        }
        assertEquals(3, deaths)
    }

    @Test
    fun `SPACE forgets a crew when its mission has ended`() {
        val kit = CraftKit()
        val first = IntArray(3) { kit.person("launchRocket") }
        val later = kit.person("launchRocket")
        fun supply() {
            kit.stock(Good.OIL, 20f)
            kit.stock(Good.BAUXITE, 20f)
        }
        var missions = 0
        while (kit.s.humans.studyDays[later] == 0f && missions < 50) {
            missions++
            supply()
            for (slot in first) kit.work(slot, "launchRocket", 100f)
            repeat(47) { kit.work(first[0], "launchRocket", 100f) }
            val before = first.map { kit.s.humans.studyDays[it] }
            supply()
            repeat(50) { kit.work(later, "launchRocket", 100f) }
            assertEquals(before, first.map { kit.s.humans.studyDays[it] })
        }
        assertEquals(20f, kit.s.humans.studyDays[later])
    }
}
