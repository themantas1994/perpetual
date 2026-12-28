package game.perpetual.tools.speed

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class SpeedTest {
    private fun printed(block: () -> Unit): String {
        val bytes = ByteArrayOutputStream()
        val before = System.out
        System.setOut(PrintStream(bytes, true, "UTF-8"))
        try {
            block()
        } finally {
            System.setOut(before)
        }
        return bytes.toString("UTF-8")
    }

    @Test
    fun `an option that is not known or has no number fails`() {
        assertEquals(2, speed(listOf("--fast")))
        assertEquals(2, speed(listOf("--ticks")))
        assertEquals(2, speed(listOf("--ticks", "many")))
        assertEquals(2, speed(listOf("--ticks", "0")))
        assertEquals(2, speed(listOf("--side", "8")))
        assertEquals(2, speed(listOf("--people", "10001")))
    }

    /** Uses the real world rules, so it passes only with them built. */
    @Test
    fun `it times the gate and says that no phone was measured`() {
        val out = printed { speed(listOf("--side", "32", "--people", "50", "--warmup", "0", "--ticks", "31")) }

        assertTrue("ticks a second" in out, out)
        assertTrue("not measured on a phone" in out, out)
        assertTrue("50 stand-in people, side 32" in out, out)
    }
}
