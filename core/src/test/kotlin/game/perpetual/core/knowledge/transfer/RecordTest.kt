package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The wear of records and what is read from them (spec 5.10, 5.7, 4.8, 4.16). */
class RecordTest {
    private fun SimState.day(ctx: FakeContext = makeContext(1, this)) = run(TransferSystem(Answers()), ctx, 1)

    @Test
    fun `each material wears at its own pace a year`() {
        val s = transferState()
        val after = mapOf(
            RecordMaterial.CLAY to 99.8f,
            RecordMaterial.STONE to 99.95f,
            RecordMaterial.HIDE to 99f,
            RecordMaterial.PAPER to 99.2f,
            RecordMaterial.PRINT to 99.2f,
            RecordMaterial.DIGITAL to 95f,
        )
        val records = after.keys.associateWith { s.record("gestures", material = it) }
        s.run(TransferSystem(Answers()), makeContext(1, s), days = 365)
        for ((material, left) in after) assertEquals(left, records.getValue(material).condition, 0.01f, material.name)
    }

    @Test
    fun `fire takes 50 a day, from clay and stone 5`() {
        val s = transferState()
        val paper = s.record("gestures", material = RecordMaterial.PAPER)
        val clay = s.record("gestures", x = 17, material = RecordMaterial.CLAY)
        val stone = s.record("gestures", x = 18, material = RecordMaterial.STONE)
        val away = s.record("gestures", x = 20, material = RecordMaterial.PAPER)
        for (x in 16..18) s.world.fireDays[s.tileAt(x, 16)] = 3
        s.day()
        assertEquals(50f, paper.condition, 0.01f)
        assertEquals(95f, clay.condition, 0.01f)
        assertEquals(95f, stone.condition, 0.01f)
        assertEquals(100f, away.condition, 0.01f)
    }

    @Test
    fun `a flood takes 30 once, on its first day`() {
        val s = transferState()
        val record = s.record("gestures")
        // As the world leaves it at the end of the first day of a flood, and on the later ones
        s.world.floodDays[record.tile] = 4
        s.day()
        assertEquals(70f, record.condition, 0.01f)
        for (days in 3 downTo 1) {
            s.world.floodDays[record.tile] = days.toByte()
            s.day()
        }
        assertEquals(70f, record.condition, 0.01f)
    }

    @Test
    fun `acid water beside a record eats acid x 0,05 a day`() {
        val s = transferState()
        s.world.bodies += WaterBody(1, "Sour", WaterKind.LAKE, 0f, 0f, 4f, 0f)
        s.world.bodies += WaterBody(2, "Sourer", WaterKind.LAKE, 0f, 0f, 10f, 0f)
        val record = s.record("gestures")
        val far = s.record("gestures", x = 20)
        s.world.water[s.tileAt(17, 17)] = 1
        s.world.water[s.tileAt(22, 16)] = 1
        s.run(TransferSystem(Answers()), makeContext(1, s), days = 100)
        assertEquals(100f - 100 * 0.2f, record.condition, 0.1f)
        assertEquals(100f, far.condition, 0.1f)
        // The worst of those beside it
        s.world.water[s.tileAt(15, 16)] = 2
        s.run(TransferSystem(Answers()), makeContext(1, s), days = 10)
        assertEquals(80f - 10 * 0.5f, record.condition, 0.1f)
    }

    @Test
    fun `within 5 tiles of the home of a warned settlement all wear is halved, and in a library it is 0,3`() {
        val s = transferState()
        val town = s.town(4, 4)
        town.aid[Aid.WARNING.ordinal] = 1f
        val near = s.record("gestures", x = 9, y = 4, material = RecordMaterial.PAPER)
        val far = s.record("gestures", x = 10, y = 4, material = RecordMaterial.PAPER)
        val library = s.record("gestures", x = 20, y = 20, material = RecordMaterial.PAPER)
        val both = s.record("gestures", x = 4, y = 4, material = RecordMaterial.PAPER)
        for (r in listOf(library, both)) s.world.siteType[r.tile] = SiteType.SCHOOL.ordinal.toByte()
        for (r in listOf(near, far, library, both)) s.world.fireDays[r.tile] = 2
        s.day()
        assertEquals(75f, near.condition, 0.01f)
        assertEquals(50f, far.condition, 0.01f)
        assertEquals(85f, library.condition, 0.01f)
        assertEquals(92.5f, both.condition, 0.01f)
    }

    @Test
    fun `at 0 a record is destroyed and told of, with its tile`() {
        val s = transferState()
        val holder = s.soulless(knows = arrayOf("gestures"))
        val first = s.record("gestures", x = 3, material = RecordMaterial.PAPER, condition = 40f)
        val kept = s.record("gestures", x = 4, material = RecordMaterial.PAPER)
        val second = s.record("gestures", x = 5, material = RecordMaterial.CLAY, condition = 0f)
        s.world.fireDays[first.tile] = 2
        s.day()
        assertEquals(listOf(kept), s.records)
        val lost = s.events.of(EventKind.RECORD_LOST)
        assertEquals(listOf(first.id, second.id), lost.map { it.other })
        assertEquals(listOf(first.tile, second.tile), lost.map { it.tile })
        for (event in lost) {
            assertEquals(-1, event.actor)
            assertEquals("gestures", event.tag)
            assertTrue(event.keep)
        }
        assertTrue(s.knows(holder, "gestures"))
        assertTrue(s.events.of(EventKind.KNOWLEDGE_LOST).isEmpty())
    }

    // ---- Reading

    private val tongueless = -1

    /** [many] people who know writing, around (16, 16) and at work, with their slots spread over all 30 turns. */
    private fun SimState.readers(many: Int, vararg knows: String): IntArray = IntArray(many) {
        val slot = soulless(13 + it % 7, 13 + (it / 7) % 7, knows = knows)
        humans.doing[slot] = Instinct.EAT.ordinal.toShort()
        slot
    }

    private fun SimState.share(slots: IntArray, node: String): Double = slots.count { knows(it, node) }.toDouble() / slots.size

    private val literate = arrayOf("gestures", "speech", "counting", "writing")

    private fun SimState.turns(ctx: FakeContext = everywhere(), days: Int = 30) = run(TransferSystem(Answers()), ctx, days)

    @Test
    fun `who can write and works within 3 tiles of a record learns its node, 1 percent a day`() {
        val s = transferState()
        val tongue = s.language()
        s.record("keep-fire", language = tongue)
        // A second copy makes it no likelier
        s.record("keep-fire", language = tongue)
        val readers = s.readers(2000, *literate)
        for (slot in readers) s.speaks(slot, tongue)
        s.turns()
        // 1 - 0.99^30
        assertEquals(0.26, s.share(readers, "keep-fire"), 0.035)
        val learner = readers.first { s.knows(it, "keep-fire") }
        assertEquals(5, s.skill(learner, "keep-fire"))
        val event = s.events.of(EventKind.LESSON).first { it.actor == s.humans.id[learner] }
        assertEquals(-1, event.other)
        assertEquals("keep-fire", event.tag)
    }

    @Test
    fun `without writing, out of reach, asleep or not understanding, nothing is read`() {
        val s = transferState()
        s.tick = 900 * 365
        val tongue = s.language()
        // Parted 800 years ago: understood at 0.2
        val daughter = s.language(tongue, split = 100 * 365)
        s.record("keep-fire", language = tongue)
        val unlettered = s.readers(100)
        val far = s.readers(100, *literate)
        val asleep = s.readers(100, *literate)
        val strangers = s.readers(100, *literate)
        for (slot in unlettered) s.speaks(slot, tongue)
        for (slot in far) {
            s.speaks(slot, tongue)
            s.humans.tile[slot] = s.tileAt(20, 16)
        }
        for (slot in asleep) {
            s.speaks(slot, tongue)
            s.humans.doing[slot] = Instinct.SLEEP.ordinal.toShort()
        }
        for (slot in strangers) s.speaks(slot, daughter)
        s.turns(days = 600)
        for (group in listOf(unlettered, far, asleep, strangers)) assertTrue(group.none { s.knows(it, "keep-fire") })
    }

    @Test
    fun `an understanding of one half is enough to read`() {
        val s = transferState()
        s.tick = 500 * 365
        val tongue = s.language()
        // 395 years apart, and still under 400 when the last day is read
        val daughter = s.language(tongue, split = 105 * 365)
        s.record("keep-fire", language = tongue)
        val readers = s.readers(200, *literate)
        for (slot in readers) s.speaks(slot, daughter)
        s.turns(days = 600)
        assertTrue(s.share(readers, "keep-fire") > 0.9)
    }

    @Test
    fun `a drawing is looked at, and needs neither writing nor a language`() {
        val s = transferState()
        s.record("keep-fire", material = RecordMaterial.STONE, language = tongueless)
        // A drawing holds only what can be seen: this is writing on stone, which takes reading
        s.record("counting", material = RecordMaterial.STONE, language = tongueless)
        val readers = s.readers(200, "gestures", "speech")
        s.turns(days = 600)
        assertTrue(s.share(readers, "keep-fire") > 0.9)
        assertTrue(readers.none { s.knows(it, "counting") })
    }

    @Test
    fun `a digital record is read only with power within reach`() {
        val s = transferState()
        val tongue = s.language()
        s.record("keep-fire", material = RecordMaterial.DIGITAL, language = tongue)
        val readers = s.readers(200, *literate)
        for (slot in readers) s.speaks(slot, tongue)
        val ctx = s.everywhere()
        ctx.resources.distances.remove(ResourceTag.POWER)
        s.turns(ctx, days = 300)
        assertTrue(readers.none { s.knows(it, "keep-fire") })
        ctx.resources.distances[ResourceTag.POWER] = 5
        s.turns(ctx, days = 600)
        assertTrue(s.share(readers, "keep-fire") > 0.8)
    }

    @Test
    fun `reading needs the earlier nodes and resources, and takes one step a check`() {
        val s = transferState()
        val tongue = s.language()
        s.record("keep-fire", language = tongue)
        s.record("make-fire", language = tongue)
        val readers = s.readers(2000, *literate)
        for (slot in readers) s.speaks(slot, tongue)
        val ctx = s.everywhere()
        ctx.resources.distances.remove(ResourceTag.FIRE)
        s.turns(ctx)
        assertTrue(readers.none { s.knows(it, "keep-fire") })
        ctx.resources.distances[ResourceTag.FIRE] = 0
        s.turns(ctx)
        assertTrue(readers.any { s.knows(it, "keep-fire") })
        assertFalse(readers.any { s.knows(it, "make-fire") })
        s.turns(ctx, days = 900)
        assertTrue(s.share(readers, "make-fire") > 0.9)
    }

    @Test
    fun `people read what is in the next block too`() {
        val s = transferState()
        val tongue = s.language()
        s.record("keep-fire", x = 7, y = 7, language = tongue)
        val reader = s.soulless(10, 10, knows = literate)
        s.humans.doing[reader] = Instinct.EAT.ordinal.toShort()
        s.speaks(reader, tongue)
        s.turns(days = 3000)
        assertTrue(s.knows(reader, "keep-fire"))
    }
}
