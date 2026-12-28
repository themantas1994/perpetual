package game.perpetual.core.save

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tick
import java.io.InputStream
import java.io.OutputStream

/** The app supplies the time, because the simulation never asks for it. */
class SaveMeta(val savedAtMillis: Long, val gameVersion: String)

/** What the list of saved worlds shows. It is read without loading the world. */
class SaveHeader(
    val name: String,
    val tick: Tick,
    val seed: Long,
    val side: Int,
    val people: Int,
    val gameVersion: String,
    val treeVersion: Int,
    val savedAtMillis: Long,
)

object SaveCodec {
    fun write(s: SimState, rng: Map<Stream, LongArray>, meta: SaveMeta, out: OutputStream): Unit = TODO("A2")

    fun read(input: InputStream, tree: TechTree): LoadResult = TODO("A2")

    /** Null if the header cannot be read. */
    fun readHeader(input: InputStream): SaveHeader? = TODO("A2")
}

sealed interface LoadResult {
    class Loaded(val state: SimState, val rng: Map<Stream, LongArray>, val report: List<String>) : LoadResult

    class Failed(val reason: SaveError) : LoadResult
}

enum class SaveError { NOT_A_SAVE, TOO_NEW, DAMAGED, TOO_LARGE, IO }
