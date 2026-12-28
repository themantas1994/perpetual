package game.perpetual.app.screens.inspector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import game.perpetual.app.R
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.text.eventText
import game.perpetual.app.ui.text.memoryText
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import androidx.compose.foundation.layout.Row as Line

/** The tag of the list of rows, for tests. */
internal const val INSPECTOR_LIST = "inspectorList"

/**
 * What [SimSession.inspect] shows, or nothing if nothing is selected. It only reads. The host places it, as a bottom sheet or a
 * side panel (spec 10.10), and gives it a bounded height; the rows scroll. Closing also takes the selection away.
 */
@Composable
fun InspectorSheet(session: SimSession, onClose: () -> Unit) {
    val inspect by session.inspect.collectAsStateWithLifecycle()
    val view = inspect ?: return
    Surface(Modifier.fillMaxWidth()) {
        Column {
            Line(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (view.gone) stringResource(R.string.inspector_gone) else view.title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(
                    onClick = {
                        session.select(null)
                        onClose()
                    },
                ) { Text(stringResource(R.string.inspector_close)) }
            }
            LazyColumn(Modifier.fillMaxWidth().testTag(INSPECTOR_LIST)) {
                for ((key, rows) in view.sections) {
                    item { Heading(key) }
                    items(rows) { InspectorRow(it, session::select) }
                }
            }
        }
    }
}

@Composable
private fun Heading(key: String) {
    Text(
        InspectorText.section(key)?.let { stringResource(it) } ?: key,
        Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun InspectorRow(row: Row, select: (Ref) -> Unit) {
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val inset = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)

    fun label(key: String): String = InspectorText.label(key)?.let(res::getString) ?: key

    when (row) {
        is Row.Value -> LabelValue(label(row.label), InspectorText.valueText(res, row.label, row.value, locale), inset)

        // The number is written out too, so that the bar is not the only thing that tells it
        is Row.Bar -> Column(inset.semantics(mergeDescendants = true) {}) {
            val value = res.getString(
                R.string.inspector_bar_value,
                InspectorText.number(row.value, locale),
                InspectorText.number(row.max, locale),
            )
            LabelValue(label(row.label), value, Modifier.fillMaxWidth())
            LinearProgressIndicator(
                progress = { if (row.max > 0f) (row.value / row.max).coerceIn(0f, 1f) else 0f },
                // The value is read out already; the bar would add a percentage with no name
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                drawStopIndicator = {},
            )
        }

        is Row.Link -> TextButton(onClick = { select(row.ref) }, modifier = inset) { Text(label(row.label)) }

        is Row.Story -> Text(if (row.index >= 0) memoryText(res, row.event) else eventText(res, row.event), inset)
    }
}

/**
 * A name on the left and what it is on the right, read out as one. Where both do not fit, as with large text (spec 10.11), the
 * value goes on a line of its own, so that neither is squeezed.
 */
@Composable
private fun LabelValue(name: String, value: String, modifier: Modifier) {
    FlowRow(modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
