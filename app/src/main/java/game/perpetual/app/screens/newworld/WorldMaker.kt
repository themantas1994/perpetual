package game.perpetual.app.screens.newworld

import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.world.generateWorld
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Makes worlds for the New World screen, off the main thread. */
interface WorldMaker {
    /** The land and water only. */
    suspend fun preview(spec: WorldSpec): SimState

    /** The whole world, ready to be started. [onProgress] gets 0 to 1 and may be called from any thread. */
    suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState
}

/**
 * [generateWorld], then [finish], which adds what generation leaves out: plants and animals, the years of nature and the founders
 * (spec 2.11, steps 6 and 7). It reports how far it is.
 */
class GeneratingWorldMaker(
    private val tree: TechTree,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val finish: (state: SimState, onProgress: (Float) -> Unit) -> Unit = { _, _ -> },
) : WorldMaker {
    override suspend fun preview(spec: WorldSpec): SimState = withContext(dispatcher) { generateWorld(spec, tree) }

    override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState = withContext(dispatcher) {
        generateWorld(spec, tree).also { finish(it, onProgress) }
    }
}
