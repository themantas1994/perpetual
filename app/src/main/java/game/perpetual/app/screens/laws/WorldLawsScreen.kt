package game.perpetual.app.screens.laws

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.LinkRow
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.PlantSpecies
import kotlin.math.abs
import kotlin.math.roundToInt

enum class LawTab { AIR, WATER, LAND, PLANTS, ANIMALS }

private const val NOTHING = Int.MIN_VALUE

/** The laws of the world (spec 10.8). Only the [tabs] that the caller offers are shown. */
@Composable
fun WorldLawsScreen(session: SimSession, onBack: () -> Unit, modifier: Modifier = Modifier, tabs: Set<LawTab> = LawTab.entries.toSet()) {
    val sender = remember(session) { CommandSender(session) }
    var tab by rememberSaveable { mutableStateOf(LawTab.entries.first { it in tabs }) }

    /** The id of what is being edited, -1 for a new one. */
    var editing by rememberSaveable { mutableIntStateOf(NOTHING) }
    val data by produceState<LawsData?>(null, session, sender.changes) { value = readLaws(session) ?: value }
    val close = { editing = NOTHING }
    BackHandler(editing != NOTHING, close)
    Column(modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ScreenTitle(stringResource(R.string.laws_title), if (editing == NOTHING) onBack else close)
        val world = data
        if (world == null) {
            Text(stringResource(R.string.laws_unreadable))
            return@Column
        }
        if (editing == NOTHING) {
            Choices(LawTab.entries.filter { it in tabs }, tab, { stringResource(tabName(it)) }, { tab = it })
            MessageBar(sender)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    LawTab.AIR -> AirTab(world, sender)
                    LawTab.WATER -> Items(world.bodies.map { it.id to it.name }, null, { editing = it })
                    LawTab.LAND -> Items(world.materials.map { it.id to it.name }, R.string.laws_new_material, { editing = it })
                    LawTab.PLANTS -> Items(world.plants.map { it.id to it.name }, R.string.laws_new_plant, { editing = it })
                    LawTab.ANIMALS -> Items(world.animals.map { it.id to it.name }, R.string.laws_new_animal, { editing = it })
                }
                if (tab == LawTab.WATER) NewWater(sender, world.bodies.size)
            }
        } else {
            val done: (Int) -> Unit = { close() }
            when (tab) {
                LawTab.AIR -> Unit

                LawTab.WATER -> world.bodies.firstOrNull { it.id == editing }?.let { body ->
                    WaterEditor(body, { sender.send(Command.EditWater(it.build()), done) }, close, sender)
                }

                LawTab.LAND -> MaterialEditor(
                    world.materials.firstOrNull { it.id == editing } ?: draftOf(null as Material?),
                    { sender.send(Command.DefineMaterial(it), done) },
                    close,
                    sender,
                )

                LawTab.PLANTS -> PlantEditor(
                    world.plants.firstOrNull { it.id == editing } ?: draftOf(null as PlantSpecies?),
                    { draft -> draft.build()?.let { sender.send(Command.DefinePlant(it), done) } },
                    close,
                    sender,
                )

                LawTab.ANIMALS -> AnimalEditor(
                    world.animals.firstOrNull { it.id == editing } ?: draftOf(null as game.perpetual.core.contracts.AnimalSpecies?),
                    world,
                    { draft -> draft.build()?.let { sender.send(Command.DefineAnimal(it), done) } },
                    close,
                    sender,
                )
            }
        }
    }
}

private fun tabName(tab: LawTab): Int = when (tab) {
    LawTab.AIR -> R.string.laws_tab_air
    LawTab.WATER -> R.string.laws_tab_water
    LawTab.LAND -> R.string.laws_tab_land
    LawTab.PLANTS -> R.string.laws_tab_plants
    LawTab.ANIMALS -> R.string.laws_tab_animals
}

@Composable
private fun Items(items: List<Pair<Int, String>>, new: Int?, onOpen: (Int) -> Unit) {
    if (new != null) {
        OutlinedButton({ onOpen(-1) }, Modifier.heightIn(min = TouchSize)) { Text(stringResource(new)) }
    }
    if (items.isEmpty()) Text(stringResource(R.string.laws_none))
    for ((id, name) in items) LinkRow(name, { onOpen(id) })
}

@Composable
private fun NewWater(sender: CommandSender, bodies: Int) {
    val names = game.perpetual.core.contracts.WaterKind.entries.associateWith {
        stringResource(game.perpetual.app.screens.world.paint.kindName(it))
    }
    for ((kind, flow) in names) {
        val name = stringResource(R.string.world_new_water_name, flow, bodies + 1)
        OutlinedButton(
            { sender.send(Command.CreateWater(game.perpetual.app.screens.world.paint.newWater(kind, name))) },
            Modifier.heightIn(min = TouchSize),
        ) { Text(stringResource(R.string.laws_new_water_of, flow)) }
    }
}

@Composable
private fun AirTab(data: LawsData, sender: CommandSender) {
    for (which in AirValue.entries) {
        val base = which.of(data.airBase)
        var value by remember(which, base) { mutableFloatStateOf(base) }
        val label = stringResource(airName(which))
        LabelledSlider(
            label = label,
            value = value,
            range = 0f..10f,
            onChange = { value = (it * 10).roundToInt() / 10f },
            tag = which.name,
            onDone = { if (value != base) sender.send(Command.SetAir(which.patch(value))) },
        )
        Text(stringResource(R.string.laws_air_line, label, value, airLine(which, value)))
        val now = which.of(data.air)
        if (abs(now - base) >= 0.1f) Text(stringResource(R.string.laws_air_now, now))
    }
}

private fun airName(which: AirValue): Int = when (which) {
    AirValue.OXYGEN -> R.string.laws_oxygen
    AirValue.CARBON_DIOXIDE -> R.string.laws_carbon_dioxide
    AirValue.POISON -> R.string.laws_air_poison
    AirValue.WARMTH -> R.string.laws_warmth
    AirValue.RAIN -> R.string.laws_rain
}

@Composable
private fun airLine(which: AirValue, value: Float): String = when (airNote(which, value)) {
    AirNote.NO_BREATH -> stringResource(R.string.laws_note_no_breath)
    AirNote.NO_FIRE -> stringResource(R.string.laws_note_no_fire)
    AirNote.FIRE -> stringResource(R.string.laws_note_fire)
    AirNote.NO_PLANTS -> stringResource(R.string.laws_note_no_plants)
    AirNote.PLANTS -> stringResource(R.string.laws_note_plants)
    AirNote.GREENHOUSE -> stringResource(R.string.laws_note_greenhouse)
    AirNote.CLEAN -> stringResource(R.string.laws_note_clean)
    AirNote.POISONED -> stringResource(R.string.laws_note_poisoned)
    AirNote.FREEZING -> stringResource(R.string.laws_note_freezing, celsius(value))
    AirNote.WARM -> stringResource(R.string.laws_note_warm, celsius(value))
    AirNote.NO_RAIN -> stringResource(R.string.laws_note_no_rain)
    AirNote.DRY -> stringResource(R.string.laws_note_dry)
    AirNote.FLOODS -> stringResource(R.string.laws_note_floods)
}
