package game.perpetual.core.save

import kotlinx.serialization.json.JsonObject

/** One chunk as it lies in the file: [stored] is deflated and [rawLength] is its length before that. */
internal class Chunk(val rawLength: Int, val stored: ByteArray)

/** A file as it was read, before anything is made of it: what a migration works on. */
internal class SaveFile(var header: JsonObject, val chunks: MutableMap<String, Chunk>)

/** Older formats are brought up to today's one version at a time, and then read like a new file (spec 9.7). */
internal object Migrations {
    /**
     * `steps[n - 1]` is `migrateNtoN+1`: it turns a file of version n into one of version n + 1. A change of the format adds a step
     * here and a sample save `vN.ppw` to the tests. Version 1 is the first, so there is no step yet.
     */
    private val steps: List<(SaveFile) -> Unit> = emptyList()

    /** The version that is written. */
    val current: Int = steps.size + 1

    fun bringUpToDate(file: SaveFile, version: Int) {
        for (step in version until current) steps[step - 1](file)
    }
}
