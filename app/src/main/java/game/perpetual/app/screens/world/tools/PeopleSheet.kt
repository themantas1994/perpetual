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
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.SwitchRow
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.TileIndex
import kotlin.math.roundToInt

/** The oldest that the player can place (spec 8.1). */
private const val MAX_AGE = 100

/** The age of a Perpetual that the player places (spec 7.5). The command's age is not used for one. */
private const val PERPETUAL_AGE = 20

/** Who the next tap places. */
@Stable
class PlaceState {
    var sex by mutableStateOf(Sex.F)
    var age by mutableIntStateOf(20)
    var perpetual by mutableStateOf(false)

    fun command(tile: TileIndex): Command = Command.PlaceHuman(tile, sex, age.toFloat(), perpetual)

    companion object {
        /** So that a rotation keeps the choice. */
        val Saver = listSaver<PlaceState, Int>(
            save = { listOf(it.sex.ordinal, it.age, if (it.perpetual) 1 else 0) },
            restore = {
                PlaceState().apply {
                    sex = Sex.entries[it[0]]
                    age = it[1]
                    perpetual = it[2] == 1
                }
            },
        )
    }
}

/** The People tool (spec 10.5): each tap on the map places a person. */
fun peopleTool(state: PlaceState) = ExtraTool(
    label = R.string.tool_people,
    mapTool = MapTool.PLACE,
    onTap = { tile, sender -> sender.send(state.command(tile)) },
    sheet = { _, close -> PeopleSheet(state, close) },
)

@Composable
fun PeopleSheet(state: PlaceState, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.tool_people), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Choices(Sex.entries, state.sex, { stringResource(if (it == Sex.F) R.string.tool_woman else R.string.tool_man) }, { state.sex = it })
        if (state.perpetual) {
            Text(stringResource(R.string.tool_perpetual_age, PERPETUAL_AGE))
        } else {
            LabelledSlider(
                label = stringResource(R.string.tool_age),
                value = state.age.toFloat(),
                range = 0f..MAX_AGE.toFloat(),
                valueText = stringResource(R.string.world_value_whole, state.age),
                onChange = { state.age = it.roundToInt() },
            )
        }
        SwitchRow(stringResource(R.string.tool_perpetual), state.perpetual, { state.perpetual = it })
        Text(stringResource(R.string.tool_place_hint))
        Button(onDone, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.world_done)) }
    }
}
