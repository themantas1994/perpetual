package game.perpetual.app.screens.inspector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LabelledSlider
import game.perpetual.app.ui.SwitchRow
import game.perpetual.app.ui.TouchSize
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The tag of the scrolling form, for tests. */
internal const val INSPECTOR_FORM = "inspectorForm"

/** The tag of one field of a form. */
internal fun fieldTag(id: String) = "field:$id"

/** What was typed and moved, which a rotation keeps. */
private val FormValues = mapSaver<SnapshotStateMap<String, Any>>(
    save = { it.toMap() },
    restore = { kept -> mutableStateMapOf<String, Any>().apply { for ((id, value) in kept) if (value != null) put(id, value) } },
)

/** [form] with its fields. Apply sends one command for what was changed; a refusal keeps the form open. */
@Composable
internal fun FormView(form: Form, sender: CommandSender, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val values = rememberSaveable(saver = FormValues) { mutableStateMapOf() }
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()

    fun apply() {
        scope.launch {
            val now = form.again?.let { again -> sender.session.query { s, _ -> again(s) } } ?: form
            when (val outcome = now.outcome(if (now === form) values else form.changed(values))) {
                is Outcome.Send -> sender.send(outcome.command) { onDone() }
                Outcome.Unchanged -> onDone()
                Outcome.NotANumber -> sender.say(R.string.inspector_not_a_number)
            }
        }
    }

    Column(modifier.testTag(INSPECTOR_FORM).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text(
            stringResource(form.title),
            Modifier.padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        for (field in form.fields) {
            val label = field.arg?.let { stringResource(field.label, stringResource(it)) } ?: stringResource(field.label)
            when (field) {
                is Field.Amount -> {
                    val value = values[field.id] as Float? ?: field.initial
                    LabelledSlider(
                        label,
                        value,
                        field.range,
                        { values[field.id] = if (field.whole) it.roundToInt().toFloat() else it },
                        valueText = InspectorText.number(value, locale),
                        tag = fieldTag(field.id),
                    )
                }

                is Field.Text -> OutlinedTextField(
                    value = values[field.id] as String? ?: field.initial,
                    onValueChange = { values[field.id] = it },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (field.numeric) KeyboardType.Decimal else KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth().testTag(fieldTag(field.id)),
                )

                is Field.Pick -> {
                    Text(label, Modifier.padding(top = 8.dp))
                    val selected = values[field.id] as Int? ?: field.initial
                    Choices(
                        field.options,
                        field.options.firstOrNull { it.value == selected },
                        { option -> option.word?.let { stringResource(it) } ?: option.name.orEmpty() },
                        { values[field.id] = it.value },
                    )
                }

                is Field.Check -> SwitchRow(label, values[field.id] as Boolean? ?: field.initial, { values[field.id] = it })
            }
        }
        FlowRow(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Button(::apply, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.inspector_apply)) }
            TextButton(onDone, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.inspector_cancel)) }
        }
    }
}
