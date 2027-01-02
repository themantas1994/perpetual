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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import game.perpetual.app.R
import game.perpetual.app.map.MapTool
import game.perpetual.app.screens.laws.AnimalEditor
import game.perpetual.app.screens.laws.LawsData
import game.perpetual.app.screens.laws.draftOf
import game.perpetual.app.screens.world.ExtraTool
import game.perpetual.app.screens.world.paint.worldData
import game.perpetual.app.ui.ChoiceLine
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.TileIndex
import kotlin.math.roundToInt

/** The most that one command places (spec 8.1). */
private const val MAX_COUNT = 100

/** What the next tap places. */
@Stable
class LifeState {
    /** An animal species' id, or -1 while none is chosen. */
    var species by mutableIntStateOf(-1)
    var count by mutableIntStateOf(10)

    fun command(tile: TileIndex): Command? = if (species < 0) null else Command.SpawnAnimals(species, tile, count)

    companion object {
        /** So that a rotation keeps the choice. */
        val Saver = listSaver<LifeState, Int>(
            save = { listOf(it.species, it.count) },
            restore = {
                LifeState().apply {
                    species = it[0]
                    count = it[1]
                }
            },
        )
    }
}

/** The Life tool (spec 10.5): each tap on the map places animals. */
fun lifeTool(state: LifeState) = ExtraTool(
    label = R.string.world_tool_life,
    mapTool = MapTool.PLACE,
    onTap = { tile, sender -> state.command(tile)?.let { sender.send(it) } ?: sender.say(R.string.world_choose_animal) },
    sheet = { sender, close -> LifeSheet(sender, state, worldData(sender), close) },
)

/** The Life tool's sheet. [data] is the world as last read. */
@Composable
fun LifeSheet(sender: CommandSender, state: LifeState, data: LawsData?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    var newAnimal by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.world_tool_life), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        ChoiceLine(data?.animals.orEmpty().map { it.id to it.name }, state.species, { state.species = it }) {
            OutlinedButton({ newAnimal = true }, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.laws_new_animal)) }
        }
        LabelledSlider(
            label = stringResource(R.string.world_life_count),
            value = state.count.toFloat(),
            range = 1f..MAX_COUNT.toFloat(),
            valueText = stringResource(R.string.world_value_whole, state.count),
            onChange = { state.count = it.roundToInt() },
        )
        Text(stringResource(R.string.world_life_hint))
        Button(onDone, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.world_done)) }
    }
    if (newAnimal && data != null) {
        Dialog(onDismissRequest = { newAnimal = false }) {
            Surface(shape = MaterialTheme.shapes.large) {
                AnimalEditor(
                    initial = draftOf(null as AnimalSpecies?),
                    data = data,
                    onApply = { draft ->
                        draft.build()?.let { animal ->
                            sender.send(Command.DefineAnimal(animal)) { id ->
                                state.species = id
                                newAnimal = false
                            }
                        }
                    },
                    onCancel = { newAnimal = false },
                    sender = sender,
                )
            }
        }
    }
}
