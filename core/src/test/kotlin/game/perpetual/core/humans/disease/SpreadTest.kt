package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Who catches what (spec 4.13). */
class SpreadTest {
    /** [sick] carriers of strain 0 and one person who may catch it, all in one settlement. Returns the chances asked for them. */
    private fun chances(
        sick: Int = 1,
        route: Route = Route.CONTACT,
        tree: TechTree = fixtureTree,
        patch: SimState.(slot: Int) -> Unit = {},
    ): List<Float> {
        val s = makeState(tree = tree)
        s.addStrain(route = route, spread = 0.2f, lethality = 0.001f, days = 30)
        val town = s.addTown()
        val carriers = s.addMembers(town, sick)
        val well = s.addMembers(town, 1).single()
        for (slot in carriers) infect(s, slot, 0)
        s.patch(well)
        val rng = ScriptRng()
        DiseaseSystem().update(s, ScriptContext(s, rng))
        // The sick are asked for their death first; a new strain may be asked for after
        return rng.asked.drop(sick).filter { it > 0.0005f }
    }

    @Test
    fun `the chance grows with the sick contacts, five at most`() {
        assertEquals(0.2f, chances(sick = 1).first(), 1e-6f)
        assertEquals(1 - 0.8f * 0.8f * 0.8f, chances(sick = 3).first(), 1e-6f)
        assertEquals(1 - 0.8f * 0.8f * 0.8f * 0.8f * 0.8f, chances(sick = 5).first(), 1e-6f)
        assertEquals(chances(sick = 5).first(), chances(sick = 9).first(), 1e-6f)
    }

    @Test
    fun `contacts come from the same block only`() {
        assertEquals(emptyList<Float>(), chances { slot -> humans.tile[slot] = 0 })
    }

    @Test
    fun `prevention in the settlement lowers the chance`() {
        val p = chances { settlements[0].aid[Aid.PREVENTION.ordinal] = 4f }.first()
        assertEquals(0.2f / 1.6f, p, 1e-6f)
    }

    @Test
    fun `clean water lowers the chance of water-borne disease for those it covers`() {
        val p = chances(route = Route.WATER) {
            // 2 people live here and 1 is covered: half the effect of 1 - 1 over (1 + 3)
            settlements[0].aid[Aid.CLEANED.ordinal] = 1f
            settlements[0].aid[Aid.CLEANING.ordinal] = 3f
        }.first()
        assertEquals(0.2f * (1 - 0.75f * 0.5f), p, 1e-6f)
        val other = chances(route = Route.CONTACT) {
            settlements[0].aid[Aid.CLEANED.ordinal] = 2f
            settlements[0].aid[Aid.CLEANING.ordinal] = 3f
        }.first()
        assertEquals(0.2f, other, 1e-6f)
    }

    @Test
    fun `milkers catch animal strains half as often, and only those`() {
        val milk = ActionDef(6, "milk", Purpose.FOOD, Mode.HERD, tier = 1, givenBy = 0)
        val tree = TechTree(fixtureTree.nodes, fixtureTree.actions + milk, fixtureTree.phenomena, 2)
        fun milked(s: SimState, slot: Int) {
            s.humans.did[slot * (Instinct.entries.size + tree.actions.size) + Instinct.entries.size + milk.index] = 1
        }
        assertEquals(0.1f, chances(route = Route.ANIMAL, tree = tree) { slot -> milked(this, slot) }.first(), 1e-6f)
        assertEquals(0.2f, chances(route = Route.CONTACT, tree = tree) { slot -> milked(this, slot) }.first(), 1e-6f)
        assertEquals(0.2f, chances(route = Route.ANIMAL, tree = tree).first(), 1e-6f)
    }

    @Test
    fun `the immune, the away and the dead neither catch nor pass it on`() {
        assertEquals(emptyList<Float>(), chances { slot -> humans.immuneUntil[slot * 8] = tick + 1 })
        assertEquals(emptyList<Float>(), chances { slot -> humans.awayUntil[slot] = tick + 1 })
        assertEquals(emptyList<Float>(), chances { slot -> humans.health[slot] = 0f })
        assertEquals(emptyList<Float>(), chances { humans.awayUntil[0] = tick + 1 })
        assertEquals(emptyList<Float>(), chances { humans.health[0] = 0f })
    }

    @Test
    fun `whoever catches it today passes it on only from tomorrow`() {
        val s = makeState()
        s.addStrain(spread = 0.4f, days = 30)
        infect(s, s.humans.slotOf(s.makeHuman { tile[it] = 0 }), 0)
        val near = s.humans.slotOf(s.makeHuman { tile[it] = 1 })
        val far = s.humans.slotOf(s.makeHuman { tile[it] = 8 })
        DiseaseSystem().update(s, ScriptContext(s, ScriptRng { it > 0.1f }))
        assertTrue(s.humans.infection[near] >= 0)
        assertEquals(-1, s.humans.infection[far].toInt())
    }
}
