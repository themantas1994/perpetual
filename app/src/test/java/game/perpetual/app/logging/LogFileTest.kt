package game.perpetual.app.logging

import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.save.SaveHeader
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File

/** The log of spec 11.4. */
class LogFileTest {
    @TempDir
    lateinit var dir: File

    private val file by lazy { File(dir, "logs/perpetual.log") }
    private val console = ArrayList<String>()

    private fun log(debug: Boolean = false) = AppLog(
        LogFile(file),
        millis = { 1_798_416_000_000 },
        console = if (debug) Console { level, message, _ -> console += "$level $message" } else null,
    )

    @Test
    fun `the file holds warnings and errors only`() {
        val log = log()
        log.debug("a debug line")
        log.info("an info line")
        log.warn("a warning")
        log.error("an error", IllegalStateException("the reason"))

        val text = file.readText()
        assertFalse("debug line" in text || "info line" in text)
        assertTrue("2026-12-28T00:00:00Z WARN a warning\n" in text, text)
        assertTrue("ERROR an error\n" in text)
        assertTrue("java.lang.IllegalStateException: the reason" in text)
        assertTrue(console.isEmpty())
    }

    @Test
    fun `a debug build sends every level to logcat`() {
        val log = log(debug = true)
        log.debug("d")
        log.info("i")
        log.warn("w")
        log.error("e")

        assertEquals(listOf("DEBUG d", "INFO i", "WARN w", "ERROR e"), console)
    }

    @Test
    fun `the file never passes 512 KB and keeps the newest lines`() {
        val log = log()
        val filler = "x".repeat(1000)
        repeat(2000) {
            log.warn("line $it $filler")
            assertTrue(file.length() <= 512 * 1024, "${file.length()}")
        }

        val lines = file.readLines()
        assertTrue(lines.last().contains("line 1999 "))
        assertTrue(lines.first().startsWith("2026-"), "no half line at the start")
        assertTrue(lines.size > 300, "${lines.size}")
        assertEquals(listOf("line 1997", "line 1998", "line 1999"), LogFile(file).lastLines(3).map { it.substringAfter("WARN ").take(9) })
    }

    @Test
    fun `one huge entry is cut to fit`() {
        log().warn("y".repeat(2_000_000))
        assertTrue(file.length() <= 512 * 1024)
    }

    @Test
    fun `a log that cannot be written does not stop anything`() {
        file.parentFile!!.parentFile!!.mkdirs()
        file.parentFile!!.writeText("a file where the folder should be")

        log().error("an error")

        assertEquals(emptyList<String>(), LogFile(file).lastLines(10))
    }

    @Test
    fun `an exported report names the open world and works without one`() = runTest {
        val session = FakeSession(makeState { name = "Ireka" })
        val device = DeviceInfo("0.1.0", "maker model", "16 (API 36)")
        val log = log()
        log.error("it broke")
        val out = ByteArrayOutputStream()

        writeErrorReport(out, session, LogFile(file), device)

        val report = out.toString()
        assertTrue("World: Ireka" in report && "ERROR it broke" in report, report)

        val none = object : FakeSession() {
            override suspend fun <T> query(read: (SimState, SimContext) -> T): T = error("there is no world")
        }
        out.reset()
        writeErrorReport(out, none, LogFile(file), device)
        assertTrue("No world" in out.toString())
    }

    @Test
    fun `an error report has the app, the phone, the world and the last 200 lines`() {
        val log = log()
        repeat(300) { log.warn("line $it end") }
        val header = SaveHeader("Ireka", 400, 48213377, 192, 4102, "0.1.0", 1, 1_798_416_000_000)

        val report = errorReport(DeviceInfo("0.1.0", "samsung SM-S908B", "16 (API 36)"), header, LogFile(file).lastLines(200))

        for (part in listOf("0.1.0", "samsung SM-S908B", "16 (API 36)", "Ireka", "48213377", "192", "4102", "day 400")) {
            assertTrue(part in report, part)
        }
        assertTrue("line 299 end" in report)
        assertTrue("line 100 end" in report)
        assertFalse("line 99 end" in report)
        assertTrue("No world" in errorReport(DeviceInfo("0.1.0", "m", "v"), null, emptyList()))
    }
}
