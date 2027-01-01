package game.perpetual.core.humans

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Tol
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.FakeResources
import game.perpetual.core.fixtures.FakeSigns
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-HUM-3 and T-HUM-4, and the age hazard of spec 4.12. */
class AgeAndDeathTest {
    @Test
    fun `T-HUM-3 an ordinary person at maximum age dies of age`() {
        val life = Life()
        val old = life.s.person(age = 110)
        life.s.humans.maxAgeYears[life.s.slot(old)] = 110f
        life.day()
        assertEquals(-1, life.s.humans.slotOf(old))
        assertEquals(DeathCause.AGE.name, life.deaths().single().tag)
    }

    @Test
    fun `T-HUM-3 nobody ordinary passes 132 with slow ageing at work`() {
        val life = Life()
        val s = life.s
        val ids = List(300) { s.person(age = 130) }
        for (id in ids) {
            s.humans.maxAgeYears[s.slot(id)] = 132f
            s.humans.slowAgeingUntil[s.slot(id)] = Int.MAX_VALUE
        }
        repeat(3 * 365) {
            for (i in 0 until s.humans.count) {
                s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                s.humans.health[i] = 100f
            }
            life.day()
            for (i in 0 until s.humans.count) assertTrue(s.tick - s.humans.bornTick[i] < 132 * 365 + 1)
        }
        assertEquals(0, s.humans.count)
        assertTrue(life.deaths().all { it.tag == DeathCause.AGE.name })
    }

    @Test
    fun `a Perpetual aged 300 is alive if nothing else kills them`() {
        val life = Life()
        val s = life.s
        val id = s.person(age = 300)
        s.humans.soul[s.slot(id)] = 999
        repeat(1000) {
            s.humans.needs.fill(0f, 0, 5)
            life.day()
        }
        assertTrue(s.humans.slotOf(id) >= 0)
        assertTrue(life.deaths().isEmpty())
    }

    /** The chance of dying of age in one day, seen over many people: they are kept well, and the dead are not replaced. */
    private fun agedDeaths(age: Int, n: Int, days: Int, patch: Life.(List<Int>) -> Unit = {}): Int {
        val life = Life(calmState(side = 64, tree = treeOf("treatHerbs" to Mode.TREAT)))
        val s = life.s
        val ids = List(n) { s.person(age = age, tile = 0) }
        for (id in ids) s.humans.maxAgeYears[s.slot(id)] = 132f
        life.patch(ids)
        repeat(days) {
            for (i in 0 until s.humans.count) {
                s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                s.humans.health[i] = 100f
            }
            life.day()
        }
        return life.deaths().count { it.tag == DeathCause.AGE.name }
    }

    @Test
    fun `the yearly chance of age grows from 10 percent at 90 and is lowered by healers and slow ageing`() {
        // 0.00012 x e^(0.075 x 90..91) is about 10 to 11 percent a year
        val plain = agedDeaths(90, 4000, 365)
        assertTrue(plain in 330..500) { "$plain of 4000" }

        // A healer with effect 10 makes care 0.4; the healer is one of them
        val treated = agedDeaths(90, 4000, 365) { ids ->
            val town = s.addSettlement(home = 0)
            for (id in ids) s.humans.settlement[s.slot(id)] = town.id
            val healer = s.person(settlement = town.id, tile = 0)
            s.humans.known[s.slot(healer) * 6] = 1L
            calls.effects[healer] = 10f
        }
        assertTrue(treated in plain * 3 / 10..plain / 2) { "$treated against $plain" }

        val slowed = agedDeaths(90, 4000, 365) { ids ->
            for (id in ids) s.humans.slowAgeingUntil[s.slot(id)] = Int.MAX_VALUE
        }
        assertTrue(slowed in plain * 4 / 10..plain * 6 / 10) { "$slowed against $plain" }
    }

    /** What B6 will do, as far as a death needs it: someone's health goes to disease and someone's to violence. */
    private class Harm(val sick: Int, val beaten: Int) : SimSystem {
        override val name = "disease and violence"

        override fun update(state: SimState, ctx: SimContext) {
            for ((id, cause) in listOf(sick to DeathCause.DISEASE, beaten to DeathCause.VIOLENCE)) {
                val slot = state.humans.slotOf(id)
                if (slot >= 0) state.humans.hurt(slot, cause, 1000f)
            }
        }
    }

    @Test
    fun `T-HUM-4 each cause of death can be produced and is counted as such`() {
        val calls = TestCalls()
        val s = calmState(tree = workTree())
        val tile = s.world.tiles / 2 + s.world.side / 2
        fun well(): Int = s.person(tile = tile)
        val hunger = well()
        s.setNeed(hunger, Need.HUNGER, 100f)
        s.humans.health[s.slot(hunger)] = 1f
        val thirst = well()
        s.setNeed(thirst, Need.THIRST, 100f)
        s.humans.health[s.slot(thirst)] = 1f
        val cold = well()
        s.tolerance(cold, Tol.WARMTH_MIN, 10f)
        s.setNeed(cold, Need.COLD, 100f)
        s.humans.health[s.slot(cold)] = 1f
        val heat = well()
        s.tolerance(heat, Tol.WARMTH_MAX, 0f)
        s.humans.health[s.slot(heat)] = 1f
        val poison = well()
        s.tolerance(poison, Tol.POISON_MAX, 0f)
        s.world.air = s.world.air.copy(poison = 1f)
        s.humans.health[s.slot(poison)] = 1f
        // The others stand the poison in the air
        fun safe(id: Int): Int = id.also { s.tolerance(id, Tol.POISON_MAX, 10f) }
        for (id in listOf(hunger, thirst, cold, heat)) safe(id)
        val sick = safe(well())
        val beaten = safe(well())
        val crushed = safe(well())
        s.humans.hurt(s.slot(crushed), DeathCause.ACCIDENT, 1000f)
        val aged = safe(s.person(age = 120, tile = tile))
        s.humans.maxAgeYears[s.slot(aged)] = 120f
        val unharmed = safe(well())
        s.humans.health[s.slot(unharmed)] = 0f

        val simulation = Simulation(
            s,
            listOf(Harm(sick, beaten), LifecycleSystem(calls)),
            handlers = emptyList(),
            signs = FakeSigns(),
            resources = FakeResources(),
        )
        simulation.step()
        // Suffocation and childbirth need their own worlds: without air everyone would suffocate
        for (cause in listOf(
            DeathCause.HUNGER, DeathCause.THIRST, DeathCause.COLD, DeathCause.HEAT, DeathCause.POISON,
            DeathCause.DISEASE, DeathCause.VIOLENCE, DeathCause.ACCIDENT, DeathCause.AGE, DeathCause.GOD,
        )) {
            assertEquals(1, s.years[0].deaths[cause.ordinal]) { "$cause" }
        }
        assertEquals(0, s.humans.count)
        assertEquals(1, s.chronicle.count { it.kind == EventKind.WORLD_EMPTY })

        // Suffocation
        val choked = well()
        s.world.air = s.world.air.copy(oxygen = 0f, poison = 0f)
        s.humans.health[s.slot(choked)] = 1f
        simulation.step()
        assertEquals(1, s.years[0].deaths[DeathCause.SUFFOCATION.ordinal])

        // Childbirth: 1.2 percent of births
        s.world.air = s.world.air.copy(oxygen = 7f)
        val mothers = List(2000) { safe(well()) }
        for (id in mothers) s.pregnant(id, due = s.tick)
        simulation.step()
        val childbirth = s.years[0].deaths[DeathCause.CHILDBIRTH.ordinal]
        assertTrue(childbirth > 0) { "none of 2000 births" }
    }

    @Test
    fun `the cause is the one that took the most health`() {
        val life = Life()
        val s = life.s
        val id = s.person()
        s.humans.hurt(s.slot(id), DeathCause.DISEASE, 70f)
        s.humans.hurt(s.slot(id), DeathCause.VIOLENCE, 30f)
        life.day()
        assertEquals(DeathCause.DISEASE.name, life.deaths().single().tag)
    }

    @Test
    fun `accidents wound three in four and are likelier at dangerous work`() {
        val life = Life(calmState(side = 64, tree = workTree()))
        val s = life.s
        val miners = List(5000) { s.person(tile = 0) }
        val idle = List(5000) { s.person(tile = 63) }
        fun feed() {
            for (i in 0 until s.humans.count) {
                s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                s.humans.health[i] = 100f
                s.humans.wound[i] = 0f
            }
        }
        var wounded = 0
        var mineAccidents = 0
        var idleAccidents = 0
        repeat(400) {
            feed()
            for (id in miners) {
                val slot = s.humans.slotOf(id)
                if (slot >= 0) s.humans.doing[slot] = Instinct.entries.size.toShort()
            }
            val before = life.events.size
            life.day()
            for (e in life.events.drop(before)) {
                val miner = e.actor in miners
                if (e.kind == EventKind.INJURY) {
                    wounded++
                    assertEquals(DeathCause.ACCIDENT.name, e.tag)
                    assertEquals(-1, e.other)
                }
                if (e.kind == EventKind.INJURY || e.kind == EventKind.DEATH) if (miner) mineAccidents++ else idleAccidents++
            }
        }
        // A few of so many die of age even at 20; every other death here is an accident
        val deaths = life.deaths().filter { it.tag != DeathCause.AGE.name }
        assertTrue(deaths.all { it.tag == DeathCause.ACCIDENT.name }) { deaths.map { it.tag }.toString() }
        assertTrue(mineAccidents > 3 * maxOf(1, idleAccidents)) { "$mineAccidents at mining, $idleAccidents idle" }
        val share = wounded.toFloat() / (wounded + deaths.size)
        assertTrue(share in 0.6f..0.9f) { "$wounded wounds, ${deaths.size} deaths" }
    }

    @Test
    fun `an accident while making powder raises a flash burn and wounds 30 to 80`() {
        val life = Life(calmState(side = 64, tree = workTree()))
        val s = life.s
        repeat(5000) { s.person(sex = Sex.M, tile = 0) }
        var seen = 0
        repeat(1000) {
            for (i in 0 until s.humans.count) {
                s.humans.needs.fill(0f, i * 5, i * 5 + 5)
                s.humans.health[i] = 100f
                s.humans.wound[i] = 0f
                s.humans.doing[i] = (Instinct.entries.size + 3).toShort()
            }
            life.day()
            for (i in 0 until s.humans.count) {
                val wound = s.humans.wound[i]
                if (wound > 0) {
                    assertTrue(wound in 30f..80f)
                    seen++
                }
            }
        }
        assertTrue(seen > 0)
        val flash = game.perpetual.core.contracts.Phenomenon.FLASH_BURN.ordinal
        assertTrue(life.ctx.signs.raised.any { it.second == flash })
    }
}
