package game.perpetual.app.ui.text

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EventTextTest {
    private val res = TestResources()

    private fun event(
        kind: EventKind,
        actor: Int = 1,
        other: Int = -1,
        tag: String? = null,
        actorName: String? = "Ona",
        otherName: String? = null,
    ) = SimEvent(10, kind, actor, other, 5, tag, actorName, otherName)

    private fun assertSentence(text: String, what: Any) {
        assertTrue(text.endsWith("."), "$what: $text")
        assertTrue(text.length > 5 && "null" !in text && "_" !in text && "%" !in text, "$what: $text")
        assertTrue(EventKind.entries.none { it.name in text }, "$what: $text")
        assertTrue(text.first().isUpperCase() || text.first().isDigit(), "$what: $text")
    }

    /** With everything filled and with nothing: an event may come without names or a tag. */
    @Test
    fun `every kind of event gives a sentence`() {
        for (kind in EventKind.entries) {
            val full = event(kind, other = 2, tag = tagOf(kind), otherName = "Aru")
            val bare = SimEvent(10, kind)
            for (e in listOf(full, bare, event(kind, tag = tagOf(kind)))) {
                assertSentence(eventText(res, e), kind)
                assertSentence(memoryText(res, e), "memory $kind")
            }
        }
    }

    private fun tagOf(kind: EventKind): String? = when (kind) {
        EventKind.DEATH, EventKind.INJURY -> DeathCause.HUNGER.name

        EventKind.DISCOVERY, EventKind.LESSON, EventKind.GIFT, EventKind.RECORD_LOST, EventKind.KNOWLEDGE_LOST,
        EventKind.KNOWLEDGE_DORMANT,
        -> "make-fire"

        EventKind.FIRST_SIGHT -> "naturalFire"

        EventKind.DISASTER -> DisasterKind.FLOOD.name

        EventKind.EPIDEMIC -> "Grey cough"

        EventKind.EXTINCTION -> "Wolf"

        else -> null
    }

    @Test
    fun `names of nodes and phenomena are put in`() {
        assertEquals("Ona discovered make fire.", eventText(res, event(EventKind.DISCOVERY, tag = "make-fire")))
        assertEquals("Ona saw a wild fire for the first time.", eventText(res, event(EventKind.FIRST_SIGHT, tag = "naturalFire")))
        assertEquals("Ona discovered X-rays.", eventText(res, event(EventKind.DISCOVERY, tag = "x-rays")))
        assertEquals("Ona discovered DNA structure.", eventText(res, event(EventKind.DISCOVERY, tag = "dna-structure")))
        // A node that this version has no name for is still readable
        assertEquals("Ona discovered warp drive.", eventText(res, event(EventKind.DISCOVERY, tag = "warp-drive")))
    }

    @Test
    fun `every cause of death and disaster has its own words`() {
        val deaths = DeathCause.entries.map { eventText(res, event(EventKind.DEATH, tag = it.name)) }
        assertEquals(deaths.size, deaths.toSet().size)
        assertTrue(deaths.none { it == eventText(res, event(EventKind.DEATH)) })
        val disasters = DisasterKind.entries.map { eventText(res, event(EventKind.DISASTER, tag = it.name)) }
        assertEquals(disasters.size, disasters.toSet().size)
        val remembered = DisasterKind.entries.map { memoryText(res, event(EventKind.DISASTER, tag = it.name)) }
        assertEquals(remembered.size, remembered.toSet().size)
        assertEquals("Ona was attacked by a wolf.", eventText(res, event(EventKind.INJURY, tag = "ACCIDENT", otherName = "Wolf")))
    }

    /** Both forms of the tag of a death memory (spec 4.15). */
    @Test
    fun `a death is remembered as a witness and as kin`() {
        fun memory(tag: String) = memoryText(res, event(EventKind.DEATH, other = 2, tag = tag, otherName = "Aru"))
        assertEquals("I saw Aru die of hunger.", memory("HUNGER"))
        assertEquals("My child Aru died of hunger.", memory("CHILD:HUNGER"))
        val kin = BondKind.entries.map { memory("${it.name}:COLD") }
        assertEquals(kin.size, kin.toSet().size)
        for (cause in DeathCause.entries) {
            assertSentence(memory(cause.name), cause)
            for (bond in BondKind.entries) assertSentence(memory("${bond.name}:${cause.name}"), "$bond $cause")
        }
    }

    @Test
    fun `a memory speaks as the one who remembers`() {
        assertEquals("My child Aru was born.", memoryText(res, event(EventKind.BIRTH, other = 2, otherName = "Aru")))
        assertEquals("I discovered make fire.", memoryText(res, event(EventKind.DISCOVERY, tag = "make-fire")))
        assertEquals(
            "A lesson in make fire with Aru.",
            memoryText(res, event(EventKind.LESSON, other = 2, tag = "make-fire", otherName = "Aru")),
        )
        assertEquals("Aru and I became partners.", memoryText(res, event(EventKind.PARTNERED, other = 2, otherName = "Aru")))
    }
}
