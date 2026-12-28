package game.perpetual.app.session

import game.perpetual.app.settings.Settings
import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.SaveError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Saving, loading, autosave, saving on stop, export, import and a tick that fails (spec 9.6, 9.7, 11.2). */
class SessionSaveTest {
    @TempDir
    lateinit var dir: File

    private val folder by lazy { File(dir, "worlds") }
    private val kit by lazy { Kit(folder) }

    /** A save may still be on its way, and JUnit is about to delete the folder. */
    @AfterEach
    fun written() = runBlocking { kit.session.flush() }
    private val session get() = kit.session

    private fun world(name: String = "Ireka") = makeState {
        this.name = name
        makeHuman()
    }

    private fun started(name: String = "Ireka", settings: Settings = Settings()): SimState {
        kit.settings.current.value = settings
        return world(name).also { session.start(it) }
    }

    private suspend fun hash() = session.query { s, _ -> stateHash(s) }

    private suspend fun name() = session.query { s, _ -> s.name }

    private suspend fun tickOf(slot: String): Int = session.slots().first { it.slot == slot }.header!!.tick

    private fun files() = folder.list().orEmpty().sorted()

    private fun done(outcome: SaveOutcome): SaveOutcome.Done = outcome as? SaveOutcome.Done
        ?: throw AssertionError("failed: ${(outcome as SaveOutcome.Failed).reason}")

    private fun failed(outcome: SaveOutcome): SaveOutcome.Failed = outcome as SaveOutcome.Failed

    @Test
    fun `a saved world loads as it was and goes on the same way`() = runTest {
        started()
        session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        session.setSpeed(Speed.PAUSED)
        done(session.save("one"))
        val saved = hash()
        session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        val later = hash()

        done(session.load("one"))

        assertEquals(saved, hash())
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertEquals(30, kit.snapshot.tick)
        session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        assertEquals(later, hash(), "the random streams were given back")
    }

    @Test
    fun `the header of a save names the world`() = runTest {
        started()
        done(session.save("one"))

        val header = session.slots().single().header!!

        assertEquals("Ireka", header.name)
        assertEquals("0.1.0", header.gameVersion)
        assertEquals(kit.clock.millis(), header.savedAtMillis)
    }

    @Test
    fun `a reserved or bad slot name is not written`() = runTest {
        started()
        for (name in listOf("auto", "auto-1", "My World", "../x")) {
            assertEquals(SaveError.IO, failed(session.save(name)).reason, name)
        }
        assertEquals(SaveError.IO, failed(session.load("../x")).reason)
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun `a damaged file leaves the world as it was and offers the backup`() = runTest {
        started("Kept")
        done(session.save("one"))
        done(session.save("one"))
        val before = hash()
        val file = File(folder, "one.ppw")
        val whole = file.readBytes()

        file.writeBytes(whole.copyOf(whole.size / 2))
        val cut = failed(session.load("one"))
        assertEquals(SaveError.DAMAGED, cut.reason)
        assertTrue(cut.hasBackup)

        file.writeText("not a save at all")
        val garbage = failed(session.load("one"))
        assertEquals(SaveError.NOT_A_SAVE, garbage.reason)
        assertTrue(garbage.hasBackup)

        assertEquals(before, hash())
        assertEquals(listOf("one.bak", "one.ppw"), files(), "a failed load writes nothing")

        done(session.load("one", backup = true))
        assertEquals("Kept", name())
    }

    @Test
    fun `a damaged file without a backup says so`() = runTest {
        folder.mkdirs()
        File(folder, "one.ppw").writeText("not a save")

        val outcome = failed(session.load("one"))

        assertEquals(SaveError.NOT_A_SAVE, outcome.reason)
        assertFalse(outcome.hasBackup)
        assertNull(session.latest.get())
    }

    @Test
    fun `a save from a newer version is not opened`() = runTest {
        started()
        done(session.save("one"))
        val file = File(folder, "one.ppw")
        file.writeBytes(file.readBytes().also { it[5] = 99 })

        assertEquals(SaveError.TOO_NEW, failed(session.load("one")).reason)
    }

    @Test
    fun `a world that cannot be built leaves the open one`() = runTest {
        started("First")
        done(session.save("one"))
        kit.failToBuild = true

        assertEquals(SaveError.DAMAGED, failed(session.load("one")).reason)

        assertEquals("First", name())
        assertNull(kit.status.crashedAt)
    }

    @Test
    fun `a save that fails says the space needed and leaves the previous one`() = runTest {
        started()
        done(session.save("one"))
        val before = File(folder, "one.ppw").readBytes()
        File(folder, "one.tmp").mkdir()

        val outcome = failed(session.save("one"))

        assertEquals(SaveError.IO, outcome.reason)
        assertEquals(before.size.toLong(), outcome.bytesNeeded)
        assertArrayEquals(before, File(folder, "one.ppw").readBytes())
        assertTrue(kit.log.all.none { "one" in it.split(' ', '/', '.') }, "the file name is not logged: ${kit.log.all}")
    }

    @Test
    fun `stopping saves to auto and pauses`() = runTest {
        val state = started()
        session.setSpeed(Speed.MONTH)
        kit.run(1_000)

        session.stop()

        assertEquals(listOf("auto.ppw"), files())
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertEquals(state.tick, tickOf("auto"))
        kit.run(5_000)
        assertEquals(30, state.tick)

        assertEquals(Long.MAX_VALUE, kit.turn(), "nothing wakes in the background")
        session.resume()
        assertNotEquals(Long.MAX_VALUE, kit.turn())
    }

    @Test
    fun `stopping twice keeps the one before as a backup, and stopping without a world writes nothing`() = runTest {
        session.stop()
        assertEquals(emptyList<String>(), files())

        started()
        session.stop()
        session.stop()

        assertEquals(listOf("auto.bak", "auto.ppw"), files())
    }

    @Test
    fun `loading after leaving wakes the loop, and the new world is on the screen`() = runTest {
        started()
        done(session.save("one"))
        session.stop()

        done(session.load("one"))

        assertNotEquals(Long.MAX_VALUE, kit.turn())
        assertEquals(0, kit.snapshot.tick)
    }

    @Test
    fun `it saves every 5 minutes of running and keeps three`() = runTest {
        val state = started()
        kit.run(10 * MINUTE / 1_000_000, step = 1_000)
        session.flush()
        assertEquals(emptyList<String>(), files(), "no autosave while paused")

        session.setSpeed(Speed.DAY)
        kit.run(299_000, step = 1_000)
        session.flush()
        assertEquals(emptyList<String>(), files())
        kit.run(2_000, step = 1_000)
        session.flush()
        assertEquals(listOf("auto-1.ppw"), files())

        kit.run(1_200_000, step = 1_000)
        session.flush()
        assertEquals(listOf("auto-1.ppw", "auto-2.ppw", "auto-3.ppw"), files())
        assertTrue(tickOf("auto-1") > tickOf("auto-2"))
        assertTrue(tickOf("auto-2") > tickOf("auto-3"))
        assertTrue(state.tick - tickOf("auto-1") <= 300)
    }

    @Test
    fun `time while paused does not count, and the setting decides how often`() = runTest {
        started()
        session.setSpeed(Speed.DAY)
        kit.run(200_000, step = 1_000)
        session.setSpeed(Speed.PAUSED)
        kit.run(1_000_000, step = 1_000)
        session.setSpeed(Speed.DAY)
        kit.run(99_000, step = 1_000)
        session.flush()
        assertEquals(emptyList<String>(), files())
        kit.run(2_000, step = 1_000)
        session.flush()
        assertEquals(listOf("auto-1.ppw"), files())
    }

    @Test
    fun `autosave every 15 minutes, or only on leaving`() = runTest {
        started(settings = Settings(autosaveMinutes = 15))
        session.setSpeed(Speed.DAY)
        kit.run(899_000, step = 1_000)
        session.flush()
        assertEquals(emptyList<String>(), files())
        kit.run(2_000, step = 1_000)
        session.flush()
        assertEquals(listOf("auto-1.ppw"), files())

        kit.settings.current.value = Settings(autosaveMinutes = 0)
        kit.run(3_600_000, step = 1_000)
        session.flush()
        assertEquals(listOf("auto-1.ppw"), files())
    }

    @Test
    fun `a failed autosave shows in the status and is tried again at the next one`() = runTest {
        started()
        File(folder.apply { mkdirs() }, "auto-1.tmp").mkdir()
        session.setSpeed(Speed.DAY)
        kit.run(301_000, step = 1_000)
        session.flush()

        val failure = kit.status.saveFailed!!
        assertEquals(SaveError.IO, failure.reason)
        assertTrue(failure.bytesNeeded > 0)
        assertEquals(Speed.DAY, kit.status.speed)

        File(folder, "auto-1.tmp").delete()
        kit.run(300_000, step = 1_000)
        session.flush()
        assertNull(kit.status.saveFailed)
        assertEquals(listOf("auto-1.ppw"), files())
    }

    @Test
    fun `the open world is saved before another is started or loaded`() = runTest {
        started("First")
        session.start(world("Second"))
        session.flush()
        assertEquals(listOf("auto-1.ppw"), files())
        assertEquals("First", session.slots().single().header!!.name)
        done(session.save("two"))

        session.start(world("Third"))
        done(session.load("two"))

        assertEquals("Second", name())
        assertEquals("Third", session.slots().first { it.slot == "auto-1" }.header!!.name)
    }

    @Test
    fun `a new world does not take the place of one that cannot be saved`() = runTest {
        started("First")
        val before = hash()
        File(folder.apply { mkdirs() }, "auto-1.tmp").mkdir()

        session.start(world("Second"))

        assertEquals("First", name())
        assertEquals(before, hash())
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertEquals(SaveError.IO, kit.status.saveFailed?.reason)
        assertTrue(kit.status.saveFailed!!.bytesNeeded > 0)

        File(folder, "auto-1.tmp").delete()
        session.start(world("Second"))
        assertEquals("Second", name())
        assertNull(kit.status.saveFailed)
        assertEquals("First", session.slots().single().header!!.name)
    }

    @Test
    fun `running out of memory in the save keeps the open world, for a new world and for a load`() = runTest {
        started("First")
        done(session.save("one"))
        session.start(world("Second"))
        kit.clock.fault = OutOfMemoryError("no memory")

        session.start(world("Third"))
        assertEquals("Second", name())
        assertEquals(SaveError.TOO_LARGE, kit.status.saveFailed?.reason)

        assertEquals(SaveError.TOO_LARGE, failed(session.load("one")).reason)
        assertEquals("Second", name())

        kit.clock.fault = null
        done(session.load("one"))
        assertEquals("First", name())
    }

    @Test
    fun `a world that no save can hold does not stop another from being opened`() = runTest {
        started("First")
        kit.clock.fault = IllegalArgumentException("a chunk too large to read again")

        session.start(world("Second"))

        assertEquals("Second", name())
        assertEquals(SaveError.TOO_LARGE, kit.status.saveFailed?.reason)
    }

    @Test
    fun `a slow export does not hold up saving`() = runBlocking {
        started()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val slow = object : OutputStream() {
            override fun write(b: Int) {
                entered.countDown()
                release.await(30, TimeUnit.SECONDS)
            }

            override fun write(b: ByteArray, off: Int, len: Int) = write(0)
        }
        val export = async(Dispatchers.Default) { session.export(slow) }
        assertTrue(entered.await(10, TimeUnit.SECONDS))

        session.stop()
        val savedOnLeaving = File(folder, "auto.ppw").isFile
        release.countDown()

        assertTrue(savedOnLeaving)
        done(export.await())
        Unit
    }

    @Test
    fun `a slow import does not hold up saving`() = runBlocking {
        started()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val slow = object : InputStream() {
            override fun read(): Int {
                entered.countDown()
                release.await(30, TimeUnit.SECONDS)
                return -1
            }
        }
        val import = async(Dispatchers.Default) { session.import(slow) }
        assertTrue(entered.await(10, TimeUnit.SECONDS))

        session.stop()
        val savedOnLeaving = File(folder, "auto.ppw").isFile
        release.countDown()

        assertTrue(savedOnLeaving)
        assertEquals(SaveError.NOT_A_SAVE, failed(import.await()).reason)
    }

    @Test
    fun `the open world is kept if it cannot be saved before a load`() = runTest {
        started("First")
        done(session.save("one"))
        File(folder, "auto-1.tmp").mkdir()

        val outcome = failed(session.load("one"))

        assertEquals(SaveError.IO, outcome.reason)
        assertTrue(outcome.bytesNeeded > 0)
        assertEquals("First", name())
    }

    @Test
    fun `the oldest autosave can be loaded while the open world takes its place`() = runTest {
        for (name in listOf("A", "B", "C", "D")) session.start(world(name))
        session.flush()
        assertEquals("A", session.slots().first { it.slot == "auto-3" }.header!!.name)

        done(session.load("auto-3"))

        assertEquals("A", name())
        assertEquals("D", session.slots().first { it.slot == "auto-1" }.header!!.name)
    }

    @Test
    fun `export and import carry a world, and a bad file changes nothing`() = runTest {
        started("Traveller")
        val before = hash()
        val file = ByteArrayOutputStream()
        done(session.export(file))
        session.start(world("Other"))

        val bad = failed(session.import(ByteArrayInputStream("nothing".encodeToByteArray())))
        assertEquals(SaveError.NOT_A_SAVE, bad.reason)
        assertFalse(bad.hasBackup)
        assertEquals("Other", name())

        done(session.import(ByteArrayInputStream(file.toByteArray())))
        assertEquals(before, hash())
    }

    @Test
    fun `an export that cannot be written fails`() = runTest {
        started()
        val full = object : OutputStream() {
            override fun write(b: Int) = throw IOException("no space")
        }

        val outcome = failed(session.export(full))

        assertEquals(SaveError.IO, outcome.reason)
        assertTrue(outcome.bytesNeeded > 0)
    }

    @Test
    fun `what a load dropped is reported`() = runTest {
        started()
        done(session.save("one"))
        assertEquals(emptyList<String>(), done(session.load("one")).report)
    }

    @Test
    fun `a tick that fails stops the simulation and nothing is saved over the autosaves`() = runTest {
        val state = started()
        session.stop()
        session.resume()
        val kept = File(folder, "auto.ppw").readBytes()
        session.setSpeed(Speed.MONTH)
        kit.run(1_000)
        kit.system.fail = true
        kit.run(1_000)

        assertEquals(30, kit.status.crashedAt)
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertTrue(kit.log.all.any { "the test system failed" in it })

        session.setSpeed(Speed.MONTH)
        assertEquals(Speed.PAUSED, kit.status.speed)
        val results = ArrayList<CommandResult>()
        session.send(Command.SetAir(AirPatch(oxygen = 1f))) { results += it }
        assertEquals(listOf<CommandResult>(CommandResult.Refused(Refusal.NOTHING_TO_AFFECT)), results)
        assertEquals(30, session.query { s, _ -> s.tick })

        assertEquals(SaveError.DAMAGED, failed(session.save("one")).reason)
        assertEquals(SaveError.DAMAGED, failed(session.export(ByteArrayOutputStream())).reason)
        session.stop()
        assertArrayEquals(kept, File(folder, "auto.ppw").readBytes())

        kit.system.fail = false
        done(session.load("auto"))
        assertNull(kit.status.crashedAt)
        assertEquals(listOf("auto.ppw"), files(), "the broken world is not autosaved")
        assertNotEquals(state.tick, session.query { s, _ -> s.tick })
    }

    @Test
    fun `a command that throws stops the simulation, and is answered`() {
        started()
        val results = ArrayList<CommandResult>()

        session.send(Command.UndoPaint) { results += it }

        assertEquals(listOf<CommandResult>(CommandResult.Refused(Refusal.NOTHING_TO_AFFECT)), results)
        assertEquals(0, kit.status.crashedAt)
    }

    @Test
    fun `a new world that cannot be built says so`() {
        kit.failToBuild = true
        session.start(world())

        assertEquals(0, kit.status.crashedAt)
        assertNull(session.latest.get())

        kit.failToBuild = false
        session.start(world())
        assertNull(kit.status.crashedAt)
        assertSame(kit.snapshot, session.latest.get())
    }
}
