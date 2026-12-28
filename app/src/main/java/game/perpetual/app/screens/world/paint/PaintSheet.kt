package game.perpetual.app.screens.world.paint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import game.perpetual.app.R
import game.perpetual.app.screens.laws.LawsData
import game.perpetual.app.screens.laws.MaterialEditor
import game.perpetual.app.screens.laws.draftOf
import game.perpetual.app.screens.laws.readLaws
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.RadioRow
import game.perpetual.app.ui.SwitchRow
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.WaterKind
import kotlin.math.roundToInt

/** The paint tool's sheet (spec 10.5). [data] is the world as last read, and [tabs] what can be painted. */
@Composable
fun PaintSheet(
    sender: CommandSender,
    state: PaintState,
    data: LawsData?,
    tabs: Set<PaintTab>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var newWaterAsked by remember { mutableStateOf(false) }
    var newMaterial by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.world_tool_paint), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Choices(PaintTab.entries.filter { it in tabs }, state.tab, { stringResource(tabName(it)) }, { state.tab = it })
        when (state.tab) {
            PaintTab.LAND -> {
                Choices(data?.materials.orEmpty().map { it.id }, state.material, { id ->
                    data?.materials?.firstOrNull { it.id == id }?.name.orEmpty()
                }, { state.material = it })
                OutlinedButton({ newMaterial = true }, Modifier.heightIn(min = TouchSize)) {
                    Text(stringResource(R.string.laws_new_material))
                }
            }

            PaintTab.WATER -> {
                val remove = stringResource(R.string.world_remove_water)
                Choices(data?.bodies.orEmpty().map { it.id } + 0, state.body, { id ->
                    if (id == 0) remove else data?.bodies?.firstOrNull { it.id == id }?.name.orEmpty()
                }, { state.body = it })
                OutlinedButton({ newWaterAsked = true }, Modifier.heightIn(min = TouchSize)) {
                    Text(stringResource(R.string.laws_new_water))
                }
            }

            PaintTab.PLANTS -> {
                SwitchRow(stringResource(R.string.world_erase_plants), state.erase, { state.erase = it })
                if (!state.erase) {
                    Choices(data?.plants.orEmpty().map { it.id }, state.plant, { id ->
                        data?.plants?.firstOrNull { it.id == id }?.name.orEmpty()
                    }, { state.plant = it })
                    LabelledSlider(
                        label = stringResource(R.string.world_plant_amount),
                        value = state.amount.toFloat(),
                        range = 1f..100f,
                        valueText = stringResource(R.string.world_value_whole, state.amount),
                        onChange = { state.amount = it.roundToInt() },
                    )
                }
            }
        }
        LabelledSlider(
            label = stringResource(R.string.world_brush),
            value = state.brush.toFloat(),
            range = 0f..MAX_BRUSH.toFloat(),
            valueText = stringResource(R.string.world_value_whole, state.brush),
            onChange = { state.brush = it.roundToInt() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Undo takes back land and water strokes; strokes of plants are not kept
            if (state.tab != PaintTab.PLANTS) {
                OutlinedButton({ sender.send(Command.UndoPaint) }, Modifier.heightIn(min = TouchSize)) {
                    Text(stringResource(R.string.world_undo))
                }
            }
            Button(onDone, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.world_done)) }
        }
        if (state.tab != PaintTab.PLANTS) Text(stringResource(R.string.world_undo_note))
    }
    if (newWaterAsked) {
        NewWaterDialog(sender, data?.bodies?.size ?: 0, { state.body = it }, { newWaterAsked = false })
    }
    if (newMaterial) {
        Dialog(onDismissRequest = { newMaterial = false }) {
            androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large) {
                MaterialEditor(
                    initial = draftOf(null as Material?),
                    onApply = { material ->
                        sender.send(Command.DefineMaterial(material)) { id ->
                            state.material = id
                            newMaterial = false
                        }
                    },
                    onCancel = { newMaterial = false },
                    sender = sender,
                )
            }
        }
    }
}

private fun tabName(tab: PaintTab): Int = when (tab) {
    PaintTab.LAND -> R.string.world_paint_land
    PaintTab.WATER -> R.string.world_paint_water
    PaintTab.PLANTS -> R.string.world_paint_plants
}

internal fun kindName(kind: WaterKind): Int = when (kind) {
    WaterKind.RIVER -> R.string.laws_flow_river
    WaterKind.LAKE -> R.string.laws_flow_lake
    WaterKind.SEA -> R.string.laws_flow_sea
}

@Composable
private fun NewWaterDialog(sender: CommandSender, bodies: Int, onMade: (Int) -> Unit, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(WaterKind.RIVER) }
    val names = WaterKind.entries.associateWith { stringResource(kindName(it)) }
    val name = stringResource(R.string.world_new_water_name, names.getValue(kind), bodies + 1)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.laws_new_water)) },
        text = {
            Column { for (k in WaterKind.entries) RadioRow(names.getValue(k), k == kind, { kind = k }) }
        },
        confirmButton = {
            TextButton({
                sender.send(Command.CreateWater(newWater(kind, name)), onMade)
                onClose()
            }) { Text(stringResource(R.string.world_make)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.home_cancel)) } },
    )
}

/** The world's materials, water and plants, read again after every command. */
@Composable
internal fun paintData(sender: CommandSender): LawsData? {
    val data by produceState<LawsData?>(null, sender, sender.changes) { value = readLaws(sender.session) ?: value }
    return data
}
