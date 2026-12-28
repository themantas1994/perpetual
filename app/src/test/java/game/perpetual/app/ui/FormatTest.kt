package game.perpetual.app.ui

import game.perpetual.app.session.SaveSlot
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.save.SaveHeader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private fun slot(name: String, header: String?, seed: Long = 7) =
    SaveSlot(name, header?.let { SaveHeader(it, 0, seed, 128, 0, "0.1.0", 1, 0) })

class FormatTest {
    @Test
    fun `the year and the season come from the tick`() {
        assertEquals(1, yearOf(0))
        assertEquals(1, yearOf(364))
        assertEquals(212, yearOf(211 * 365))
        assertEquals(Season.WINTER, seasonOf(0))
        assertEquals(Season.SPRING, seasonOf(80))
        assertEquals(Season.SUMMER, seasonOf(172))
        assertEquals(Season.AUTUMN, seasonOf(365 + 263))
        assertEquals(Season.WINTER, seasonOf(355))
    }

    @Test
    fun `every refusal has its own reason`() {
        assertEquals(Refusal.entries.size, Refusal.entries.map(::refusalText).toSet().size)
    }

    @Test
    fun `a slot name is safe, never a reserved one, and differs by name and seed`() {
        val safe = Regex("[a-z0-9-]+")
        for (name in listOf("Ireka's World", "auto", "Мир", "  ", "a".repeat(300))) {
            val made = slotFor(name, -42)
            assertTrue(safe.matches(made) && made.startsWith("w-") && made.length <= 80, made)
        }
        assertTrue(slotFor("auto", 1) !in listOf("auto", "auto-1", "auto-2", "auto-3"))
        assertTrue(slotFor("Home", 1) != slotFor("Home", 2))
        assertTrue(slotFor("Home", 1) != slotFor("Away", 1))
        assertTrue(slotFor("Мир", 1) != slotFor("Дом", 1))
    }

    @Test
    fun `a new world with a taken name and seed gets another name`() {
        val taken = listOf(slot(slotFor("Home", 7), "Home"))
        assertEquals("Home 2", uniqueName("Home", 7, taken))
        assertEquals("Home", uniqueName("Home", 8, taken))
        assertEquals("Home 3", uniqueName("Home", 7, taken + slot(slotFor("Home 2", 7), "Home 2")))
    }

    @Test
    fun `an import never takes a slot that is in use`() {
        val first = slotFor("Home", 7)
        assertEquals(first, freeSlot("Home", 7, emptyList()))
        assertEquals("$first-2", freeSlot("Home", 7, listOf(slot(first, "Home"))))
        // An unreadable file is in use too
        assertEquals("$first-3", freeSlot("Home", 7, listOf(slot(first, null), slot("$first-2", "Home"))))
    }

    @Test
    fun `reopening takes the newest autosave of this world only`() {
        val other = slot("auto-1", "Away")
        val older = slot("auto-3", "Home")
        val saves = listOf(other, slot("auto", "Home", seed = 8), slot(slotFor("Home", 7), "Home"), slot("auto-2", "Home"), older)
        assertEquals("auto-2", autosaveOf("Home", 7, saves)?.slot)
        assertNull(autosaveOf("Home", 9, saves))
        assertNull(autosaveOf("Home", 7, listOf(other, slot("auto", null))))
    }

    @Test
    fun `a world opened from an autosave is saved back to its own slot`() {
        val own = slotFor("Home", 7) + "-2"
        val auto = slot("auto", "Home")
        assertEquals(own, homeSlot(auto, listOf(auto, slot(own, "Home"))))
        assertEquals(slotFor("Home", 7), homeSlot(auto, listOf(auto)))
        assertEquals(own, homeSlot(slot(own, "Home"), emptyList()))
    }
}
