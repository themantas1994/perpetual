package game.perpetual.app.screens.chronicle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val REREAD_MS = 1_000L

/** What a screen has read of the world: nothing yet, a [value], or that it [failed] (spec 11.2). */
class WorldRead<T>(val value: T?, val failed: Boolean)

/**
 * Reads the world for a screen, and again when a day has passed or one of [keys] has changed, at most once a second. [read] runs on
 * the simulation thread: it copies out what it needs and changes nothing.
 */
@Composable
fun <T> readWorld(session: SimSession, vararg keys: Any?, read: (SimState, SimContext) -> T): WorldRead<T> {
    val result by produceState(WorldRead<T>(null, false), session, *keys) {
        var seen: Int? = null
        var first = true
        while (true) {
            val tick = session.latest.get()?.tick
            if (first || tick != seen) {
                value = try {
                    WorldRead(session.query(read), false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    WorldRead(value.value, true)
                }
                seen = tick
                first = false
            }
            delay(REREAD_MS)
        }
    }
    return result
}
