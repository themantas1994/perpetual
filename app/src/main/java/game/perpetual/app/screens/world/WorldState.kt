package game.perpetual.app.screens.world

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import game.perpetual.app.map.MapTool
import game.perpetual.app.session.Speed
import game.perpetual.app.ui.CommandSender
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex

/** The entries of the ☰ menu (spec 10.4). Only those that the caller offers are shown. */
enum class WorldMenuItem { CHRONICLE, PEOPLE, TECH_TREE, WORLD_LAWS, MAP_MODES, SAVE, EXPORT, SETTINGS, HELP, HOME }

/**
 * A tool beside Look and Paint: Life, People, Events. [sheet] is drawn while the tool is on, and [onTap] gets the taps on the map.
 * Both send their commands through the sender, which shows a refusal.
 */
class ExtraTool(
    @param:StringRes val label: Int,
    val mapTool: MapTool,
    val onTap: (TileIndex, CommandSender) -> Unit,
    val sheet: @Composable (CommandSender, close: () -> Unit) -> Unit,
)

/** Which tool is on: [LOOK], [PAINT] or the position of an [ExtraTool]. */
data class ToolChoice(val index: Int) {
    fun extra(extras: List<ExtraTool>): ExtraTool? = extras.getOrNull(index)

    fun mapTool(extras: List<ExtraTool>): MapTool = if (this == PAINT) MapTool.PAINT else extra(extras)?.mapTool ?: MapTool.LOOK

    companion object {
        val LOOK = ToolChoice(-2)
        val PAINT = ToolChoice(-1)
    }
}

enum class BackStep { CLOSE_INSPECTOR, CLOSE_MENU, CLOSE_TOOL, LEAVE }

/** What the back button does (spec 10.1): the top sheet goes first, then the tool, then the world. */
fun backStep(inspecting: Boolean, menuOpen: Boolean, tool: ToolChoice): BackStep = when {
    inspecting -> BackStep.CLOSE_INSPECTOR
    menuOpen -> BackStep.CLOSE_MENU
    tool != ToolChoice.LOOK -> BackStep.CLOSE_TOOL
    else -> BackStep.LEAVE
}

val Speed.ticksPerSecond: Float
    get() = when (this) {
        Speed.PAUSED -> 0f
        Speed.DAY -> 1f
        Speed.WEEK -> 7f
        Speed.MONTH -> 30f
        Speed.MAX -> Float.POSITIVE_INFINITY
    }

// A little under the chosen rate is only the jitter of measuring it
private const val RATE_SLACK = 0.9f

fun showRate(speed: Speed, measured: Float): Boolean = speed != Speed.PAUSED && measured < speed.ticksPerSecond * RATE_SLACK

/** What the lines around the map show, copied out of a snapshot, which may not be kept. */
data class Hud(val tick: Tick, val people: Int, val perpetuals: Int, val animals: Int, val ticksPerSecond: Float, val newest: SimEvent?)

fun hudOf(s: Snapshot?): Hud? =
    s?.let { Hud(it.tick, it.stats.people, it.stats.perpetuals, it.stats.animals, it.ticksPerSecond, it.news.lastOrNull()) }

/** Picks out the news that arrived since the player opened the screen. */
class NewsTracker {
    private var looked = false
    private var last: SimEvent? = null

    fun see(newest: SimEvent?): SimEvent? {
        val fresh = newest.takeIf { looked && it !== last }
        looked = true
        last = newest
        return fresh
    }
}

/** The tiles of a round brush of [radius] around [centre], in the order of their index. */
fun brushTiles(centre: TileIndex, radius: Int, side: Int): IntArray {
    val cx = centre % side
    val cy = centre / side
    val tiles = ArrayList<Int>()
    for (y in maxOf(0, cy - radius)..minOf(side - 1, cy + radius)) {
        for (x in maxOf(0, cx - radius)..minOf(side - 1, cx + radius)) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) tiles += y * side + x
        }
    }
    return tiles.toIntArray()
}

/** The layouts of spec 10.10, by the size of the window in dp. */
enum class WorldLayout { PHONE, SIDEWAYS, MEDIUM, WIDE }

fun layoutFor(width: Int, height: Int): WorldLayout = when {
    height < 600 && width > height -> WorldLayout.SIDEWAYS
    width < 600 -> WorldLayout.PHONE
    width < 840 -> WorldLayout.MEDIUM
    else -> WorldLayout.WIDE
}
