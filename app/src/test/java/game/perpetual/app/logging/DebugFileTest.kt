package game.perpetual.app.logging

import game.perpetual.app.fake.FakeSession
import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.Speed
import game.perpetual.app.settings.Settings
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Stream
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.save.LoadResult
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveHeader
import game.perpetual.core.save.SaveMeta
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.Base64

/** The debug file (decision 0004). */
class DebugFileTest {
    @TempDir
    lateinit var dir: File

    private val time = Instant.parse("2026-12-28T20:15:00Z")
    private val device = DeviceInfo("0.1.0", "samsung SM-S908B", "16 (API 36)")
    private val phone = PhoneState(256, 90_000_000, 268_435_456, 1080, 2316, 450, 12_000_000_000)

    private class NoWorld(private val slots: List<SaveSlot> = emptyList()) : FakeSession() {
        override suspend fun <T> query(read: (SimState, SimContext) -> T): T = error("there is no world")

        override suspend fun slots() = slots
    }

    private suspend fun fileOf(
        session: FakeSession?,
        moment: Moment? = session?.let(Moment::of),
        crash: String? = null,
        speedTest: String? = null,
        log: List<String> = emptyList(),
        maxSave: Int = MAX_SAVE,
    ): String {
        val out = ByteArrayOutputStream()
        val source = DebugSource(device, "debug", { phone }, { Settings(autosaveMinutes = 15) }, dir, { crash }, { speedTest }, { log })
        result = writeDebugFile(out, source, session, moment, time, maxSave, answerMillis = 1_000)
        return out.toString("UTF-8")
    }

    private var result: DebugFileResult? = null

    private fun saveIn(file: String): ByteArray {
        val block = file.substringAfter("-----BEGIN WORLD SAVE-----\n").substringBefore("-----END WORLD SAVE-----")
        return Base64.getMimeDecoder().decode(block)
    }

    private fun saved(state: SimState) = ByteArrayOutputStream().also { out ->
        val rng = Stream.entries.associateWith { longArrayOf(1, 2, 3, 4) }
        SaveCodec.write(state, rng, SaveMeta(5, "0.1.0"), out)
    }.toByteArray()

    private fun header(name: String) = SaveHeader(name, 400, 7, 128, 0, "0.1.0", 1, 1_798_416_000_000)

    @Test
    fun `it says what the app, the phone and the open world were`() = runTest {
        val session = FakeSession(makeState { name = "Ireka" }.also { it.tick = 800 })
        session.status.value = SessionStatus(Speed.MONTH, Heat.LIGHT, 30, crashedAt = 799)
        session.latest.set(Snapshot(16).also { it.ticksPerSecond = 17.5f })
        session.saved = listOf(SaveSlot("w-a", header("Ireka")), SaveSlot("auto-1", null))

        val file = fileOf(session, crash = "it fell", speedTest = "Mean: 300", log = List(700) { "line $it end" })

        for (part in listOf(
            "0.1.0 debug", "2026-12-28T20:15:00Z", "samsung SM-S908B", "16 (API 36)", "256 MB", "90 MB of 268 MB", "1080 x 2316",
            "450 dpi", "12000 MB", "World: Ireka", "day 800", "Seed: 1", "Side: 16", "MONTH", "17.5 ticks a second", "LIGHT",
            "Stopped by a fault on day 799", "autosaveMinutes=15", "w-a: Ireka", "auto-1: cannot be read", "it fell", "Mean: 300",
            "line 0 end", "line 699 end",
        )) {
            assertTrue(part in file, "$part is missing in\n${file.take(4_000)}")
        }
        assertTrue(file.indexOf("World: Ireka") < file.indexOf("line 0 end"))
        assertTrue(file.indexOf("line 699 end") < file.indexOf("-----BEGIN WORLD SAVE-----"))
    }

    @Test
    fun `the open world loads from it with its random numbers, and is not changed`() = runTest {
        val state = makeFullState()
        val context = makeContext(seed = 9)
        context.rng(Stream.NATURE).nextLong()
        val before = stateHash(state)
        val numbers = context.rng(Stream.NATURE).state

        val file = fileOf(FakeSession(state, context))

        val loaded = SaveCodec.read(saveIn(file).inputStream(), state.tree) as LoadResult.Loaded
        assertEquals(DebugFileResult.OPEN_WORLD, result)
        assertEquals(before, stateHash(loaded.state))
        assertArrayEquals(numbers, loaded.rng.getValue(Stream.NATURE))
        assertEquals(before, stateHash(state))
        assertArrayEquals(numbers, context.rng(Stream.NATURE).state)
    }

    @Test
    fun `with no world open it holds the newest autosave`() = runTest {
        val bytes = saved(makeState { name = "Autosaved" })
        File(dir, "auto-1.ppw").writeBytes(bytes)
        File(dir, "w-a.ppw").writeBytes(saved(makeState { name = "By hand" }))
        val slots = listOf(SaveSlot("w-a", header("By hand")), SaveSlot("auto-1", header("Autosaved")), SaveSlot("auto-2", header("Old")))

        val file = fileOf(NoWorld(slots))

        assertTrue("No world is open" in file)
        assertArrayEquals(bytes, saveIn(file))
        assertTrue("auto-1" in file.substringAfter("World save"))
        assertEquals(DebugFileResult.AUTOSAVE, result)
    }

    @Test
    fun `without a session it still finds the autosave`() = runTest {
        val bytes = saved(makeState())
        File(dir, "auto.ppw").writeBytes(bytes)
        assertArrayEquals(bytes, saveIn(fileOf(null)))
    }

    @Test
    fun `with nothing at all it is still a file`() = runTest {
        val file = fileOf(NoWorld())
        assertEquals(DebugFileResult.NO_WORLD, result)
        assertTrue("There is no autosave" in file, file)
        assertFalse("-----BEGIN WORLD SAVE-----" in file)
        assertTrue("Last crash: none" in file && "Last speed test: none" in file, file)
    }

    @Test
    fun `a save above the limit is left out, and it says so`() = runTest {
        assertEquals(5_000_000, MAX_SAVE)
        val file = fileOf(FakeSession(makeFullState()), maxSave = 1_000)
        assertFalse("-----BEGIN WORLD SAVE-----" in file)
        assertTrue("Left out" in file, file.takeLast(500))
        assertEquals(DebugFileResult.NO_WORLD, result)
    }

    @Test
    fun `a simulation thread that does not answer does not hold it up`() = runTest {
        File(dir, "auto.ppw").writeBytes(saved(makeState()))
        val stuck = object : FakeSession() {
            override suspend fun <T> query(read: (SimState, SimContext) -> T): T = awaitCancellation()
        }
        stuck.saved = listOf(SaveSlot("auto", header("Before")))

        val file = fileOf(stuck)

        assertTrue("did not answer" in file, file.take(2_000))
        assertTrue(saveIn(file).isNotEmpty())
    }

    @Test
    fun `an open world that cannot be saved is replaced by the newest autosave`() = runTest {
        val bytes = saved(makeState())
        File(dir, "auto.ppw").writeBytes(bytes)
        val session = FakeSession(makeState())
        session.state.name = "x".repeat(20_000_000) // more than a header may hold
        session.saved = listOf(SaveSlot("auto", header("Before")))

        val file = fileOf(session)

        assertTrue("could not be turned into a save" in file)
        assertArrayEquals(bytes, saveIn(file))
    }

    @Test
    fun `places outside the app are not named`() = runTest {
        val crash = "FileNotFoundException: content://media/external/file/12 and /storage/emulated/0/Download/taxes.pdf: gone"
        val file = fileOf(NoWorld(), crash = crash, log = listOf("read file:///sdcard/secret.txt now"))
        for (hidden in listOf("content://", "taxes", "secret")) assertFalse(hidden in file, hidden)
        assertTrue("FileNotFoundException" in file && "gone" in file)
    }

    @Test
    fun `a crash is kept for the next start and then handed on`() {
        val kept = KeptText(File(dir, "logs/last-crash.txt"))
        assertEquals(null, kept.read())
        var handedOn: Throwable? = null
        val fault = IllegalStateException("the reason")

        CrashKeeper(kept, "0.1.0", { 1_798_416_000_000 }) { _, e -> handedOn = e }.uncaughtException(Thread.currentThread(), fault)

        assertEquals(fault, handedOn)
        val text = KeptText(File(dir, "logs/last-crash.txt")).read()!!
        for (part in listOf("2026-12-28T00:00:00Z", "0.1.0", Thread.currentThread().name, "IllegalStateException: the reason", "at ")) {
            assertTrue(part in text, part)
        }
    }

    @Test
    fun `a crash that cannot be kept is handed on all the same`() {
        File(dir, "logs").writeText("a file where the folder should be")
        var handedOn = false
        CrashKeeper(KeptText(File(dir, "logs/last-crash.txt")), "0.1.0") { _, _ -> handedOn = true }
            .uncaughtException(Thread.currentThread(), RuntimeException())
        assertTrue(handedOn)
    }
}
