package game.perpetual.app.logging

import android.content.Context
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit

/** One text in [file] that outlives the app's process; a new one replaces it. It never throws. */
class KeptText(private val file: File) {
    fun keep(text: String) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(text)
        } catch (e: IOException) {
            // It is only for the debug file, which then says that there is none
        }
    }

    /** Null if nothing was kept. */
    fun read(): String? = try {
        if (file.isFile) file.readText() else null
    } catch (e: IOException) {
        null
    }

    companion object {
        fun lastCrash(context: Context) = KeptText(File(context.filesDir, "logs/last-crash.txt"))

        fun lastSpeedTest(context: Context) = KeptText(File(context.filesDir, "logs/last-speed-test.txt"))
    }
}

/** Keeps the fault that ends the app in [kept], for the debug file of a later start, and hands it on to [next], which ends it. */
class CrashKeeper(
    private val kept: KeptText,
    private val version: String,
    private val millis: () -> Long = System::currentTimeMillis,
    private val next: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, fault: Throwable) {
        try {
            val time = Instant.ofEpochMilli(millis()).truncatedTo(ChronoUnit.SECONDS)
            kept.keep("$time, version $version, thread ${thread.name}\n${fault.stackTraceToString()}")
        } catch (e: Throwable) {
            // Out of memory, for one. The first fault matters more
        }
        next?.uncaughtException(thread, fault)
    }
}
