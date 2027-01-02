package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Storm
import game.perpetual.core.fixtures.makeHuman
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 8.2. */
class DisastersTest {
    private val god = God()
    private val s = god.s
    private val w = s.world
    private val centre = god.tile(30, 30)

    private fun disaster(kind: DisasterKind, radius: Int = 3, tile: Int = centre) = Command.Disaster(kind, tile, radius)

    /** The one event a disaster raises: nobody's doing, with the radius and the place. */
    private fun assertTold(kind: DisasterKind, radius: Int, tile: Int) {
        val event = god.events(EventKind.DISASTER).single()
        assertEquals(kind.name, event.tag)
        assertEquals(-1, event.actor)
        assertEquals(radius, event.other)
        assertEquals(tile, event.tile)
        assertTrue(event.keep)
    }

    /** Ground of material 1, which burns. */
    private fun fuel(vararg tiles: Int) {
        if (w.materials.size == 1) w.materials += Material(1, "Peat", 0, 1f, 0f, 5f, 0f, 5f, FloatArray(Deposit.entries.size))
        for (t in tiles) w.material[t] = 1
    }

    @Test
    fun `T-GOD-1 a storm stays at the place for 3 days`() {
        god.ok(disaster(DisasterKind.STORM, radius = 5))

        val storm = w.storms.single()
        assertEquals(centre, storm.tile)
        assertEquals(5, storm.radius)
        assertEquals(3, storm.daysLeft)
        assertTold(DisasterKind.STORM, 5, centre)
    }

    @Test
    fun `T-GOD-1 a drought covers the whole world for 120 days, whatever the radius`() {
        god.ok(disaster(DisasterKind.DROUGHT, radius = 0, tile = -1))

        assertEquals(120, w.droughtDaysLeft)
        assertTold(DisasterKind.DROUGHT, -1, -1)
    }

    @Test
    fun `T-GOD-1 a flood covers the land of the radius within 3 of water for 5 days`() {
        god.water(god.tile(34, 30))

        god.ok(disaster(DisasterKind.FLOOD, radius = 2))

        // In the radius (28..32) and within 3 of the water at 34
        assertEquals(5, w.floodDays[god.tile(31, 30)].toInt())
        assertEquals(5, w.floodDays[god.tile(32, 28)].toInt())
        assertEquals(0, w.floodDays[god.tile(30, 30)].toInt(), "four from the water")
        assertEquals(0, w.floodDays[god.tile(33, 30)].toInt(), "outside the radius")
        assertEquals(0, w.floodDays[god.tile(34, 30)].toInt(), "water")
        assertEquals(10, w.floodDays.count { it > 0 })
        assertTold(DisasterKind.FLOOD, 2, centre)
    }

    @Test
    fun `T-GOD-1 a fire lights every tile of the radius that can burn, as a natural fire`() {
        val lit = intArrayOf(centre, god.tile(31, 31))
        val far = god.tile(40, 30)
        fuel(*lit, far)

        god.ok(disaster(DisasterKind.FIRE, radius = 2))

        assertTrue(lit.all { w.fireDays[it] > 0 && w.litByPerson[it].toInt() == 0 })
        assertEquals(2, w.fireDays.count { it > 0 })
        assertTold(DisasterKind.FIRE, 2, centre)
    }

    @Test
    fun `T-GOD-1 a disease is a new strain that up to 5 people in the radius catch`() {
        val near = List(8) { s.makeHuman { slot -> tile[slot] = centre } }
        val far = s.makeHuman { slot -> tile[slot] = god.tile(50, 50) }

        god.ok(disaster(DisasterKind.DISEASE))

        val strain = s.strains.filterNotNull().single()
        val sick = near.filter { s.humans.infection[s.humans.slotOf(it)].toInt() == strain.slot }
        assertEquals(5, sick.size)
        assertEquals(-1, s.humans.infection[s.humans.slotOf(far)].toInt())
        assertTold(DisasterKind.DISEASE, 3, centre)
    }

    @Test
    fun `T-GOD-1 calm ends storms and drought and puts out the fires in the radius`() {
        val near = god.tile(31, 30)
        val far = god.tile(50, 50)
        w.storms += Storm(god.tile(36, 30), 4, 2)
        w.storms += Storm(far, 2, 2)
        w.droughtDaysLeft = 50
        w.fireDays[near] = 4
        w.litByPerson[near] = 1
        w.fireDays[far] = 4

        god.ok(disaster(DisasterKind.CALM))

        assertEquals(listOf(far), w.storms.map { it.tile }, "a storm that reaches into the radius ends")
        assertEquals(0, w.droughtDaysLeft)
        assertEquals(0, w.fireDays[near].toInt())
        assertEquals(0, w.litByPerson[near].toInt())
        assertEquals(4, w.fireDays[far].toInt())
        assertTold(DisasterKind.CALM, 3, centre)
    }

    @Test
    fun `T-GOD-1 a disaster is refused off the map or with a radius outside 1 to 20`() {
        god.refused(Refusal.OUT_OF_MAP, disaster(DisasterKind.STORM, tile = -1))
        god.refused(Refusal.OUT_OF_MAP, disaster(DisasterKind.FIRE, tile = w.tiles))
        for (radius in intArrayOf(0, 21, -1)) god.refused(Refusal.VALUE_OUT_OF_RANGE, disaster(DisasterKind.STORM, radius))
        god.ok(disaster(DisasterKind.STORM, 1))
        god.ok(disaster(DisasterKind.STORM, 20))
    }

    @Test
    fun `T-GOD-1 a flood, fire, disease or calm with nothing to affect is refused`() {
        god.water(god.tile(50, 50))
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.FLOOD))
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.FIRE))
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.DISEASE))
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.CALM))
        // Burning already, and sick already, is nothing to do either
        fuel(centre)
        god.ok(disaster(DisasterKind.FIRE))
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.FIRE))
        s.makeHuman { slot ->
            tile[slot] = centre
            infection[slot] = 0
        }
        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.DISEASE))
    }

    @Test
    fun `T-GOD-1 no fire is lit with too little oxygen`() {
        fuel(centre)
        w.air = w.air.copy(oxygen = 4.9f)

        god.refused(Refusal.NO_OXYGEN_FOR_FIRE, disaster(DisasterKind.FIRE))
    }

    @Test
    fun `T-GOD-1 a disease is refused while all 8 strains are in use`() {
        s.makeHuman { slot -> tile[slot] = centre }
        repeat(8) { game.perpetual.core.humans.startStrain(s, god.ctx.rng(game.perpetual.core.contracts.Stream.DISEASE)) }

        god.refused(Refusal.LIMIT_REACHED, disaster(DisasterKind.DISEASE))
    }

    @Test
    fun `a person who is away catches nothing`() {
        s.makeHuman { slot ->
            tile[slot] = centre
            awayUntil[slot] = 100
        }

        god.refused(Refusal.NOTHING_TO_AFFECT, disaster(DisasterKind.DISEASE))
    }
}
