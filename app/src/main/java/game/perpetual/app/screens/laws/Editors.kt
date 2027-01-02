package game.perpetual.app.screens.laws

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.screens.newworld.depositName
import game.perpetual.app.screens.world.paint.kindName
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.SwitchRow
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.WaterKind
import kotlin.math.roundToInt

@Composable
private fun Editor(
    onApply: () -> Unit,
    onCancel: () -> Unit,
    sender: CommandSender,
    canApply: Boolean = true,
    fields: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fields()
        MessageBar(sender)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onCancel, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.home_cancel)) }
            Button(onApply, Modifier.heightIn(min = TouchSize), enabled = canApply) { Text(stringResource(R.string.laws_apply)) }
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.laws_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ColourField(colour: String, onChange: (String) -> Unit) {
    val value = parseColour(colour)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = colour,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.laws_colour)) },
            isError = value == null,
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.size(TouchSize).background(value?.let { Color(it) } ?: Color.Transparent))
    }
}

/** A value from 0 to 10, as most properties are. */
@Composable
private fun Property(label: Int, value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float> = 0f..10f) {
    LabelledSlider(stringResource(label), value, range, { onChange((it * 10).roundToInt() / 10f) })
}

@Composable
private fun Count(label: Int, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    LabelledSlider(
        label = stringResource(label),
        value = value.toFloat(),
        range = range.first.toFloat()..range.last.toFloat(),
        valueText = stringResource(R.string.world_value_whole, value),
        onChange = { onChange(it.roundToInt()) },
    )
}

/** The editor of a land material (spec 10.8), also used to make a new one from the paint sheet. */
@Composable
fun MaterialEditor(initial: MaterialDraft, onApply: (Material) -> Unit, onCancel: () -> Unit, sender: CommandSender) {
    var d by remember(initial) { mutableStateOf(initial) }
    Editor({ d.build()?.let(onApply) }, onCancel, sender, canApply = d.build() != null) {
        NameField(d.name) { d = d.copy(name = it) }
        ColourField(d.colour) { d = d.copy(colour = it) }
        Property(R.string.laws_hardness, d.hardness, { d = d.copy(hardness = it) })
        Property(R.string.laws_edge, d.edge, { d = d.copy(edge = it) })
        Property(R.string.laws_fertility, d.fertility, { d = d.copy(fertility = it) })
        Property(R.string.laws_poison, d.poison, { d = d.copy(poison = it) })
        Property(R.string.laws_fuel, d.fuel, { d = d.copy(fuel = it) })
        Text(stringResource(R.string.laws_deposits))
        for (deposit in Deposit.entries) {
            val i = deposit.ordinal
            Property(depositName(deposit), d.deposits[i], { v -> d = d.copy(deposits = d.deposits.toMutableList().also { it[i] = v }) })
        }
    }
}

@Composable
internal fun WaterEditor(initial: WaterDraft, onApply: (WaterDraft) -> Unit, onCancel: () -> Unit, sender: CommandSender) {
    var d by remember(initial) { mutableStateOf(initial) }
    Editor({ onApply(d) }, onCancel, sender) {
        NameField(d.name) { d = d.copy(name = it) }
        Text(stringResource(R.string.laws_flow))
        Choices(WaterKind.entries, d.kind, { stringResource(kindName(it)) }, { d = d.copy(kind = it) })
        Property(R.string.laws_salt, d.salt, { d = d.copy(salt = it) })
        Property(R.string.laws_poison, d.poison, { d = d.copy(poison = it) })
        Property(R.string.laws_acid, d.acid, { d = d.copy(acid = it) })
        Property(R.string.laws_nourishment, d.nourishment, { d = d.copy(nourishment = it) })
    }
}

private fun habitatName(habitat: Habitat): Int = when (habitat) {
    Habitat.LAND -> R.string.laws_habitat_land
    Habitat.SHORE -> R.string.laws_habitat_shore
    Habitat.WATER -> R.string.laws_habitat_water
}

private fun toleranceName(tol: Tol): Int = when (tol) {
    Tol.WARMTH_MIN -> R.string.laws_warmth_min
    Tol.WARMTH_MAX -> R.string.laws_warmth_max
    Tol.OXYGEN_MIN -> R.string.laws_oxygen_min
    Tol.POISON_MAX -> R.string.laws_poison_max
    Tol.SALT_MAX -> R.string.laws_salt_max
}

@Composable
private fun Living(habitat: Habitat, onHabitat: (Habitat) -> Unit, tolerance: List<Float>, onTolerance: (List<Float>) -> Unit) {
    Text(stringResource(R.string.laws_habitat))
    Choices(Habitat.entries, habitat, { stringResource(habitatName(it)) }, onHabitat)
    for (tol in Tol.entries) {
        val i = tol.ordinal
        Property(toleranceName(tol), tolerance[i], { v -> onTolerance(tolerance.toMutableList().also { it[i] = v }) })
    }
}

@Composable
internal fun PlantEditor(initial: PlantDraft, onApply: (PlantDraft) -> Unit, onCancel: () -> Unit, sender: CommandSender) {
    var d by remember(initial) { mutableStateOf(initial) }
    Editor({ onApply(d) }, onCancel, sender, canApply = d.build() != null) {
        NameField(d.name) { d = d.copy(name = it) }
        ColourField(d.colour) { d = d.copy(colour = it) }
        LabelledSlider(
            label = stringResource(R.string.laws_growth),
            value = d.growth,
            range = 0f..1f,
            valueText = stringResource(R.string.laws_value_fine, d.growth),
            onChange = { d = d.copy(growth = (it * 100).roundToInt() / 100f) },
        )
        Property(R.string.laws_woody, d.woody, { d = d.copy(woody = it) })
        Property(R.string.laws_fibre, d.fibre, { d = d.copy(fibre = it) })
        Property(R.string.laws_edible, d.edible, { d = d.copy(edible = it) })
        Property(R.string.laws_sap, d.sap, { d = d.copy(sap = it) })
        Living(d.habitat, { d = d.copy(habitat = it) }, d.tolerance, { d = d.copy(tolerance = it) })
    }
}

@Composable
private fun Diet(label: Int, names: List<Pair<Int, String>>, chosen: Set<Int>, onChange: (Set<Int>) -> Unit) {
    if (names.isEmpty()) return
    Text(stringResource(label))
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, name) in names) {
            val on = id in chosen
            FilterChip(selected = on, onClick = { onChange(if (on) chosen - id else chosen + id) }, label = { Text(name) })
        }
    }
}

@Composable
internal fun AnimalEditor(
    initial: AnimalDraft,
    data: LawsData,
    onApply: (AnimalDraft) -> Unit,
    onCancel: () -> Unit,
    sender: CommandSender,
) {
    var d by remember(initial) { mutableStateOf(initial) }
    Editor({ onApply(d) }, onCancel, sender, canApply = d.build() != null) {
        NameField(d.name) { d = d.copy(name = it) }
        ColourField(d.colour) { d = d.copy(colour = it) }
        Diet(R.string.laws_eats_plants, data.plants.map { it.id to it.name }, d.eatsPlants) { d = d.copy(eatsPlants = it) }
        Diet(R.string.laws_eats_animals, data.animals.map { it.id to it.name }, d.eatsAnimals) { d = d.copy(eatsAnimals = it) }
        if (d.eatsPlants.isEmpty() && d.eatsAnimals.isNotEmpty()) Text(stringResource(R.string.laws_hunter_note))
        Property(R.string.laws_size, d.size, { d = d.copy(size = it) })
        Property(R.string.laws_temper, d.temper, { d = d.copy(temper = it) })
        Count(R.string.laws_speed, d.speed, 0..12) { d = d.copy(speed = it) }
        Count(R.string.laws_litter, d.litter, 1..12) { d = d.copy(litter = it) }
        Count(R.string.laws_gestation, d.gestationDays, 1..700) { d = d.copy(gestationDays = it) }
        Count(R.string.laws_mature, d.matureDays, 1..3000) { d = d.copy(matureDays = it) }
        Count(R.string.laws_lifespan, d.lifespanDays / 365, 1..100) { d = d.copy(lifespanDays = it * 365) }
        SwitchRow(stringResource(R.string.laws_flies), d.flies, { d = d.copy(flies = it) })
        LabelledSlider(
            label = stringResource(R.string.laws_cap_share),
            value = d.capShare,
            range = 0f..0.5f,
            valueText = stringResource(R.string.newworld_percent, (d.capShare * 100).roundToInt()),
            onChange = { d = d.copy(capShare = (it * 100).roundToInt() / 100f) },
        )
        Living(d.habitat, { d = d.copy(habitat = it) }, d.tolerance, { d = d.copy(tolerance = it) })
    }
}
