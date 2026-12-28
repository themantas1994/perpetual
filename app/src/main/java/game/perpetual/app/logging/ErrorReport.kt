package game.perpetual.app.logging

import android.os.Build
import game.perpetual.app.BuildConfig
import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.SimState
import game.perpetual.core.save.SaveHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant

/** What an error report says about the app and the phone. */
class DeviceInfo(val appVersion: String, val model: String, val androidVersion: String) {
    companion object {
        fun ofThisPhone() = DeviceInfo(
            BuildConfig.VERSION_NAME,
            "${Build.MANUFACTURER} ${Build.MODEL}",
            "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    }
}

/** The text of spec 11.4: app version, phone, Android version, the header of the world and the last 200 lines of the log. */
fun errorReport(device: DeviceInfo, world: SaveHeader?, lines: List<String>): String = buildString {
    appendLine("Perpetual error report")
    appendLine("App version: ${device.appVersion}")
    appendDevice(device)
    appendLine()
    if (world == null) appendLine("No world") else appendWorld(world)
    appendLine()
    appendLine("Log:")
    lines.takeLast(LINES).forEach(::appendLine)
}

internal fun StringBuilder.appendDevice(device: DeviceInfo) {
    appendLine("Device: ${device.model}")
    appendLine("Android: ${device.androidVersion}")
}

internal fun StringBuilder.appendWorld(world: SaveHeader) {
    appendLine("World: ${world.name}")
    appendLine("Time: day ${world.tick}")
    appendLine("Seed: ${world.seed}")
    appendLine("Side: ${world.side}")
    appendLine("People: ${world.people}")
    appendLine("Saved by version: ${world.gameVersion}, tree ${world.treeVersion}, at ${Instant.ofEpochMilli(world.savedAtMillis)}")
}

/** What a save made now would say about [state]. */
internal fun headerOf(state: SimState, gameVersion: String, millis: Long) = SaveHeader(
    state.name,
    state.tick,
    state.spec.seed,
    state.spec.side,
    state.humans.count,
    gameVersion,
    state.tree.version,
    millis,
)

/**
 * Writes the report into [out], a file that the player chose with the system picker; the caller closes it. Nothing is ever sent.
 * Throws if [out] cannot be written.
 */
suspend fun writeErrorReport(out: OutputStream, session: SimSession, log: LogFile, device: DeviceInfo) {
    val world = try {
        session.query { s, _ -> headerOf(s, device.appVersion, System.currentTimeMillis()) }
    } catch (e: IllegalStateException) {
        null // no world is open
    }
    withContext(Dispatchers.IO) {
        out.write(errorReport(device, world, log.lastLines(LINES)).encodeToByteArray())
        out.flush()
    }
}

private const val LINES = 200
