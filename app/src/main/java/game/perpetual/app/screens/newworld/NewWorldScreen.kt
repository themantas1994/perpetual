package game.perpetual.app.screens.newworld

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import game.perpetual.app.R
import game.perpetual.app.map.safeColour
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.Palette
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.saveFailureText
import game.perpetual.core.contracts.Deposit
import java.util.Random
import kotlin.math.roundToInt

private const val MIN_MEMORY_MB_FOR_LARGE = 192
private const val SEEDS = 100_000_000

private class NewWorldModel(session: SimSession, maker: WorldMaker, form: NewWorldForm) : ViewModel() {
    val state = NewWorldState(session, maker, viewModelScope, form)
}

private fun randomSeed(): String = Random().nextInt(SEEDS).toString()

/**
 * The New World screen (spec 10.3). [onCreated] gets the slot of the new world, which is running by then.
 */
@Composable
fun NewWorldScreen(
    session: SimSession,
    maker: WorldMaker,
    onCreated: (slot: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    palette: Palette = Palette.DEFAULT,
) {
    val context = LocalContext.current
    val defaultName = stringResource(R.string.newworld_default_name)
    val model = viewModel<NewWorldModel>(
        factory = viewModelFactory {
            initializer {
                NewWorldModel(session, maker, NewWorldForm(name = defaultName, seed = randomSeed()))
            }
        },
    )
    val lowMemory = remember {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).memoryClass < MIN_MEMORY_MB_FOR_LARGE
    }
    NewWorldContent(model.state, lowMemory, onCreated, onBack, modifier, palette)
}

@Composable
internal fun NewWorldContent(
    state: NewWorldState,
    lowMemory: Boolean,
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    palette: Palette = Palette.DEFAULT,
) {
    val form = state.form
    var more by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { state.start() }
    LaunchedEffect(state.createdSlot) {
        state.createdSlot?.let {
            state.consumeCreated()
            onCreated(it)
        }
    }
    // At the very end it is too late: leaving would leave the new world running behind the start screen
    BackHandler(state.creating, state::cancel)
    val view = LocalView.current
    DisposableEffect(state.creating) {
        // Nobody touches the screen meanwhile, and a phone that goes to sleep would stop the work
        view.keepScreenOn = state.creating
        onDispose { view.keepScreenOn = false }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.newworld_title), { if (state.creating) state.cancel() else onBack() })
        if (state.creating) {
            Text(stringResource(R.string.newworld_creating), style = MaterialTheme.typography.titleMedium)
            if (!form.blank) Text(stringResource(R.string.newworld_growing))
            val progress = state.progress
            if (progress == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.newworld_percent, (progress * 100).toInt()))
            }
            OutlinedButton(state::cancel, Modifier.heightIn(min = TouchSize), enabled = state.canCancel) {
                Text(stringResource(R.string.home_cancel))
            }
            return@Column
        }
        OutlinedTextField(
            value = form.name,
            onValueChange = { name -> state.change { it.copy(name = name) } },
            label = { Text(stringResource(R.string.newworld_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = form.seed,
                onValueChange = { seed -> state.change { it.copy(seed = seed) } },
                label = { Text(stringResource(R.string.newworld_seed)) },
                isError = form.seed.toLongOrNull() == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton({ state.change { it.copy(seed = randomSeed()) } }, Modifier.heightIn(min = TouchSize)) {
                Text(stringResource(R.string.newworld_random_seed))
            }
        }
        Text(stringResource(R.string.newworld_size))
        Choices(listOf(128, 192, 256), form.side, {
            stringResource(R.string.world_value_whole, it)
        }, { side -> state.change { it.copy(side = side) } })
        if (lowMemory && form.side == 256) Text(stringResource(R.string.newworld_low_memory))
        Text(stringResource(R.string.newworld_start))
        Choices(
            listOf(false, true),
            form.blank,
            { stringResource(if (it) R.string.newworld_start_blank else R.string.newworld_start_random) },
            { blank -> state.change { it.copy(blank = blank) } },
        )
        PreviewMap(state.preview, palette)
        Deposits(state.preview?.deposits)
        TextButton({ more = !more }, Modifier.heightIn(min = TouchSize)) {
            Text(stringResource(if (more) R.string.newworld_less else R.string.newworld_more))
        }
        if (more) MoreSettings(state)
        if (form.blank) Text(stringResource(R.string.newworld_blank_people)) else PeopleSettings(state)
        if (state.failed) Text(stringResource(R.string.newworld_failed))
        state.refused?.let {
            Text(stringResource(R.string.newworld_refused, saveFailureText(it)), color = MaterialTheme.colorScheme.error)
        }
        Button(state::create, Modifier.fillMaxWidth().heightIn(min = TouchSize), enabled = form.valid) {
            Text(stringResource(R.string.newworld_create))
        }
    }
}

@Composable
private fun PeopleSettings(state: NewWorldState) {
    val form = state.form
    LabelledSlider(
        label = stringResource(R.string.newworld_people),
        value = form.founders.toFloat(),
        range = 0f..MAX_FOUNDERS.toFloat(),
        valueText = stringResource(R.string.world_value_whole, form.founders),
        onChange = { v -> state.change { it.copy(founders = v.roundToInt()) } },
    )
    LabelledSlider(
        label = stringResource(R.string.newworld_perpetuals),
        value = minOf(form.perpetuals, form.founders).toFloat(),
        range = 0f..maxOf(form.founders, 1).toFloat(),
        valueText = stringResource(R.string.world_value_whole, minOf(form.perpetuals, form.founders)),
        onChange = { v -> state.change { it.copy(perpetuals = v.roundToInt()) } },
    )
}

@Composable
private fun PreviewMap(preview: Preview?, palette: Palette) {
    val image = remember(preview, palette) {
        preview?.let { p ->
            val colours = if (palette == Palette.DEFAULT) p.colours else IntArray(p.colours.size) { safeColour(p.colours[it]) }
            Bitmap.createBitmap(colours, p.side, p.side, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
    val size = Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f)
    if (image == null) {
        Text(stringResource(R.string.newworld_preview_wait), size)
    } else {
        Image(image, stringResource(R.string.newworld_preview), size, filterQuality = FilterQuality.None)
    }
}

/** What the land holds and lacks. It takes its full height before [present] is known, so that nothing below it moves under a finger. */
@Composable
private fun Deposits(present: Set<Deposit>?) {
    val names = Deposit.entries.associateWith { stringResource(depositName(it)) }
    Box {
        // All the words of both lists in a row, and one line for the break between them, are the most that they can take
        val all =
            stringResource(R.string.newworld_deposits, names.values.joinToString()) + " " +
                stringResource(R.string.newworld_deposits_none, "")
        Text(all + "\n ", Modifier.alpha(0f).clearAndSetSemantics {})
        if (present == null) return@Box
        val (there, missing) = Deposit.entries.partition { it in present }
        Column {
            if (there.isNotEmpty()) Text(stringResource(R.string.newworld_deposits, there.joinToString { names.getValue(it) }))
            if (missing.isNotEmpty()) Text(stringResource(R.string.newworld_deposits_none, missing.joinToString { names.getValue(it) }))
        }
    }
}

@Composable
private fun MoreSettings(state: NewWorldState) {
    val form = state.form
    LabelledSlider(
        label = stringResource(R.string.newworld_sea),
        value = form.seaLevel,
        range = 0f..1f,
        valueText = stringResource(R.string.newworld_percent, (form.seaLevel * 100).roundToInt()),
        onChange = { v -> state.change { it.copy(seaLevel = v) } },
    )
    LabelledSlider(
        label = stringResource(R.string.newworld_latitude),
        value = form.latitude,
        range = 0f..4f,
        onChange = { v -> state.change { it.copy(latitude = v) } },
    )
    LabelledSlider(
        label = stringResource(R.string.newworld_richness),
        value = form.richness,
        range = 0f..3f,
        onChange = { v -> state.change { it.copy(richness = v) } },
    )
    LabelledSlider(
        label = stringResource(R.string.laws_oxygen),
        value = form.air.oxygen,
        range = 0f..10f,
        onChange = { v -> state.change { it.copy(air = it.air.copy(oxygen = v)) } },
    )
    LabelledSlider(
        label = stringResource(R.string.laws_carbon_dioxide),
        value = form.air.carbonDioxide,
        range = 0f..10f,
        onChange = { v -> state.change { it.copy(air = it.air.copy(carbonDioxide = v)) } },
    )
    LabelledSlider(
        label = stringResource(R.string.laws_air_poison),
        value = form.air.poison,
        range = 0f..10f,
        onChange = { v -> state.change { it.copy(air = it.air.copy(poison = v)) } },
    )
    LabelledSlider(
        label = stringResource(R.string.laws_warmth),
        value = form.air.warmth,
        range = 0f..10f,
        onChange = { v -> state.change { it.copy(air = it.air.copy(warmth = v)) } },
    )
    LabelledSlider(
        label = stringResource(R.string.laws_rain),
        value = form.air.rain,
        range = 0f..10f,
        onChange = { v -> state.change { it.copy(air = it.air.copy(rain = v)) } },
    )
}

internal fun depositName(deposit: Deposit): Int = when (deposit) {
    Deposit.COPPER -> R.string.newworld_deposit_copper
    Deposit.TIN -> R.string.newworld_deposit_tin
    Deposit.LEAD -> R.string.newworld_deposit_lead
    Deposit.IRON -> R.string.newworld_deposit_iron
    Deposit.PRECIOUS_METAL -> R.string.newworld_deposit_precious_metal
    Deposit.LODESTONE -> R.string.newworld_deposit_lodestone
    Deposit.SULFUR -> R.string.newworld_deposit_sulfur
    Deposit.SALTPETRE -> R.string.newworld_deposit_saltpetre
    Deposit.COAL -> R.string.newworld_deposit_coal
    Deposit.OIL -> R.string.newworld_deposit_oil
    Deposit.BAUXITE -> R.string.newworld_deposit_bauxite
    Deposit.URANIUM -> R.string.newworld_deposit_uranium
}
