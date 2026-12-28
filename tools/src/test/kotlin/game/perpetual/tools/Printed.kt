package game.perpetual.tools

import java.io.ByteArrayOutputStream
import java.io.PrintStream

/** What [block] writes to the standard output. */
internal fun printed(block: () -> Unit): String {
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
