package game.perpetual.app.logging

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SaveStore
import game.perpetual.app.session.SessionStatus
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.Settings
import game.perpetual.core.contracts.Stream
import game.perpetual.core.save.SaveCodec
import game.perpetual.core.save.SaveHeader
import game.perpetual.core.save.SaveMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.util.Base64

/** A save of more bytes is left out of the debug file. */
internal const val MAX_SAVE = 5_000_000

private const val BEGIN_SAVE = "-----BEGIN WORLD SAVE-----"
private const val END_SAVE = "-----END WORLD SAVE-----"

/** A simulation thread that has not answered after this long is stuck. */
private const val ANSWER_MILLIS = 10_000L
private const val MB = 1_000_000L

/** The memory in bytes and the screen in pixels. [memoryClassMb] is how much heap Android allows an app. */
class PhoneState(
    val memoryClassMb: Int,
    val heapUsed: Long,
    val heapMax: Long,
    val screenWidth: Int,
    val screenHeight: Int,
    val densityDpi: Int,
    val freeSpace: Long,
) {
    companion object {
        fun now(context: Context): PhoneState {
            val heap = Runtime.getRuntime()
            val screen = context.resources.displayMetrics
            return PhoneState(
                memoryClassMb = context.getSystemService(ActivityManager::class.java).memoryClass,
                heapUsed = heap.totalMemory() - heap.freeMemory(),
                heapMax = heap.maxMemory(),
                screenWidth = screen.widthPixels,
                screenHeight = screen.heightPixels,
                densityDpi = screen.densityDpi,
                freeSpace = StatFs(context.filesDir.path).availableBytes,
            )
        }
    }
}

/** How the session ran when the player asked for the file. The file picker that opens then pauses it. */
class Moment(val status: SessionStatus, val ticksPerSecond: Float) {
    companion object {
        fun of(session: SimSession) = Moment(session.status.value, session.latest.get()?.ticksPerSecond ?: 0f)
    }
}

/** Where the debug file finds what it tells. [worlds] is the folder of the saves. */
class DebugSource(
    val device: DeviceInfo,
    val buildType: String,
    val phone: () -> PhoneState,
    val settings: () -> Settings,
    val worlds: File,
    val lastCrash: () -> String?,
    val lastSpeedTest: () -> String?,
    val log: () -> List<String>,
)

/** Which world is in the debug file, or that the file could not be written. */
enum class DebugFileResult { OPEN_WORLD, AUTOSAVE, NO_WORLD, FAILED }

/** The world for the end of the file. [bytes] is null if there is none, and [note] says why or where it is from. */
private class WorldSave(val note: String, val bytes: ByteArray?)

private class OpenWorld(val header: SaveHeader, val save: ByteArrayOutputStream?, val fault: String?)

/**
 * Writes the debug file (decision 0004) into [out], which the player chose with the system picker; the caller closes it. First all
 * that can be read, then the open world as a save, or the newest autosave if none is open or the open one cannot be saved.
 *
 * It works without a [session], with no world and after a fault of the simulation, and it changes nothing. The open world is
 * turned into bytes on the simulation's thread, which takes as long as an autosave. Returns which world is in the file. Throws if
 * [out] cannot be written.
 */
suspend fun writeDebugFile(
    out: OutputStream,
    source: DebugSource,
    session: SimSession?,
    moment: Moment?,
    time: Instant,
    maxSave: Int = MAX_SAVE,
    answerMillis: Long = ANSWER_MILLIS,
): DebugFileResult = withContext(Dispatchers.IO) {
    var trouble: String? = null
    val open = try {
        session?.let { openWorld(it, source.device.appVersion, time, answerMillis) }
    } catch (e: TimeoutCancellationException) {
        trouble = "The simulation thread did not answer in ${answerMillis / 1000} seconds."
        null
    }
    val slots = session?.slots() ?: SaveStore(source.worlds).slots()
    val save = when {
        open?.save != null -> limited(open.save.toByteArray(), "the open world", maxSave)
        else -> autosave(source.worlds, slots, maxSave, listOfNotNull(trouble, open?.fault).joinToString(" "))
    }

    val text = buildString {
        appendLine("Perpetual debug file")
        appendLine("App version: ${source.device.appVersion} ${source.buildType}")
        appendLine("Made: $time")
        appendDevice(source.device)
        appendPhone(source.phone())
        appendLine()
        if (open == null) appendLine(trouble ?: "No world is open") else appendWorld(open.header)
        if (moment != null) appendMoment(moment)
        section("Settings", source.settings().toString().substringAfter('(').removeSuffix(")").split(", "))
        section("Saved worlds, the newest first", slots.map(::slotLine))
        section("Last crash", source.lastCrash()?.lines().orEmpty())
        section("Last speed test", source.lastSpeedTest()?.lines().orEmpty())
        section("Log", source.log())
    }
    out.write(withoutOutsidePlaces(text).encodeToByteArray())
    out.write("\nWorld save: ${save.note}\n".encodeToByteArray())
    if (save.bytes != null) {
        out.write("$BEGIN_SAVE\n".encodeToByteArray())
        out.write(Base64.getMimeEncoder(LINE, byteArrayOf('\n'.code.toByte())).encode(save.bytes))
        out.write("\n$END_SAVE\n".encodeToByteArray())
    }
    out.flush()
    when {
        save.bytes == null -> DebugFileResult.NO_WORLD
        open?.save != null -> DebugFileResult.OPEN_WORLD
        else -> DebugFileResult.AUTOSAVE
    }
}

private const val LINE = 76

/** Null if no world is open. The world of a run that stopped comes too, as it was when it stopped. */
private suspend fun openWorld(session: SimSession, version: String, time: Instant, answerMillis: Long): OpenWorld? = try {
    withTimeout(answerMillis) {
        session.query { s, ctx ->
            val bytes = ByteArrayOutputStream()
            val fault = try {
                val rng = Stream.entries.associateWith { ctx.rng(it).state }
                SaveCodec.write(s, rng, SaveMeta(time.toEpochMilli(), version), bytes)
                null
            } catch (e: Throwable) {
                "The open world could not be turned into a save: ${e.javaClass.simpleName}."
            }
            OpenWorld(headerOf(s, version, time.toEpochMilli()), bytes.takeIf { fault == null }, fault)
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalStateException) {
    null
}

private fun autosave(worlds: File, slots: List<SaveSlot>, limit: Int, trouble: String): WorldSave {
    val slot = slots.firstOrNull { SaveStore.isReserved(it.slot) && it.header != null }?.slot
        ?: return WorldSave("$trouble There is no autosave.".trim(), null)
    return try {
        limited(SaveStore(worlds).peek(slot), "$trouble The newest autosave, $slot".trim(), limit)
    } catch (e: IOException) {
        WorldSave("$trouble The newest autosave, $slot, could not be read.".trim(), null)
    }
}

private fun limited(bytes: ByteArray, from: String, limit: Int): WorldSave = if (bytes.size > limit) {
    WorldSave("$from. Left out: it has ${bytes.size} bytes, and more than $limit do not go into this file.", null)
} else {
    WorldSave("$from, ${bytes.size} bytes as base64. Decoded, it is a .ppw file.", bytes)
}

private fun StringBuilder.appendPhone(phone: PhoneState) {
    appendLine("Memory class: ${phone.memoryClassMb} MB")
    appendLine("Heap: ${phone.heapUsed / MB} MB of ${phone.heapMax / MB} MB")
    appendLine("Screen: ${phone.screenWidth} x ${phone.screenHeight} pixels, ${phone.densityDpi} dpi")
    appendLine("Free space: ${phone.freeSpace / MB} MB")
}

private fun StringBuilder.appendMoment(moment: Moment) {
    val status = moment.status
    appendLine("Speed: ${status.speed}, measured ${moment.ticksPerSecond} ticks a second")
    appendLine("Heat: ${status.heat}, at most ${status.frameCap} frames a second")
    if (status.crashedAt != null) appendLine("Stopped by a fault on day ${status.crashedAt}")
    status.saveFailed?.let { appendLine("The last autosave failed: ${it.reason}, ${it.bytesNeeded} bytes needed") }
}

private fun StringBuilder.section(title: String, lines: List<String>) {
    appendLine()
    appendLine(if (lines.isEmpty()) "$title: none" else "$title:")
    lines.forEach(::appendLine)
}

private fun slotLine(slot: SaveSlot): String {
    val h = slot.header ?: return "${slot.slot}: cannot be read"
    return "${slot.slot}: ${h.name}, day ${h.tick}, seed ${h.seed}, side ${h.side}, people ${h.people}, version ${h.gameVersion}, " +
        "tree ${h.treeVersion}, saved ${Instant.ofEpochMilli(h.savedAtMillis)}"
}

private val outside = Regex("""(?:content|file)://\S+|/(?:storage|sdcard|mnt)/\S+""")

/** The message of a fault can name a file of the player's, which is nobody's business (spec 11.4). */
private fun withoutOutsidePlaces(text: String): String = outside.replace(text, "<a place outside the app>")
