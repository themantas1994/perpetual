package game.perpetual.app.screens.newworld

import game.perpetual.app.BuildConfig
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.growLife
import game.perpetual.core.world.generateWorld
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Makes worlds for the New World screen, off the main thread. */
interface WorldMaker {
    /** The land and water only. */
    suspend fun preview(spec: WorldSpec): SimState

    /**
     * The whole world, ready to be started. [onProgress] gets 0 to 1 and may be called from any thread. It takes seconds, and ends
     * soon after it is cancelled.
     */
    suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState
}

/** [generateWorld], then [growLife]: plants, animals and their first five years (spec 2.11, step 6). Founders come with stage 3. */
class GeneratingWorldMaker(
    private val tree: TechTree,
    private val log: Log? = null,
    private val strict: Boolean = BuildConfig.DEBUG,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : WorldMaker {
    override suspend fun preview(spec: WorldSpec): SimState = withContext(dispatcher) { generateWorld(spec, tree) }

    override suspend fun create(spec: WorldSpec, onProgress: (Float) -> Unit): SimState = withContext(dispatcher) {
        try {
            generateWorld(spec, tree).also { state ->
                growLife(state, log, strict) {
                    ensureActive()
                    onProgress(it)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.error("a new world could not be made", e)
            throw e
        }
    }
}
