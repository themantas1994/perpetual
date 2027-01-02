package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeHuman
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Spec 8.1, the commands about one person. */
class PeopleCommandsTest {
    private val god = God()
    private val s = god.s
    private val h = s.humans

    private fun place(tile: Int = god.tile(3, 3), age: Float = 30f, perpetual: Boolean = false, sex: Sex = Sex.F) =
        god.ok(Command.PlaceHuman(tile, sex, age, perpetual)).newId

    private fun slot(id: Int) = h.slotOf(id)

    // PlaceHuman

    @Test
    fun `T-GOD-1 PlaceHuman makes a new person with random genes and no knowledge`() {
        val id = place(age = 30f, sex = Sex.M)
        val slot = slot(id)

        assertEquals(god.tile(3, 3), h.tile[slot])
        assertEquals(Sex.M.ordinal, h.sex[slot].toInt())
        assertEquals(s.tick - 30 * 365, h.bornTick[slot])
        assertEquals(-1, h.soul[slot])
        assertEquals(-1, h.mother[slot])
        assertEquals(100f, h.health[slot])
        assertEquals(3f, h.tolerance[slot * 5 + Tol.OXYGEN_MIN.ordinal])
        assertTrue(h.maxAgeYears[slot] in 108f..132f)
        assertTrue(h.name[slot]!!.isNotEmpty())
        assertTrue((0 until 6).all { h.known[slot * 6 + it] == 0L })
        assertEquals(0, s.unborn, "the reserved place was used")

        val other = place()
        assertNotEquals(h.traits[slot(id) * 8], h.traits[slot(other) * 8])
        assertNotEquals(h.name[slot(id)], h.name[slot(other)])
    }

    @Test
    fun `T-PER-1 a placed Perpetual is an adult aged 20 with a new soul`() {
        val id = place(age = 44f, perpetual = true)

        assertEquals(s.tick - 20 * 365, h.bornTick[slot(id)])
        val soul = s.souls.single()
        assertEquals(soul.id, h.soul[slot(id)])
        assertEquals(h.name[slot(id)], soul.firstName)
        assertTrue(s.soulQueue.isEmpty())
    }

    @Test
    fun `T-GOD-1 PlaceHuman is refused off the map, on water, out of the age range and at the limit`() {
        val t = god.tile(3, 3)
        god.refused(Refusal.OUT_OF_MAP, Command.PlaceHuman(-1, Sex.F, 30f, false))
        god.refused(Refusal.OUT_OF_MAP, Command.PlaceHuman(s.world.tiles, Sex.F, 30f, false))
        for (age in floatArrayOf(-0.1f, 100.5f, Float.NaN)) {
            god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.PlaceHuman(t, Sex.F, age, false))
        }
        god.water(god.tile(9, 9))
        god.refused(Refusal.ON_WATER, Command.PlaceHuman(god.tile(9, 9), Sex.F, 30f, false))
        s.unborn = Limits.MAX_HUMANS
        god.refused(Refusal.HUMAN_LIMIT, Command.PlaceHuman(t, Sex.F, 30f, false))
    }

    @Test
    fun `PlaceHuman takes the ages at both ends and the last free place`() {
        s.unborn = Limits.MAX_HUMANS - 2
        place(age = 0f)
        place(age = 100f)

        god.refused(Refusal.HUMAN_LIMIT, Command.PlaceHuman(0, Sex.F, 30f, false))
    }

    // EditHuman

    @Test
    fun `T-GOD-1 EditHuman changes what the patch names and nothing else`() {
        val id = s.makeHuman()
        val slot = slot(id)
        val to = god.tile(2, 7)

        god.ok(
            Command.EditHuman(
                id,
                HumanPatch(
                    name = " Ireka ",
                    tile = to,
                    health = 40f,
                    needs = mapOf(Need.HUNGER to 70f),
                    traits = mapOf(Trait.CURIOSITY to 0.9f),
                    tolerance = mapOf(Tol.SALT_MAX to 6f),
                    maxAgeYears = 130f,
                    ageYears = 50f,
                    wound = 25f,
                ),
            ),
        )

        assertEquals("Ireka", h.name[slot])
        assertEquals(to, h.tile[slot])
        assertEquals(40f, h.health[slot])
        assertEquals(70f, h.needs[slot * 5 + Need.HUNGER.ordinal])
        assertEquals(0f, h.needs[slot * 5 + Need.THIRST.ordinal])
        assertEquals(0.9f, h.traits[slot * 8 + Trait.CURIOSITY.ordinal])
        assertEquals(0.5f, h.traits[slot * 8 + Trait.STRENGTH.ordinal])
        assertEquals(6f, h.tolerance[slot * 5 + Tol.SALT_MAX.ordinal])
        assertEquals(130f, h.maxAgeYears[slot])
        assertEquals(s.tick - 50 * 365, h.bornTick[slot])
        assertEquals(25f, h.wound[slot])

        god.ok(Command.EditHuman(id, HumanPatch()))
        assertEquals("Ireka", h.name[slot])
        assertEquals(40f, h.health[slot])
    }

    @Test
    fun `health taken by the player counts as the player's doing`() {
        val id = s.makeHuman()
        val slot = slot(id)
        h.hurt(slot, DeathCause.HUNGER, 20f)

        god.ok(Command.EditHuman(id, HumanPatch(health = 0f)))

        val harm = DeathCause.entries.size * slot
        assertEquals(80f, h.harm[harm + DeathCause.GOD.ordinal])
        assertEquals(0f, h.health[slot])
    }

    @Test
    fun `a name another living person has gets a number`() {
        val first = s.makeHuman { name[it] = "Tamu" }
        val second = s.makeHuman()

        god.ok(Command.EditHuman(second, HumanPatch(name = "Tamu")))
        god.ok(Command.EditHuman(first, HumanPatch(name = "Tamu")))

        assertEquals("Tamu 2", h.name[slot(second)])
        assertEquals("Tamu", h.name[slot(first)], "their own name is not taken by them")
    }

    @Test
    fun `a name that is taken gets that of a living parent first`() {
        val god = God()
        val s = god.s
        val mother = s.makeHuman { name[it] = "Ireka" }
        val child = s.makeHuman { this.mother[it] = mother }
        s.makeHuman { name[it] = "Tamu" }
        god.ok(Command.EditHuman(child, HumanPatch(name = "Tamu")))
        assertEquals("Tamu of Ireka", s.humans.name[s.humans.slotOf(child)])
        s.makeHuman { name[it] = "Ona" }
        s.makeHuman { name[it] = "Ona of Ireka" }
        god.ok(Command.EditHuman(child, HumanPatch(name = "Ona")))
        assertEquals("Ona 2", s.humans.name[s.humans.slotOf(child)])
    }

    @Test
    fun `whoever is put somewhere else plans anew, and the dead have no memories to edit`() {
        val god = God()
        val s = god.s
        val id = s.makeHuman { purpose[it] = 3 }
        god.ok(Command.EditHuman(id, HumanPatch(name = "Ona")))
        assertEquals(3, s.humans.purpose[0].toInt())
        god.ok(Command.EditHuman(id, HumanPatch(tile = god.tile(3, 3))))
        assertEquals(-1, s.humans.purpose[0].toInt())

        s.minds.getValue(id).memories += Memory(0, EventKind.JOURNEY, -1, 0, null, 10, 30f)
        god.ok(Command.Kill(id))
        assertTrue(id in s.minds, "until MemorySystem has run")
        god.refused(Refusal.NOT_FOUND, Command.EditMemory(id, 0))
    }

    @Test
    fun `T-GOD-1 EditHuman is refused for nobody, a bad value, water and an empty name`() {
        val id = s.makeHuman()
        god.refused(Refusal.NOT_FOUND, Command.EditHuman(999, HumanPatch(health = 1f)))
        val bad = listOf(
            HumanPatch(tile = -1),
            HumanPatch(tile = s.world.tiles),
            HumanPatch(health = 101f),
            HumanPatch(health = Float.NaN),
            HumanPatch(needs = mapOf(Need.COLD to -1f)),
            HumanPatch(traits = mapOf(Trait.TEMPER to 1.1f)),
            HumanPatch(tolerance = mapOf(Tol.POISON_MAX to 11f)),
            HumanPatch(tolerance = mapOf(Tol.WARMTH_MIN to 9f)),
            HumanPatch(maxAgeYears = 107f),
            HumanPatch(maxAgeYears = 133f),
            HumanPatch(ageYears = -1f),
            HumanPatch(ageYears = 120f),
            HumanPatch(maxAgeYears = 110f, ageYears = 111f),
            HumanPatch(wound = 101f),
            // One good value does not carry a bad one
            HumanPatch(name = "Ona", health = -5f),
        )
        for (patch in bad) god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditHuman(id, patch))
        god.water(god.tile(9, 9))
        god.refused(Refusal.ON_WATER, Command.EditHuman(id, HumanPatch(tile = god.tile(9, 9))))
        god.refused(Refusal.NAME_EMPTY, Command.EditHuman(id, HumanPatch(name = "  ")))
    }

    @Test
    fun `the maximum age cannot go under the age somebody has`() {
        val id = s.makeHuman()
        h.bornTick[slot(id)] = s.tick - 115 * 365

        god.refused(Refusal.VALUE_OUT_OF_RANGE, Command.EditHuman(id, HumanPatch(maxAgeYears = 115f)))
        god.ok(Command.EditHuman(id, HumanPatch(maxAgeYears = 116f)))
        god.ok(Command.EditHuman(id, HumanPatch(health = 50f)))
    }

    // GrantNode and ForgetNode

    @Test
    fun `T-GOD-1 GrantNode and ForgetNode ask the knowledge part`() {
        val id = s.makeHuman()

        god.ok(Command.GrantNode(id, 3))
        god.ok(Command.ForgetNode(id, 3))

        assertEquals(listOf("grant $id 3", "forget $id 3"), god.knowledge.calls)
    }

    @Test
    fun `T-GOD-1 GrantNode is refused for nobody, an unknown node and a known one`() {
        val id = s.makeHuman()
        god.refused(Refusal.NOT_FOUND, Command.GrantNode(999, 0))
        god.refused(Refusal.UNKNOWN_NODE, Command.GrantNode(id, -1))
        god.refused(Refusal.UNKNOWN_NODE, Command.GrantNode(id, s.tree.nodes.size))
        god.ok(Command.GrantNode(id, 2))
        god.refused(Refusal.ALREADY_KNOWN, Command.GrantNode(id, 2))
        assertEquals(listOf("grant $id 2"), god.knowledge.calls)
    }

    @Test
    fun `T-GOD-1 ForgetNode is refused for nobody, an unknown node and one not known`() {
        val id = s.makeHuman()
        god.refused(Refusal.NOT_FOUND, Command.ForgetNode(999, 0))
        god.refused(Refusal.UNKNOWN_NODE, Command.ForgetNode(id, s.tree.nodes.size))
        god.refused(Refusal.NOT_KNOWN, Command.ForgetNode(id, 2))
        assertTrue(god.knowledge.calls.isEmpty())
    }

    // EditMemory

    @Test
    fun `T-GOD-1 EditMemory deletes one memory`() {
        val id = s.makeHuman()
        val memories = s.minds.getValue(id).memories
        repeat(3) { memories += Memory(it, EventKind.FIRST_SIGHT, -1, 0, "sparks", 1, 10f) }

        god.ok(Command.EditMemory(id, 1))

        assertEquals(listOf(0, 2), memories.map { it.tick })
    }

    @Test
    fun `T-GOD-1 EditMemory is refused for nobody and for a memory that is not there`() {
        val id = s.makeHuman()
        god.refused(Refusal.NOT_FOUND, Command.EditMemory(999, 0))
        god.refused(Refusal.NOT_FOUND, Command.EditMemory(id, 0))
        god.refused(Refusal.NOT_FOUND, Command.EditMemory(id, -1))
    }

    // Heal

    @Test
    fun `T-GOD-1 Heal gives full health and takes away needs, infection and wounds`() {
        val id = s.makeHuman()
        val slot = slot(id)
        h.hurt(slot, DeathCause.DISEASE, 60f)
        h.needs.fill(90f, slot * 5, slot * 5 + 5)
        h.infection[slot] = 2
        h.infectionDays[slot] = 9
        h.treated[slot] = 3f
        h.wound[slot] = 50f

        god.ok(Command.Heal(id))

        assertEquals(100f, h.health[slot])
        assertTrue((slot * 5 until slot * 5 + 5).all { h.needs[it] == 0f })
        assertEquals(-1, h.infection[slot].toInt())
        assertEquals(0, h.infectionDays[slot].toInt())
        assertEquals(0f, h.treated[slot])
        assertEquals(0f, h.wound[slot])
        assertEquals(0f, h.harm[slot * DeathCause.entries.size + DeathCause.DISEASE.ordinal], "old harm names no later death")
    }

    @Test
    fun `T-GOD-1 Heal is refused for nobody`() {
        god.refused(Refusal.NOT_FOUND, Command.Heal(999))
    }

    // Kill

    @Test
    fun `T-GOD-1 Kill ends a life by GOD`() {
        val id = s.makeHuman()

        god.ok(Command.Kill(id))

        assertEquals(0, h.count)
        val death = god.events(EventKind.DEATH).single()
        assertEquals(id, death.actor)
        assertEquals(DeathCause.GOD.name, death.tag)
    }

    @Test
    fun `a killed Perpetual's soul waits`() {
        val id = place(perpetual = true)
        val soul = s.souls.single()

        god.ok(Command.Kill(id))

        assertEquals(listOf(soul.id), s.soulQueue.toList())
        assertEquals(DeathCause.GOD, soul.pastLives.single().cause)
    }

    @Test
    fun `T-GOD-1 Kill is refused for nobody`() {
        god.refused(Refusal.NOT_FOUND, Command.Kill(999))
    }

    // SetPerpetual and RemoveSoul

    @Test
    fun `T-GOD-1 SetPerpetual gives and takes a soul`() {
        val id = s.makeHuman()

        god.ok(Command.SetPerpetual(id, true))
        assertEquals(s.souls.single().id, h.soul[slot(id)])

        god.ok(Command.SetPerpetual(id, false))
        assertEquals(-1, h.soul[slot(id)])
        assertTrue(s.souls.isEmpty())
    }

    @Test
    fun `T-GOD-1 SetPerpetual is refused for nobody and for what already is`() {
        val id = s.makeHuman()
        god.refused(Refusal.NOT_FOUND, Command.SetPerpetual(999, true))
        god.refused(Refusal.ALREADY_SET, Command.SetPerpetual(id, false))
        god.ok(Command.SetPerpetual(id, true))
        god.refused(Refusal.ALREADY_SET, Command.SetPerpetual(id, true))
    }

    @Test
    fun `T-PER-1 removing a waiting soul deletes it`() {
        val first = place(perpetual = true)
        val second = place(perpetual = true)
        val souls = s.souls.map { it.id }
        god.ok(Command.Kill(first))
        god.ok(Command.Kill(second))

        god.ok(Command.RemoveSoul(souls[0]))

        assertEquals(listOf(souls[1]), s.souls.map { it.id })
        assertEquals(listOf(souls[1]), s.soulQueue.toList())
    }

    @Test
    fun `T-GOD-1 RemoveSoul is refused for an unknown soul and one that is not waiting`() {
        place(perpetual = true)
        god.refused(Refusal.NOT_FOUND, Command.RemoveSoul(999))
        god.refused(Refusal.SOUL_NOT_WAITING, Command.RemoveSoul(s.souls.single().id))
        assertFalse(s.souls.isEmpty())
    }
}
