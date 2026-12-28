package game.perpetual.app.session

import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveMeta
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** The files of spec 9.7. */
class SaveStoreTest {
    @TempDir
    lateinit var dir: File

    private val folder by lazy { File(dir, "worlds") }
    private val store by lazy { SaveStore(folder) }

    private fun bytes(text: String) = text.encodeToByteArray()

    private fun read(slot: String, backup: Boolean = false) = store.open(slot, backup).use { it.readBytes().decodeToString() }

    private fun files() = folder.list().orEmpty().sorted()

    private fun save(name: String, millis: Long): ByteArray {
        val state = makeState {
            this.name = name
            makeHuman()
        }
        return ByteArrayOutputStream().also { SaveCodec.write(state, emptyMap(), SaveMeta(millis, "0.1.0"), it) }.toByteArray()
    }

    @Test
    fun `a slot name is made of lower case letters, digits and hyphens`() {
        for (name in listOf("a", "my-world-2", "auto", "auto-3")) assertTrue(SaveStore.isName(name), name)
        for (name in listOf("", "A", "a b", "../x", "a.ppw", "é")) assertFalse(SaveStore.isName(name), name)
        for (name in listOf("auto", "auto-1", "auto-2", "auto-3")) assertTrue(SaveStore.isReserved(name), name)
        for (name in listOf("auto-4", "automatic", "my-auto")) assertFalse(SaveStore.isReserved(name), name)
    }

    @Test
    fun `a write keeps the one before as a backup and leaves no half file`() {
        store.write("one", bytes("first"))
        assertEquals(listOf("one.ppw"), files())
        assertFalse(store.hasBackup("one"))

        store.write("one", bytes("second"))
        assertEquals(listOf("one.bak", "one.ppw"), files())
        assertTrue(store.hasBackup("one"))
        assertEquals("second", read("one"))
        assertEquals("first", read("one", backup = true))

        store.write("one", bytes("third"))
        assertEquals("second", read("one", backup = true))
    }

    @Test
    fun `a write that fails leaves the save and its backup as they were`() {
        store.write("one", bytes("first"))
        store.write("one", bytes("second"))
        File(folder, "one.tmp").mkdir() // nothing can be written there

        assertThrows(IOException::class.java) { store.write("one", bytes("third")) }

        assertEquals("second", read("one"))
        assertEquals("first", read("one", backup = true))
    }

    @Test
    fun `a write stopped between the two renames gives back the backup`() {
        store.write("one", bytes("first"))
        store.write("one", bytes("second"))
        File(folder, "one.ppw").delete()

        assertEquals("first", read("one"))
        assertEquals(listOf("one.ppw"), files())
    }

    @Test
    fun `a backup that cannot be renamed back is still listed and can be read`() {
        store.write("one", bytes("first"))
        store.write("one", bytes("second"))
        File(folder, "one.ppw").delete()
        val stuck = SaveStore(folder) { _, _ -> throw IOException("cannot rename") }

        val slot = stuck.slots().single()

        assertEquals("one", slot.slot)
        assertNull(slot.header)
        assertTrue(stuck.hasBackup("one"))
        assertEquals("first", stuck.open("one", backup = true).use { it.readBytes().decodeToString() })
        assertThrows(IOException::class.java) { stuck.open("one", backup = false) }
    }

    @Test
    fun `reading a slot that is not there fails`() {
        assertThrows(IOException::class.java) { read("none") }
        assertThrows(IOException::class.java) { read("none", backup = true) }
    }

    @Test
    fun `three autosaves are kept, the newest first`() {
        for (i in 1..5) store.writeAutosave(bytes("save $i"))

        assertEquals(listOf("auto-1.ppw", "auto-2.ppw", "auto-3.ppw"), files())
        assertEquals("save 5", read("auto-1"))
        assertEquals("save 4", read("auto-2"))
        assertEquals("save 3", read("auto-3"))
    }

    @Test
    fun `an autosave that fails leaves the three as they were`() {
        for (i in 1..3) store.writeAutosave(bytes("save $i"))
        File(folder, "auto-1.tmp").mkdir()

        assertThrows(IOException::class.java) { store.writeAutosave(bytes("save 4")) }

        assertEquals("save 3", read("auto-1"))
        assertEquals("save 2", read("auto-2"))
        assertEquals("save 1", read("auto-3"))
    }

    @Test
    fun `the slot list is the newest first, with the header of each`() {
        assertEquals(emptyList<SaveSlot>(), store.slots())
        store.write("old", save("Old world", millis = 1_000))
        store.write("new", save("New world", millis = 3_000))
        store.write("auto", save("Left world", millis = 2_000))
        store.write("new", save("New world", millis = 4_000)) // makes a .bak, which is not a slot
        File(folder, "notes.txt").writeText("not a save")

        val slots = store.slots()

        assertEquals(listOf("new", "auto", "old"), slots.map { it.slot })
        assertEquals(listOf("New world", "Left world", "Old world"), slots.map { it.header?.name })
        assertEquals(1, slots.first().header?.people)
    }

    @Test
    fun `a slot that cannot be read is listed without a header`() {
        store.write("bad", bytes("garbage"))

        val slot = store.slots().single()

        assertEquals("bad", slot.slot)
        assertNull(slot.header)
        assertArrayEquals(bytes("garbage"), File(folder, "bad.ppw").readBytes())
    }
}
