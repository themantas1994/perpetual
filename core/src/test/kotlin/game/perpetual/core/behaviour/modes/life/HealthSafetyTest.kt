package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.Strain
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.humans.bondBetween
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** TREAT to FORESEE, each against its formula in spec 4.8, and the set of rules as a whole. */
class HealthSafetyTest {
    private fun sick(kit: Kit, slot: Int, health: Float, wound: Float = 0f) {
        kit.s.humans.health[slot] = health
        kit.s.humans.wound[slot] = wound
    }

    @Test
    fun `the rules are those from HARVEST_ANIMAL to FORESEE, in the order of the modes`() {
        assertEquals(Mode.entries.subList(0, Mode.FORESEE.ordinal + 1), lifeRules(FakeParts()).keys.toList())
    }

    @Test
    fun `TREAT gives 4 x E health, takes 10 x E wound and notes the care for the illness`() {
        val kit = Kit()
        val healer = kit.person("treatHerbs")
        val patient = kit.person()
        val other = kit.person()
        sick(kit, patient, 40f, wound = 50f)
        sick(kit, other, 90f)
        kit.s.humans.infection[patient] = 0
        kit.stock(Good.MEDICINE, 1f)
        assertTrue(kit.canStart(healer, "treatHerbs"))
        kit.work(healer, "treatHerbs", 2f)
        assertEquals(48f, kit.s.humans.health[patient])
        assertEquals(30f, kit.s.humans.wound[patient])
        assertEquals(2f, kit.s.humans.treated[patient])
        assertEquals(0.8f, kit.stock(Good.MEDICINE), 0.00001f)
        assertEquals(90f, kit.s.humans.health[other], "one patient a day")
        assertEquals(10f, bondBetween(kit.s, kit.s.humans.id[healer], kit.s.humans.id[patient]))
    }

    @Test
    fun `TREAT makes its medicine from edible plants where the store has none`() {
        val kit = Kit()
        val healer = kit.person("bind")
        sick(kit, kit.person(), 50f)
        assertFalse(kit.canStart(healer, "bind"))
        kit.ctx.resources.distances[ResourceTag.EDIBLE] = 2
        assertTrue(kit.canStart(healer, "bind"))
        sick(kit, 1, 100f)
        kit.changed()
        assertFalse(kit.canStart(healer, "bind"), "nobody is hurt or ill")
    }

    @Test
    fun `TREAT operate without sterilise infects one time in 10, at 20 health`() {
        val kit = Kit()
        val surgeon = kit.person("operate")
        val patient = kit.person()
        kit.stock(Good.MEDICINE, 1000f)
        var infected = 0
        repeat(3000) {
            sick(kit, patient, 50f)
            kit.s.humans.harm.fill(0f)
            kit.work(surgeon, "operate", 1f)
            if (kit.s.humans.harm[patient * DeathCause.entries.size + DeathCause.DISEASE.ordinal] == 20f) {
                infected++
                assertEquals(34f, kit.s.humans.health[patient])
            }
            kit.s.tick++
        }
        assertEquals(0.1f, infected / 3000f, 0.02f)
        kit.teach(surgeon, "sterilise")
        repeat(200) {
            sick(kit, patient, 50f)
            kit.work(surgeon, "operate", 1f)
            assertEquals(54f, kit.s.humans.health[patient])
            kit.s.tick++
        }
    }

    @Test
    fun `ward raises a hospital, which adds a fifth to later treatment`() {
        val kit = Kit()
        val healer = kit.person("ward")
        val patient = kit.person()
        kit.stock(Good.MEDICINE, 1f)
        sick(kit, patient, 20f)
        kit.work(healer, "ward", 5f)
        assertEquals(40f, kit.s.humans.health[patient])
        assertEquals(1, (0 until kit.s.world.tiles).count { kit.s.world.siteType[it].toInt() == SiteType.HOSPITAL.ordinal })
        kit.s.tick++
        kit.work(healer, "ward", 5f)
        assertEquals(64f, kit.s.humans.health[patient])
    }

    @Test
    fun `PREVENT holds 1 over 1 + 0,15 x E of transmission off for a month`() {
        val kit = Kit()
        val slot = kit.person("bathe")
        assertTrue(kit.canStart(slot, "bathe"))
        kit.work(slot, "bathe", 4f)
        assertFalse(kit.canStart(slot, "bathe"), "once a day")
        assertEquals(4f, kit.town.aidToday[Aid.PREVENTION.ordinal])
        kit.nextDay()
        assertEquals(4f, kit.town.aid[Aid.PREVENTION.ordinal])
        assertEquals(kit.s.tick + 30, kit.town.aidUntil[Aid.PREVENTION.ordinal])
        assertTrue(kit.canStart(slot, "bathe"), "one a day keeps it up, and the best counts")
    }

    @Test
    fun `PREVENT vaccinate makes 5 x E people immune to one strain`() {
        val kit = Kit()
        val slot = kit.person("vaccinate")
        repeat(19) { kit.person() }
        assertFalse(kit.canStart(slot, "vaccinate"), "there is no illness to vaccinate against")
        kit.s.strains[2] = Strain(2, "Red pox", Route.CONTACT, 0.1f, 0.1f, 10, 700, 0)
        kit.s.humans.infection[5] = 2
        kit.changed()
        assertTrue(kit.canStart(slot, "vaccinate"))
        kit.work(slot, "vaccinate", 2f)
        val immune = (0 until 20).filter { kit.s.humans.immuneUntil[it * 8 + 2] > kit.s.tick }
        assertEquals(10, immune.size)
        assertFalse(5 in immune, "the sick cannot be vaccinated")
        immune.forEach { assertEquals(kit.s.tick + 700, kit.s.humans.immuneUntil[it * 8 + 2]) }
    }

    @Test
    fun `MIDWIFE only practises, when a birth is near`() {
        val kit = Kit()
        val slot = kit.person("assistBirth")
        val mother = kit.person()
        assertFalse(kit.canStart(slot, "assistBirth"))
        kit.s.humans.dueTick[mother] = kit.s.tick + 200
        kit.changed()
        assertFalse(kit.canStart(slot, "assistBirth"))
        kit.s.humans.dueTick[mother] = kit.s.tick + 5
        kit.s.humans.tile[mother] = kit.home + 1
        kit.changed()
        assertTrue(kit.canStart(slot, "assistBirth"))
        assertEquals(kit.home + 1, kit.target(slot, "assistBirth"))
        val before = stateHash(kit.s)
        kit.work(slot, "assistBirth", 3f)
        assertEquals(before, stateHash(kit.s))
        assertFalse(kit.canStart(slot, "assistBirth"), "she has her midwife for today")
    }

    @Test
    fun `CLEAN_AIR takes E taint off 9 tiles and moves the air back by 0,00005 x E`() {
        val kit = Kit()
        val slot = kit.person("cleanAir")
        assertFalse(kit.canStart(slot, "cleanAir"))
        kit.s.world.air = kit.s.world.air.copy(poison = 1f, carbonDioxide = 3f)
        kit.s.world.taint.fill(30)
        assertTrue(kit.canStart(slot, "cleanAir"))
        kit.work(slot, "cleanAir", 8f)
        assertEquals(9, kit.s.world.taint.count { it.toInt() == 22 })
        assertEquals(1f - 0.0004f, kit.s.world.air.poison, 0.000001f)
        assertEquals(3f + 0.0004f, kit.s.world.air.carbonDioxide, 0.000001f)
    }

    @Test
    fun `SLOW_AGEING covers 5 x E people for a year and never raises the maximum age`() {
        val kit = Kit()
        val slot = kit.person("slowAgeing")
        repeat(19) { kit.person() }
        val ages = kit.s.humans.maxAgeYears.copyOf()
        assertTrue(kit.canStart(slot, "slowAgeing"))
        kit.work(slot, "slowAgeing", 2f)
        val slowed = (0 until 20).filter { kit.s.humans.slowAgeingUntil[it] > kit.s.tick }
        assertEquals(10, slowed.size)
        slowed.forEach { assertEquals(kit.s.tick + 365, kit.s.humans.slowAgeingUntil[it]) }
        assertTrue(ages.contentEquals(kit.s.humans.maxAgeYears))
    }

    @Test
    fun `ARM needs its materials in the store and changes nothing by itself`() {
        val kit = Kit()
        val slot = kit.person("throw", "shootBolt")
        assertFalse(kit.canStart(slot, "throw"))
        kit.stock(Good.STONE, 1f)
        assertTrue(kit.canStart(slot, "throw"))
        assertFalse(kit.canStart(slot, "shootBolt"))
        kit.stock(Good.WOOD, 1f)
        assertFalse(kit.canStart(slot, "shootBolt"), "no metal")
        kit.stock(Good.IRON, 1f)
        assertTrue(kit.canStart(slot, "shootBolt"))
        assertEquals(kit.s.humans.tile[slot], kit.target(slot, "throw"))
        val before = stateHash(kit.s)
        kit.work(slot, "throw", 3f)
        assertEquals(before, stateHash(kit.s))
    }

    @Test
    fun `GUARD raises G to the day's best E`() {
        val kit = Kit()
        val first = kit.person("guardDog")
        val second = kit.person("guardDog")
        kit.work(first, "guardDog", 3f)
        kit.work(second, "guardDog", 2f)
        assertEquals(3f, kit.town.aidToday[Aid.GUARD.ordinal])
        kit.parts.effect = 3f
        assertFalse(kit.canStart(second, "guardDog"))
    }

    @Test
    fun `GUARD fortify makes a wall site of level E near home, with no further labour`() {
        val kit = Kit()
        val slot = kit.person("fortify")
        assertTrue(kit.canStart(slot, "fortify"))
        kit.work(slot, "fortify", 2.6f)
        val wall = (0 until kit.s.world.tiles).single { kit.s.world.siteType[it].toInt() == SiteType.WALL.ordinal }
        assertEquals(3, kit.s.world.siteLevel[wall].toInt())
        assertEquals(100, kit.s.world.siteCondition[wall].toInt())
        assertTrue(maxOf(kotlin.math.abs(wall % 32 - 16), kotlin.math.abs(wall / 32 - 16)) <= 5)
        kit.s.tick++
        assertFalse(kit.canStart(slot, "fortify"))
        kit.work(slot, "fortify", 5f)
        assertEquals(5, kit.s.world.siteLevel[wall].toInt(), "the same wall is made higher")
    }

    @Test
    fun `ORDER adds E to order, up to 100`() {
        val kit = Kit()
        val slot = kit.person("keepLaw")
        kit.town.order = 95f
        kit.work(slot, "keepLaw", 3f)
        assertEquals(98f, kit.town.order)
        kit.work(slot, "keepLaw", 3f)
        assertEquals(100f, kit.town.order)
        assertFalse(kit.canStart(slot, "keepLaw"))
    }

    @Test
    fun `FORESEE warns the settlement for 30 days`() {
        val kit = Kit()
        val slot = kit.person("forecast")
        assertTrue(kit.canStart(slot, "forecast"))
        kit.work(slot, "forecast")
        assertEquals(1f, kit.town.aidToday[Aid.WARNING.ordinal])
        assertEquals(0f, kit.town.aidToday[Aid.SEASONS.ordinal])
        assertFalse(kit.canStart(slot, "forecast"), "once a day")
        kit.nextDay()
        assertEquals(kit.s.tick + 30, kit.town.aidUntil[Aid.WARNING.ordinal])
    }

    @Test
    fun `FORESEE keepSeasons adds 0,1 to the harvest`() {
        val kit = Kit()
        val slot = kit.person("keepSeasons")
        kit.work(slot, "keepSeasons")
        assertEquals(0.1f, kit.town.aidToday[Aid.SEASONS.ordinal])
    }

    @Test
    fun `FORESEE steerWeather ends a drought, then a storm, and brings one where it is dry`() {
        val kit = Kit()
        val slot = kit.person("steerWeather")
        kit.s.world.droughtDaysLeft = 50
        kit.work(slot, "steerWeather")
        assertEquals(0, kit.s.world.droughtDaysLeft)
        assertTrue(kit.s.world.storms.isEmpty())
        kit.s.tick++
        kit.s.world.moisture.fill(10)
        kit.work(slot, "steerWeather")
        assertEquals(kit.home, kit.s.world.storms.single().tile)
        kit.s.tick++
        kit.s.world.storms += Storm(kit.tile(0, 0), 2, 5)
        kit.s.world.moisture.fill(80)
        kit.work(slot, "steerWeather")
        assertEquals(1, kit.s.world.storms.size, "the storm over home ends, the far one stays")
    }

    @Test
    fun `the same seed gives the same days of work`() {
        fun run(): Long {
            val kit = Kit(seed = 7)
            val deer = kit.animalSpecies(temper = 8f)
            val hunter = kit.person("hunt")
            val surgeon = kit.person("operate", "herd")
            sick(kit, hunter, 90f)
            kit.stock(Good.MEDICINE, 10f)
            repeat(30) {
                kit.animal(deer, kit.home + it % 4)
                kit.work(hunter, "hunt", 2f)
                kit.work(surgeon, "operate", 2f)
                kit.nextDay()
            }
            return stateHash(kit.s)
        }
        assertEquals(run(), run())
    }
}
