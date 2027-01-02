package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.world.addBody
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-HUM-6, the part about water: thirsty people beside water drink (spec 2.3, 4.3). Painted water is `PaintHandler`'s. */
class DrinkingTest {
    private fun SimState.thirsty(thirst: Float = 60f, x: Int = 16, y: Int = 16): Int = person(tile(x, y)) { need(it, Need.THIRST, thirst) }

    private fun SimState.thirst(slot: Int = 0) = humans.need(slot, Need.THIRST)

    private fun SimState.poisoned(slot: Int = 0) = humans.harm[slot * DeathCause.entries.size + DeathCause.POISON.ordinal]

    /** Someone [away] tiles from one tile of this water. */
    private fun beside(away: Int, thirst: Float = 60f, water: SimState.() -> WaterBody): SimState {
        val s = peopleState()
        s.thirsty(thirst)
        s.flow(s.water(), s.tile(16, 16 - away))
        return s
    }

    @Test
    fun `T-HUM-6 thirsty people beside water drink`() {
        for (kind in WaterKind.entries) {
            val s = beside(1) { addBody(kind) }
            Village(s).days(1)
            assertEquals(0f, s.thirst(), "$kind")
            assertEquals(100f, s.humans.health[0])
        }
    }

    @Test
    fun `water within 5 tiles is fetched in passing`() {
        val near = beside(5) { addBody() }
        Village(near).days(1)
        assertEquals(0f, near.thirst())
        val far = beside(6) { addBody() }
        far.tick = 1
        far.humans.busy(0, Purpose.HEALTH, target = far.tile(16, 16))
        Village(far).days(1)
        assertEquals(60f, far.thirst())
    }

    @Test
    fun `they walk to water that is further away, and drink there`() {
        val s = beside(14, thirst = 95f) { addBody() }
        val v = Village(s)
        v.days(3)
        assertEquals(0f, s.thirst())
        assertTrue(s.humans.did(0, 1) >= 1)
    }

    @Test
    fun `salt above 3 does not quench thirst but adds 10`() {
        val salty = beside(1, thirst = 75f) { addBody(salt = 3.1f) }
        Village(salty).days(1)
        assertEquals(85f, salty.thirst())
        val fresh = beside(1, thirst = 75f) { addBody(salt = 3f) }
        Village(fresh).days(1)
        assertEquals(0f, fresh.thirst())
        val calm = beside(1, thirst = 60f) { addBody(salt = 8f) }
        Village(calm).days(1)
        assertEquals(60f, calm.thirst(), "nobody drinks the sea before they must")
    }

    @Test
    fun `drinking costs 20 health for a harm of 1, less where water is cleaned`() {
        val s = beside(1) { addBody(poison = 1.5f, acid = 5f) }
        val harm = 0.08f * 1.5f + 0.05f * 2
        Village(s).days(1)
        assertEquals(20 * harm, s.poisoned(), 1e-3f)
        assertEquals(100 - 20 * harm, s.humans.health[0], 1e-3f)

        val clean = beside(1) { addBody(poison = 1.5f, acid = 5f) }
        val town = clean.contentTown(clean.tile(16, 16))
        clean.humans.settlement[0] = town.id
        clean.person(town.home, town)
        clean.person(town.home, town)
        clean.person(town.home, town)
        town.aid[Aid.CLEANED.ordinal] = 2f
        town.aid[Aid.CLEANING.ordinal] = 3f
        Village(clean).days(1)
        // E 3 cuts three quarters, for two of the four who live there
        assertEquals(20 * harm * (1 - 0.75f * 0.5f), clean.poisoned(), 1e-3f)
    }

    @Test
    fun `poisoned water is drunk only when thirst is great and nothing better is near`() {
        val calm = beside(1, thirst = 60f) { addBody(poison = 5f) }
        Village(calm).days(1)
        assertEquals(60f, calm.thirst())
        val parched = beside(1, thirst = 80f) { addBody(poison = 5f) }
        Village(parched).days(1)
        assertEquals(0f, parched.thirst())
        assertEquals(20 * 0.4f, parched.poisoned(), 1e-3f)
        val choice = beside(1, thirst = 80f) { addBody(poison = 5f) }
        choice.flow(choice.addBody(), choice.tile(12, 16))
        Village(choice).days(1)
        assertEquals(0f, choice.poisoned())
        assertEquals(0f, choice.thirst())
    }

    @Test
    fun `a well and a channel give water`() {
        val well = peopleState { world.moisture.fill(40) }
        well.thirsty()
        well.build(SiteType.WELL, well.tile(18, 16))
        Village(well).days(1)
        assertEquals(0f, well.thirst())
        val channel = peopleState()
        channel.thirsty()
        channel.build(SiteType.CHANNEL, channel.tile(18, 16))
        Village(channel).days(1)
        assertEquals(0f, channel.thirst())
    }

    @Test
    fun `whom bad water hurts on arrival plans again the next day`() {
        val s = beside(9, thirst = 95f) { addBody(poison = 5f) }
        Village(s).days(5)
        assertEquals(0f, s.thirst())
        assertEquals(20 * 0.4f, s.poisoned(), 1e-3f)
    }

    /** A traveller bound for [target], from a town far behind, with sour fresh water 8 tiles ahead. */
    private fun traveller(target: Int, health: Float = 100f): SimState {
        val s = peopleState()
        val town = s.contentTown(s.tile(1, 16))
        s.person(s.tile(18, 16), town) {
            need(it, Need.THIRST, 50f)
            this.health[it] = health
        }
        s.flow(s.addBody(acid = 10f), s.tile(26, 16))
        s.tick = 1
        s.humans.busy(0, Purpose.TRAVEL, target = s.tile(target, 16))
        Village(s).days(1)
        return s
    }

    @Test
    fun `a traveller whom the water hurts on arrival has still made the journey`() {
        val s = traveller(target = 22)
        assertTrue(s.poisoned() >= 5f)
        assertTrue(s.events.any { it.kind == EventKind.JOURNEY })
    }

    @Test
    fun `whom the water kills on the way does nothing more that day`() {
        val s = traveller(target = 30, health = 5f)
        assertEquals(0f, s.humans.health[0])
        assertEquals(-1, s.humans.doing[0].toInt())
    }

    /** Two people in a town 9 tiles from water. */
    private fun dryTown(patch: (Settlement) -> Unit): SimState {
        val s = beside(9) { addBody() }
        val town = s.contentTown(s.tile(16, 16))
        s.humans.settlement[0] = town.id
        s.person(town.home, town)
        patch(town)
        s.tick = 1
        for (slot in 0..1) s.humans.busy(slot, Purpose.HEALTH, target = town.home)
        Village(s).days(1)
        return s
    }

    @Test
    fun `carried water serves as many as it was carried for, from as far as they carry it`() {
        assertEquals(60f, dryTown { }.thirst())
        assertEquals(
            30f,
            dryTown {
                it.aid[Aid.WATER_CARRIED.ordinal] = 1f
                it.aid[Aid.WATER_RANGE.ordinal] = 9f
            }.thirst(),
            1e-3f,
        )
        assertEquals(
            60f,
            dryTown {
                it.aid[Aid.WATER_CARRIED.ordinal] = 10f
                it.aid[Aid.WATER_RANGE.ordinal] = 8f
            }.thirst(),
        )
    }

    @Test
    fun `water in the store is drunk when there is none near`() {
        var town: Settlement? = null
        val s = dryTown {
            it.stock[Good.WATER.ordinal] = 5f
            town = it
        }
        assertEquals(0f, s.thirst())
        assertEquals(4f, town!!.stock[Good.WATER.ordinal])
    }
}
