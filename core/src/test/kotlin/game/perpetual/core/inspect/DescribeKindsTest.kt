package game.perpetual.core.inspect

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Tol
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private fun InspectView.rows(key: String): List<Row> = sections.firstOrNull { it.first == key }?.second.orEmpty()

private fun InspectView.value(section: String, label: String): String? =
    rows(section).filterIsInstance<Row.Value>().firstOrNull { it.label == label }?.value

private fun InspectView.links(section: String): List<Row.Link> = rows(section).filterIsInstance<Row.Link>()

private fun SimState.know(id: Int, node: Int, skill: Int) {
    val slot = humans.slotOf(id)
    humans.known[slot * 6 + node / 64] = humans.known[slot * 6 + node / 64] or (1L shl (node % 64))
    humans.skill[slot * tree.nodes.size + node] = skill.toByte()
}

private fun SimState.town(home: Int): Settlement {
    val town = Settlement(nextId++, "Riverside", home, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 10f)
    settlements += town
    return town
}

private fun SimState.deer(tile: Int): Int {
    if (animalSpecies.isEmpty()) {
        animalSpecies +=
            AnimalSpecies(0, "Deer", -1, IntArray(0), IntArray(0), 5f, 2f, 3, 1, 200, 300, 4000, Habitat.LAND, false, 0.1f, FloatArray(5))
    }
    val id = nextId++
    val slot = animals.add(id)
    animals.tile[slot] = tile
    animals.health[slot] = 80f
    animals.energy[slot] = 60f
    animals.bornTick[slot] = tick - 400
    return id
}

class DescribeKindsTest {
    @Test
    fun `a person shows body, needs, traits, appearance and limits`() {
        val s = makeState()
        s.tick = 4000
        val id = s.makeHuman()
        val slot = s.humans.slotOf(id)
        s.humans.needs[slot * 5] = 40f
        s.humans.tolerance[slot * 5 + Tol.SALT_MAX.ordinal] = 4f
        val view = describe(s, Ref.Human(id))

        assertFalse(view.gone)
        assertEquals("Person $id", view.title)
        assertEquals("female", view.value("about", "sex"))
        assertEquals((20 * 365).toString(), view.value("about", "age"))
        assertTrue(Row.Bar("health", 100f, 100f) in view.rows("about"))
        assertEquals(Ref.Tile(s.humans.tile[slot]), view.links("about").first { it.label == "place" }.ref)
        assertTrue(Row.Bar("hunger", 40f, 100f) in view.rows("needs"))
        assertTrue(Row.Bar("curiosity", 50f, 100f) in view.rows("traits"))
        assertEquals(6, view.rows("appearance").size)
        assertEquals("skin_medium", view.value("appearance", "lookSkin"))
        assertEquals("120", view.value("limits", "oldest"))
        assertTrue(Row.Bar("saltMax", 4f, 10f) in view.rows("limits"))
    }

    @Test
    fun `a person shows what they are doing and why`() {
        val s = makeState()
        val id = s.makeHuman()
        val slot = s.humans.slotOf(id)
        s.humans.doing[slot] = (11 + 4).toShort()
        s.humans.purpose[slot] = 2
        var view = describe(s, Ref.Human(id))
        assertEquals("action:lightFire", view.value("work", "doing"))
        assertEquals("warmth", view.value("work", "purpose"))

        s.humans.doing[slot] = 4
        view = describe(s, Ref.Human(id))
        assertEquals("instinct:shelterNatural", view.value("work", "doing"))
    }

    @Test
    fun `memories are newest first and carry the index that EditMemory takes`() {
        val s = makeState()
        val id = s.makeHuman()
        val memories = s.minds.getValue(id).memories
        memories += Memory(1, EventKind.DEATH, 7, 3, "CHILD:HUNGER", -50, 60f, "Ona")
        memories += Memory(9, EventKind.JOURNEY, -1, 4, null, 10, 30f)

        val stories = describe(s, Ref.Human(id)).rows("memories").filterIsInstance<Row.Story>()

        assertEquals(listOf(1, 0), stories.map { it.index })
        val death = stories[1].event
        assertEquals(id, death.actor)
        assertEquals("Person $id", death.actorName)
        assertEquals(7, death.other)
        assertEquals("Ona", death.otherName)
        assertEquals("CHILD:HUNGER", death.tag)
    }

    @Test
    fun `skills list the known nodes with their level`() {
        val s = makeState()
        val id = s.makeHuman()
        s.know(id, 3, 40)
        s.know(id, 0, 5)

        assertEquals(
            listOf(Row.Bar("node:gestures", 5f, 100f), Row.Bar("node:keep-fire", 40f, 100f)),
            describe(s, Ref.Human(id)).rows("skills"),
        )
    }

    @Test
    fun `family links the living, names the dead and lists bonds`() {
        val s = makeState()
        val mother = s.makeHuman()
        val child = s.makeHuman { slot -> this.mother[slot] = mother }
        s.humans.father[s.humans.slotOf(child)] = 555
        s.minds.getValue(child).memories += Memory(0, EventKind.DEATH, 555, -1, null, 0, 1f, "Bram")
        s.minds.getValue(mother).bonds += Bond(child, BondKind.CHILD, 60f)

        val view = describe(s, Ref.Human(child))
        assertTrue(Row.Link("mother", Ref.Human(mother), "Person $mother") in view.rows("family"))
        assertEquals("Bram", view.value("family", "fatherGone"))

        val up = describe(s, Ref.Human(mother))
        assertTrue(Row.Link("child", Ref.Human(child), "Person $child") in up.rows("family"))
        assertTrue(Row.Link("bondChild", Ref.Human(child), "Person $child") in up.rows("bonds"))
        assertEquals("60", up.value("bonds", "bondStrength"))
    }

    @Test
    fun `lives show each life with its place, cause and what was learned in it`() {
        val s = makeState()
        s.tick = 2000
        val id = s.makeHuman { slot -> bornTick[slot] = 1000 }
        val soul = Soul(
            s.nextId++, "Ama", -1, arrayListOf(PastLife("Ama", 0, 900, 5, DeathCause.COLD)), arrayListOf(), arrayListOf(), IntArray(0),
            LongArray(6), ByteArray(s.tree.nodes.size), 0, ByteArray(18), ByteArray(18), ShortArray(10), ShortArray(17),
        )
        s.souls += soul
        s.humans.soul[s.humans.slotOf(id)] = soul.id
        val memories = s.minds.getValue(id).memories
        memories += Memory(100, EventKind.DISCOVERY, -1, 1, "gestures", 70, 95f)
        memories += Memory(1500, EventKind.LESSON, -1, 1, "gestures", 10, 25f)
        memories += Memory(1600, EventKind.GIFT, -1, 1, "speech", 60, 90f)

        val view = describe(s, Ref.Human(id))
        val lives = view.rows("lives")

        assertEquals(listOf("Ama", "Person $id"), lives.filterIsInstance<Row.Value>().filter { it.label == "life" }.map { it.value })
        assertTrue(Row.Value("cause", "cold") in lives)
        assertTrue(Row.Link("place", Ref.Tile(5)) in lives)
        // A later lesson about a node learned before is not a new one
        assertEquals(
            listOf("node:gestures", "node:speech"),
            lives.filterIsInstance<Row.Value>().filter { it.label == "learned" }.map { it.value },
        )
        assertTrue(view.links("about").any { it.ref == Ref.Soul(soul.id) })
    }

    @Test
    fun `an ordinary person has no lives`() {
        val s = makeState()
        assertTrue(describe(s, Ref.Human(s.makeHuman())).rows("lives").isEmpty())
    }

    @Test
    fun `an animal shows its state, tolerances and owner`() {
        val s = makeState()
        val town = s.town(3)
        val id = s.deer(3)
        var view = describe(s, Ref.Animal(id))
        assertEquals("Deer", view.title)
        assertTrue(Row.Bar("health", 80f, 100f) in view.rows("about"))
        assertTrue(Row.Bar("energy", 60f, 100f) in view.rows("about"))
        assertEquals("wild", view.value("about", "owner"))
        assertEquals("400", view.value("about", "age"))
        assertEquals(5, view.rows("limits").size)

        s.animals.owner[s.animals.slotOf(id)] = town.id
        view = describe(s, Ref.Animal(id))
        assertTrue(Row.Link("owner", Ref.Settlement(town.id), "Riverside") in view.rows("about"))
    }

    @Test
    fun `a settlement shows its stores and members`() {
        val s = makeState()
        val town = s.town(2)
        town.stock[Good.FOOD.ordinal] = 12.5f
        val member = s.makeHuman { slot -> settlement[slot] = town.id }
        s.makeHuman()

        val view = describe(s, Ref.Settlement(town.id))

        assertEquals("Riverside", view.title)
        assertEquals("12.5", view.value("stock", "stockFood"))
        assertEquals("1", view.value("about", "members"))
        assertEquals(listOf(Ref.Human(member)), view.links("members").map { it.ref })
        assertTrue(view.links("about").any { it.ref == Ref.Tile(2) })
        assertTrue(describe(s, Ref.Tile(2)).links("settlement").any { it.ref == Ref.Settlement(town.id) })
    }

    @Test
    fun `a settlement with very many members says how many more there are`() {
        val s = makeState()
        val town = s.town(2)
        repeat(205) { s.makeHuman { slot -> settlement[slot] = town.id } }

        val view = describe(s, Ref.Settlement(town.id))

        assertEquals(200, view.links("members").size)
        assertEquals("5", view.value("members", "more"))
    }

    @Test
    fun `a record shows what it teaches, where it lies and who wrote it`() {
        val s = makeState()
        val author = s.makeHuman()
        s.records += Record(900, 1, 4, 0, RecordMaterial.HIDE, author, 30, 55f)

        val view = describe(s, Ref.Record(900))

        assertEquals("Speech", view.title)
        assertEquals("node:speech", view.value("about", "record"))
        assertEquals("hide", view.value("about", "writtenOn"))
        assertEquals("30", view.value("about", "written"))
        assertTrue(Row.Bar("condition", 55f, 100f) in view.rows("about"))
        assertTrue(Row.Link("author", Ref.Human(author), "Person $author") in view.rows("about"))
    }

    @Test
    fun `a waiting soul shows its place in the queue, memories and skills`() {
        val s = makeState()
        val known = LongArray(6).also { it[0] = 1L shl 2 }
        val skill = ByteArray(s.tree.nodes.size).also { it[2] = 30 }
        val soul = Soul(
            800, "Ama", 12, arrayListOf(PastLife("Ama", 0, 12, 5, DeathCause.AGE)),
            arrayListOf(Memory(3, EventKind.BIRTH, 4, 1, null, 80, 90f, "Iri")), arrayListOf(), IntArray(0), known, skill, 0,
            ByteArray(18), ByteArray(18), ShortArray(10), ShortArray(17),
        )
        s.souls += soul
        s.soulQueue.add(800)

        val view = describe(s, Ref.Soul(800))

        assertEquals("Ama", view.title)
        assertEquals("12", view.value("about", "waitingSince"))
        assertEquals("1", view.value("about", "queue"))
        assertEquals(1, view.rows("memories").size)
        assertEquals(listOf(Row.Bar("node:sharp-stone", 30f, 100f)), view.rows("skills"))
    }

    @Test
    fun `a soul in a body links the body`() {
        val s = makeState()
        val id = s.makeHuman()
        val soul = Soul(
            800, "Ama", -1, arrayListOf(), arrayListOf(), arrayListOf(), IntArray(0), LongArray(6), ByteArray(s.tree.nodes.size), 0,
            ByteArray(18), ByteArray(18), ShortArray(10), ShortArray(17),
        )
        s.souls += soul
        s.humans.soul[s.humans.slotOf(id)] = 800

        val view = describe(s, Ref.Soul(800))

        assertTrue(Row.Link("body", Ref.Human(id), "Person $id") in view.rows("about"))
        assertTrue(view.value("about", "waitingSince") == null)
    }

    @Test
    fun `a tile lists its animals, and a tap opens the only one there`() {
        val s = makeState()
        assertEquals(Ref.Tile(3), tapped(s, 3))
        val deer = s.deer(3)
        assertEquals(listOf(Row.Link("animal", Ref.Animal(deer), "Deer")), describe(s, Ref.Tile(3)).rows("animals"))
        assertEquals(Ref.Animal(deer), tapped(s, 3))
        val person = s.makeHuman { slot -> tile[slot] = 3 }
        // Crowded: everything is listed, people first
        assertEquals(Ref.Tile(3), tapped(s, 3))
        assertEquals(listOf("people", "animals"), describe(s, Ref.Tile(3)).sections.map { it.first }.take(2))
        s.animals.remove(0)
        assertEquals(Ref.Human(person), tapped(s, 3))
    }

    @Test
    fun `describing anything changes nothing`() {
        val s = makeFullState()
        val before = stateHash(s)
        val refs = (0 until s.humans.count).map { Ref.Human(s.humans.id[it]) } +
            (0 until s.animals.count).map { Ref.Animal(s.animals.id[it]) } +
            s.settlements.map { Ref.Settlement(it.id) } + s.records.map { Ref.Record(it.id) } + s.souls.map { Ref.Soul(it.id) }

        for (ref in refs) assertFalse(describe(s, ref).gone, "$ref")

        assertTrue(refs.size > 4)
        assertEquals(before, stateHash(s))
    }
}
