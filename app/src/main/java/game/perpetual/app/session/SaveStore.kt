package game.perpetual.app.session

import game.perpetual.core.save.SaveCodec
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

/** Renames [from] to [to] in one step, over what was there. */
private fun renameInOneStep(from: File, to: File) {
    Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE)
}

/**
 * The saved worlds in [folder] (spec 9.7): one file `<slot>.ppw` each, written to `<slot>.tmp`, flushed to disk and renamed, with
 * the one before kept as `<slot>.bak`. Not thread safe: the session gives it one thread at a time.
 */
class SaveStore(private val folder: File, private val rename: (File, File) -> Unit = ::renameInOneStep) {
    fun write(slot: String, bytes: ByteArray) = write(slot) { it.write(bytes) }

    /** Replaces the save in [slot] by what [content] writes. If it throws, the slot is left as it was. */
    fun write(slot: String, content: (OutputStream) -> Unit) {
        recover(slot)
        val temporary = fill(slot, content)
        if (file(slot).exists()) move(file(slot), backupFile(slot))
        move(temporary, file(slot))
    }

    /** Keeps the last three autosaves: `auto-1` is the newest. Nothing moves until the new one is on disk. */
    fun writeAutosave(content: (OutputStream) -> Unit) {
        val temporary = fill(AUTOSAVES.first(), content)
        for (i in AUTOSAVES.lastIndex downTo 1) {
            val newer = file(AUTOSAVES[i - 1])
            if (newer.exists()) move(newer, file(AUTOSAVES[i]))
        }
        move(temporary, file(AUTOSAVES.first()))
    }

    fun writeAutosave(bytes: ByteArray) = writeAutosave { it.write(bytes) }

    /**
     * The save of [slot], or with [backup] the one before it; the caller closes it. A later write does not change what it reads.
     * Throws [IOException] if there is none.
     */
    fun open(slot: String, backup: Boolean): InputStream {
        recover(slot)
        return (if (backup) backupFile(slot) else file(slot)).inputStream().buffered()
    }

    /** The bytes of the save in [slot]. It moves no file, so it may run beside the session. Throws [IOException] if there is none. */
    fun peek(slot: String): ByteArray = file(slot).readBytes()

    fun hasBackup(slot: String): Boolean = backupFile(slot).isFile

    /** Every slot, the newest first. One whose header cannot be read has none and is placed by the time of its file. */
    fun slots(): List<SaveSlot> {
        val names = folder.list().orEmpty().filter { it.endsWith(SAVE) || it.endsWith(BACKUP) }
        return names.map { it.substringBeforeLast('.') }.filter(::isName).distinct().sorted()
            .mapNotNull(::slot)
            .sortedByDescending { (slot, time) -> slot.header?.savedAtMillis ?: time }
            .map { it.first }
    }

    private fun slot(name: String): Pair<SaveSlot, Long>? {
        recover(name)
        val file = file(name)
        // With only a backup left, it is listed without a header, so that the player can still ask for it
        if (!file.isFile && !hasBackup(name)) return null
        val header = try {
            file.inputStream().buffered().use(SaveCodec::readHeader)
        } catch (e: IOException) {
            null
        }
        return SaveSlot(name, header) to file.lastModified()
    }

    /** A write that stopped between its two renames left only the backup: that becomes the save again. */
    private fun recover(slot: String) {
        if (file(slot).exists() || !backupFile(slot).isFile) return
        try {
            move(backupFile(slot), file(slot))
        } catch (e: IOException) {
            // The backup stays where it is and can still be asked for
        }
    }

    private fun fill(slot: String, content: (OutputStream) -> Unit): File {
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("the folder of the saves cannot be made")
        val temporary = File(folder, "$slot.tmp")
        try {
            FileOutputStream(temporary).use {
                content(it)
                it.flush()
                it.fd.sync()
            }
        } catch (e: IOException) {
            temporary.delete() // to give the space back
            throw e
        }
        return temporary
    }

    private fun move(from: File, to: File) = rename(from, to)

    private fun file(slot: String) = File(folder, slot + SAVE)

    private fun backupFile(slot: String) = File(folder, slot + BACKUP)

    companion object {
        /** The slot that leaving the game writes. */
        const val LEFT = "auto"

        /** The slots of the autosaves, the newest first. */
        val AUTOSAVES = listOf("auto-1", "auto-2", "auto-3")

        private const val SAVE = ".ppw"
        private const val BACKUP = ".bak"
        private val NAME = Regex("[a-z0-9-]+")

        /** A slot is a file name of `a` to `z`, `0` to `9` and `-` (spec 13.3). */
        fun isName(slot: String): Boolean = NAME.matches(slot)

        /** Reserved slots are the game's own: the player may load them but not save to them. */
        fun isReserved(slot: String): Boolean = slot == LEFT || slot in AUTOSAVES
    }
}
