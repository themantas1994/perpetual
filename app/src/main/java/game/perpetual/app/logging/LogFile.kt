package game.perpetual.app.logging

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * A text file that never grows past [maxBytes] (spec 11.4): when it is full, its oldest quarter or more goes. It never throws,
 * because a log that fails must not stop anything.
 */
class LogFile(private val file: File, private val maxBytes: Int = 512 * 1024) {
    @Synchronized
    fun append(entry: String) {
        var bytes = entry.encodeToByteArray()
        if (bytes.size > maxBytes / 4) bytes = bytes.copyOf(maxBytes / 4).also { it[it.lastIndex] = NEW_LINE }
        try {
            file.parentFile?.mkdirs()
            if (file.length() + bytes.size > maxBytes) cut(maxBytes / 4 * 3 - bytes.size)
            FileOutputStream(file, true).use { it.write(bytes) }
        } catch (e: IOException) {
            // There is nowhere left to say it
        }
    }

    /** The last [count] lines, the oldest first. */
    @Synchronized
    fun lastLines(count: Int): List<String> = try {
        if (file.isFile) file.readText().removeSuffix("\n").split('\n').takeLast(count) else emptyList()
    } catch (e: IOException) {
        emptyList()
    }

    /** Keeps the whole lines among the last [keep] bytes. */
    private fun cut(keep: Int) {
        val old = file.readBytes()
        var from = maxOf(0, old.size - keep)
        while (from > 0 && from < old.size && old[from - 1] != NEW_LINE) from++
        val shorter = File(file.path + ".tmp")
        shorter.writeBytes(old.copyOfRange(from, old.size))
        if (!shorter.renameTo(file)) file.delete()
    }

    private companion object {
        const val NEW_LINE = '\n'.code.toByte()
    }
}
