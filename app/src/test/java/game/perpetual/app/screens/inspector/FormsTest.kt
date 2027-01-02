package game.perpetual.app.screens.inspector

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private inline fun <reified T : Command> Form.send(vararg values: Pair<String, Any>): T {
    val outcome = outcome(mapOf(*values))
    return assertInstanceOf(T::class.java, assertInstanceOf(Outcome.Send::class.java, outcome).command)
}

private fun SimState.animal(): Int {
    animalSpecies +=
        AnimalSpecies(0, "Deer", -1, IntArray(0), IntArray(0), 5f, 2f, 3, 1, 200, 300, 4000, Habitat.LAND, false, 0.1f, FloatArray(5))
    val id = nextId++
    val slot = animals.add(id)
    animals.tile[slot] = 20
    animals.health[slot] = 70f
    animals.bornTick[slot] = -400
    return id
}

private fun SimState.town(): Int {
    val id = nextId++
    settlements += Settlement(id, "Riverside", 0, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 10f)
    return id
}

/** Each editable field of spec 8.1 is in a form and comes through to the command. */
class FormsTest {
    @Test
    fun `every field of a person reaches the command`() {
        val s = makeState()
        val id = s.makeHuman { slot -> tile[slot] = 17 }
        val form = checkNotNull(humanForm(s, id))
        val values = ArrayList<Pair<String, Any>>()
        values += "name" to "Iri"
        values += "x" to "3"
        values += "y" to "2"
        values += "age" to "30,5"
        values += "maxAge" to 130f
        values += "health" to 40f
        values += "wound" to 10f
        for (need in Need.entries) values += "need${need.name}" to 20f
        for (trait in Trait.entries) values += "trait${trait.name}" to 80f
        for (tol in Tol.entries) values += "tol${tol.name}" to 2f

        val command = form.send<Command.EditHuman>(*values.toTypedArray())

        assertEquals(id, command.id)
        val patch = command.patch
        assertEquals("Iri", patch.name)
        assertEquals(2 * 16 + 3, patch.tile)
        assertEquals(30.5f, patch.ageYears)
        assertEquals(130f, patch.maxAgeYears)
        assertEquals(40f, patch.health)
        assertEquals(10f, patch.wound)
        assertEquals(Need.entries.associateWith { 20f }, patch.needs)
        assertEquals(Trait.entries.associateWith { 0.8f }, patch.traits)
        assertEquals(Tol.entries.associateWith { 2f }, patch.tolerance)
        // Each of the fields above is a field of the form, and there is no other
        assertEquals(values.map { it.first }.toSet(), form.fields.map { it.id }.toSet())
    }

    @Test
    fun `only what was changed is sent`() {
        val s = makeState()
        val id = s.makeHuman()
        val form = checkNotNull(humanForm(s, id))

        assertEquals(Outcome.Unchanged, form.outcome(emptyMap()))
        // Touched but left as it was
        assertEquals(Outcome.Unchanged, form.outcome(mapOf("health" to 100f, "name" to "Person $id")))
        val patch = form.send<Command.EditHuman>("health" to 5f).patch
        assertNull(patch.name)
        assertNull(patch.tile)
        assertNull(patch.ageYears)
        assertEquals(emptyMap<Need, Float>(), patch.needs)
    }

    @Test
    fun `a text that is no number or a place off the map is not sent`() {
        val s = makeState()
        val form = checkNotNull(humanForm(s, s.makeHuman()))

        for (values in listOf("age" to "old", "x" to "16", "y" to "-1", "x" to "1.5", "age" to "")) {
            assertEquals(Outcome.NotANumber, form.outcome(mapOf(values)), "$values")
        }
    }

    @Test
    fun `nobody has no form`() {
        val s = makeState()
        assertNull(humanForm(s, 99))
        assertNull(animalForm(s, 99))
        assertNull(settlementForm(s, 99))
        assertNull(waterForm(s, 0))
    }

    @Test
    fun `every field of an animal reaches the command`() {
        val s = makeState()
        val town = s.town()
        val id = s.animal()
        val form = checkNotNull(animalForm(s, id))

        val values = listOf("health" to 50f, "energy" to 60f, "age" to "500", "x" to "1", "y" to "1", "owner" to town) +
            Tol.entries.map { "tol${it.name}" to 3f }
        val command = form.send<Command.EditAnimal>(*values.toTypedArray())

        assertEquals(id, command.id)
        assertEquals(50f, command.patch.health)
        assertEquals(60f, command.patch.energy)
        assertEquals(500, command.patch.ageDays)
        assertEquals(17, command.patch.tile)
        assertEquals(town, command.patch.tameOwner)
        assertEquals(Tol.entries.associateWith { 3f }, command.patch.tolerance)
        assertEquals(values.map { it.first }.toSet(), form.fields.map { it.id }.toSet())
    }

    @Test
    fun `a settlement's name, every good and order reach the command`() {
        val s = makeState()
        val id = s.town()
        val form = checkNotNull(settlementForm(s, id))

        val goods = Good.entries.map { "good${it.name}" to "7" }
        val command = form.send<Command.EditSettlement>(*(goods + ("name" to "Hill") + ("order" to 90f)).toTypedArray())

        assertEquals(id, command.id)
        assertEquals("Hill", command.patch.name)
        assertEquals(90f, command.patch.order)
        assertEquals(Good.entries.associateWith { 7f }, command.patch.stock)
    }

    @Test
    fun `a body of water is sent whole, with what was changed`() {
        val s = makeState()
        s.world.bodies += WaterBody(1, "Long water", WaterKind.RIVER, 1f, 2f, 3f, 4f, emptyDays = 5)
        s.world.water[0] = 1
        val form = checkNotNull(waterForm(s, 0))

        assertEquals(Outcome.Unchanged, form.outcome(emptyMap()))
        val body = form.send<Command.EditWater>("kind" to WaterKind.SEA.ordinal, "salt" to 8f).body
        assertEquals(1, body.id)
        assertEquals("Long water", body.name)
        assertEquals(WaterKind.SEA, body.kind)
        assertEquals(listOf(8f, 2f, 3f, 4f), listOf(body.salt, body.poison, body.acid, body.nourishment))
        assertEquals(5, body.emptyDays)
        val other = form.send<Command.EditWater>("name" to "New", "poison" to 0f, "acid" to 1f, "nourishment" to 9f).body
        assertEquals("New", other.name)
        assertEquals(listOf(1f, 0f, 1f, 9f), listOf(other.salt, other.poison, other.acid, other.nourishment))
    }

    @Test
    fun `a site's type, level and condition reach the command`() {
        val s = makeState()
        val form = siteForm(s, 4)

        // Without a building, its level and condition mean nothing
        assertEquals(Outcome.Unchanged, form.outcome(mapOf("level" to 3f)))
        val made = form.send<Command.EditSite>("type" to SiteType.WELL.ordinal)
        assertEquals(listOf(4, 1, 100), listOf(made.tile, made.level, made.condition))
        assertEquals(SiteType.WELL, made.type)

        s.world.siteType[4] = SiteType.HUT.ordinal.toByte()
        s.world.siteLevel[4] = 2
        s.world.siteCondition[4] = 50
        val changed = siteForm(s, 4).send<Command.EditSite>("level" to 6f, "condition" to 20f)
        assertEquals(SiteType.HUT, changed.type)
        assertEquals(listOf(6, 20), listOf(changed.level, changed.condition))
    }

    @Test
    fun `what was not touched is what it is when the form is sent, not when it was opened`() {
        val s = makeState()
        s.world.siteType[4] = SiteType.HUT.ordinal.toByte()
        s.world.siteLevel[4] = 2
        s.world.siteCondition[4] = 90
        val opened = siteForm(s, 4)
        // The world goes on meanwhile
        s.world.siteType[4] = SiteType.HOUSE.ordinal.toByte()
        s.world.siteCondition[4] = 60
        // The level was moved, the condition touched and put back
        val changed = opened.changed(mapOf("level" to 6f, "condition" to 90f))
        val command = opened.again!!(s)!!.outcome(changed).let { (it as Outcome.Send).command as Command.EditSite }
        assertEquals(listOf(SiteType.HOUSE, 6, 60), listOf(command.type, command.level, command.condition))
    }

    @Test
    fun `ground values are set once without hold`() {
        val s = makeState()
        val form = groundForm(s, 3)

        assertEquals(Outcome.Unchanged, form.outcome(emptyMap()))
        val command = form.send<Command.EditTile>("moisture" to 60f, "fatigue" to 10f, "pollution" to 5f)
        assertEquals(listOf(60, 10, 5), listOf(command.moisture, command.fatigue, command.taint))
        assertEquals(false, command.hold)
    }

    @Test
    fun `hold keeps the edited values and those held already`() {
        val s = makeState()
        s.world.fatigue[3] = 30
        val edited = groundForm(s, 3).send<Command.EditTile>("moisture" to 60f, "hold" to true)
        assertEquals(true, edited.hold)
        assertEquals(60, edited.moisture)
        assertNull(edited.fatigue)

        s.world.holds += TileHold(3, null, 30, null)
        val more = groundForm(s, 3).send<Command.EditTile>("moisture" to 60f)
        assertEquals(listOf(60, 30, null), listOf(more.moisture, more.fatigue, more.taint))
        assertEquals(true, more.hold)

        val released = groundForm(s, 3).send<Command.EditTile>("hold" to false)
        assertEquals(false, released.hold)
        assertNull(released.moisture)
        assertNull(released.fatigue)
    }

    @Test
    fun `hold with nothing changed holds the tile as it is`() {
        val s = makeState()
        s.world.moisture[3] = 40

        val command = groundForm(s, 3).send<Command.EditTile>("hold" to true)

        assertEquals(listOf(40, 0, 0), listOf(command.moisture, command.fatigue, command.taint))
    }
}
