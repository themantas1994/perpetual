package game.perpetual.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R

/** The smallest touch target (spec 10.11). */
val TouchSize = 48.dp

/** The top line of a screen that opens over the map. */
@Composable
fun ScreenTitle(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val back = stringResource(R.string.settings_back)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onBack,
            Modifier.heightIn(min = TouchSize).semantics {
                contentDescription = back
            },
        ) { Text(stringResource(R.string.settings_back_sign)) }
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

/** A slider with its name and value. [onDone] is called when the finger lifts. */
@Composable
fun LabelledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String = stringResource(R.string.world_value_decimal, value),
    tag: String = label,
    onDone: () -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.world_slider_label, label, valueText))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            onValueChangeFinished = onDone,
            modifier = Modifier.testTag(tag).semantics { contentDescription = label },
        )
    }
}

/** A chip whose choice shows as a tick too, not by its colour alone (spec 10.11). */
@Composable
fun CheckChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        // A screen reader is told that it is selected already
        leadingIcon = if (selected) ({ Text("✓", Modifier.clearAndSetSemantics {}) }) else null,
    )
}

/** A row of choices of which one is taken. */
@Composable
fun <T> Choices(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            CheckChip(option == selected, { onSelect(option) }) { Text(label(option)) }
        }
    }
}

/** As [Choices], for many names where there is little height: one line that scrolls sideways. [end] stands after the last of them. */
@Composable
fun ChoiceLine(
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((id, name) in options) CheckChip(id == selected, { onSelect(id) }) { Text(name) }
        end()
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = TouchSize).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = TouchSize).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

/** A line that opens something. */
@Composable
fun LinkRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = TouchSize).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label)
    }
}

/** Why something did not happen. It stays until it is tapped. */
@Composable
fun MessageBar(sender: CommandSender, modifier: Modifier = Modifier) {
    val message = sender.message ?: return
    Surface(
        onClick = sender::dismiss,
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = modifier.fillMaxWidth().heightIn(min = TouchSize).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(stringResource(message), Modifier.padding(12.dp))
    }
}

/** A message with one or two answers. [extra] and [more] are actions that leave it open. */
@Composable
fun Notice(
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    dismiss: String? = null,
    onDismiss: () -> Unit = onConfirm,
    extra: Pair<String, () -> Unit>? = null,
    more: Pair<String, () -> Unit>? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onConfirm) { Text(confirm) } },
        dismissButton = {
            if (more != null) TextButton(more.second) { Text(more.first) }
            if (extra != null) TextButton(extra.second) { Text(extra.first) }
            if (dismiss != null) TextButton(onDismiss) { Text(dismiss) }
        },
    )
}
