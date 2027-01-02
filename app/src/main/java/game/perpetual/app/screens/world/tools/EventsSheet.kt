package game.perpetual.app.screens.world.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.map.MapTool
import game.perpetual.app.screens.world.ExtraTool
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.Notice
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.TileIndex
import kotlin.math.roundToInt

/** The widest circle of a disaster (spec 8.1). */
private const val MAX_RADIUS = 20

/** What the next tap brings about. */
@Stable
class EventState {
    var kind by mutableStateOf(DisasterKind.STORM)
    var radius by mutableIntStateOf(5)

    /** Where a world-wide disaster was asked for, or -1: the sheet asks before it is sent. */
    var asked by mutableIntStateOf(-1)

    /** A drought covers the whole world, so it is asked about first (spec 10.5). */
    val worldWide: Boolean get() = kind == DisasterKind.DROUGHT

    fun command(tile: TileIndex): Command = Command.Disaster(kind, tile, radius)

    fun tap(tile: TileIndex, sender: CommandSender) {
        if (worldWide) asked = tile else sender.send(command(tile))
    }

    companion object {
        /** So that a rotation keeps the choice. */
        val Saver = listSaver<EventState, Int>(
            save = { listOf(it.kind.ordinal, it.radius, it.asked) },
            restore = {
                EventState().apply {
                    kind = DisasterKind.entries[it[0]]
                    radius = it[1]
                    asked = it[2]
                }
            },
        )
    }
}

/** The Events tool (spec 10.5, 8.2): a tap on the map brings the chosen disaster there. */
fun eventsTool(state: EventState) = ExtraTool(
    label = R.string.tool_events,
    mapTool = MapTool.PLACE,
    onTap = state::tap,
    sheet = { sender, close -> EventsSheet(sender, state, close) },
)

@Composable
fun EventsSheet(sender: CommandSender, state: EventState, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.tool_events), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Choices(DisasterKind.entries, state.kind, { stringResource(disasterName(it)) }, { state.kind = it })
        if (state.worldWide) {
            Text(stringResource(R.string.tool_world_wide))
            OutlinedButton({ state.asked = 0 }, Modifier.heightIn(min = TouchSize)) {
                Text(stringResource(R.string.tool_start_drought))
            }
        } else {
            LabelledSlider(
                label = stringResource(R.string.tool_radius),
                value = state.radius.toFloat(),
                range = 1f..MAX_RADIUS.toFloat(),
                valueText = stringResource(R.string.world_value_whole, state.radius),
                onChange = { state.radius = it.roundToInt() },
            )
            Text(stringResource(R.string.tool_event_hint))
        }
        Button(onDone, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.world_done)) }
    }
    val asked = state.asked
    if (asked >= 0 && state.worldWide) {
        Notice(
            text = stringResource(R.string.tool_drought_ask),
            confirm = stringResource(R.string.tool_start_drought),
            onConfirm = {
                state.asked = -1
                sender.send(state.command(asked))
            },
            dismiss = stringResource(R.string.home_cancel),
            onDismiss = { state.asked = -1 },
        )
    }
}

private fun disasterName(kind: DisasterKind): Int = when (kind) {
    DisasterKind.STORM -> R.string.tool_storm
    DisasterKind.DROUGHT -> R.string.tool_drought
    DisasterKind.FLOOD -> R.string.tool_flood
    DisasterKind.FIRE -> R.string.tool_fire
    DisasterKind.DISEASE -> R.string.tool_disease
    DisasterKind.CALM -> R.string.tool_calm
}
