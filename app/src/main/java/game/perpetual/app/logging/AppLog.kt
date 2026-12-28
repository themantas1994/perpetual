package game.perpetual.app.logging

import android.content.Context
import game.perpetual.app.BuildConfig
import game.perpetual.core.contracts.Log
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class Level { ERROR, WARN, INFO, DEBUG }

/** Where a debug build also writes: logcat. */
fun interface Console {
    fun print(level: Level, message: String, cause: Throwable?)
}

/**
 * The app's [Log] (spec 11.4): warnings and errors go into [file], and every level to [console] if there is one. Nobody may put
 * the player's file names or anything from outside the app into a message.
 */
class AppLog(private val file: LogFile, private val millis: () -> Long = System::currentTimeMillis, private val console: Console? = null) :
    Log {
    override fun error(message: String, cause: Throwable?) = write(Level.ERROR, message, cause)

    override fun warn(message: String) = write(Level.WARN, message)

    override fun info(message: String) = write(Level.INFO, message)

    override fun debug(message: String) = write(Level.DEBUG, message)

    private fun write(level: Level, message: String, cause: Throwable? = null) {
        console?.print(level, message, cause)
        if (level > Level.WARN) return
        val time = Instant.ofEpochMilli(millis()).truncatedTo(ChronoUnit.SECONDS)
        file.append("$time $level $message\n" + cause?.stackTraceToString().orEmpty())
    }

    companion object {
        /** The log file of this app. */
        fun file(context: Context) = LogFile(File(context.filesDir, "logs/perpetual.log"))

        /** A log into [file] that also writes to logcat in a debug build. */
        fun open(file: LogFile) = AppLog(file, console = if (BuildConfig.DEBUG) Logcat else null)
    }
}

private object Logcat : Console {
    private const val TAG = "Perpetual"

    override fun print(level: Level, message: String, cause: Throwable?) {
        when (level) {
            Level.ERROR -> android.util.Log.e(TAG, message, cause)
            Level.WARN -> android.util.Log.w(TAG, message)
            Level.INFO -> android.util.Log.i(TAG, message)
            Level.DEBUG -> android.util.Log.d(TAG, message)
        }
    }
}
