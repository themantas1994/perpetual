package game.perpetual.app.screens.inspector

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.text.eventText
import game.perpetual.app.ui.text.memoryText
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row

private val INSET = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)

/**
 * The sections of a view. [onNode] and [onForget] get a node's id; [onDeleteMemory] a memory's index. Where one is null, there
 * is no such control. [empty] is said where there are no rows at all, and [end] adds what comes after them.
 */
@Composable
internal fun RowList(
    sections: List<Pair<String, List<Row>>>,
    names: Names,
    select: (Ref) -> Unit,
    onNode: ((String) -> Unit)?,
    onForget: ((String) -> Unit)?,
    onDeleteMemory: ((Int) -> Unit)?,
    empty: Int?,
    modifier: Modifier = Modifier,
    end: LazyListScope.() -> Unit,
) {
    LazyColumn(modifier.fillMaxWidth().testTag(INSPECTOR_LIST)) {
        if (empty != null && sections.all { it.second.isEmpty() }) item { Text(stringResource(empty), INSET) }
        for ((key, rows) in sections) {
            item { Heading(key) }
            items(rows) { row ->
                when (row) {
                    is Row.Value -> ValueRow(row, names, onNode)
                    is Row.Bar -> BarRow(row, names, onNode, onForget)
                    is Row.Link -> LinkRow(row, names, select)
                    is Row.Story -> StoryRow(row, onDeleteMemory.takeIf { key == "memories" })
                }
            }
        }
        end()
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

/** A value that names a node opens it. */
@Composable
private fun ValueRow(row: Row.Value, names: Names, onNode: ((String) -> Unit)?) {
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val node = row.value.takeIf { it.startsWith("node:") }?.substringAfter(':')
    val open = if (node != null && onNode != null) {
        INSET.clickable(role = Role.Button) { onNode(node) }.heightIn(min = TouchSize)
    } else {
        INSET
    }
    LabelValue(
        InspectorText.labelText(res, row.label, names),
        InspectorText.valueText(res, row.label, row.value, locale, names),
        open,
    )
}

/** The number is written out too, so that the bar is not the only thing that tells it. A skill can be opened and forgotten. */
@Composable
private fun BarRow(row: Row.Bar, names: Names, onNode: ((String) -> Unit)?, onForget: ((String) -> Unit)?) {
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val name = InspectorText.labelText(res, row.label, names)
    val node = row.label.takeIf { it.startsWith("node:") }?.substringAfter(':')
    val value = res.getString(
        R.string.inspector_bar_value,
        InspectorText.number(row.value, locale),
        InspectorText.number(row.max, locale),
    )
    Column(INSET) {
        val open = if (node != null && onNode != null) {
            Modifier.clickable(role = Role.Button) { onNode(node) }.heightIn(min = TouchSize)
        } else {
            Modifier
        }
        Column(open.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            LabelValue(name, value, Modifier.fillMaxWidth())
            LinearProgressIndicator(
                progress = { if (row.max > 0f) (row.value / row.max).coerceIn(0f, 1f) else 0f },
                // The value is read out already; the bar would add a percentage with no name
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                drawStopIndicator = {},
            )
        }
        if (node != null && onForget != null) {
            val label = stringResource(R.string.inspector_forget_node, name)
            TextButton({ onForget(node) }, Modifier.heightIn(min = TouchSize).semantics { contentDescription = label }) {
                Text(stringResource(R.string.inspector_forget))
            }
        }
    }
}

@Composable
private fun LinkRow(row: Row.Link, names: Names, select: (Ref) -> Unit) {
    val res = LocalResources.current
    val label = InspectorText.labelText(res, row.label, names)
    val name = row.name
    TextButton(onClick = { select(row.ref) }, modifier = INSET.heightIn(min = TouchSize)) {
        Text(if (name == null) label else stringResource(R.string.inspector_link, label, name))
    }
}

/** A memory carries the index that `EditMemory` takes; an event does not. */
@Composable
private fun StoryRow(row: Row.Story, onDelete: ((Int) -> Unit)?) {
    val res = LocalResources.current
    Column(INSET) {
        Text(if (row.index >= 0) memoryText(res, row.event) else eventText(res, row.event))
        if (onDelete != null && row.index >= 0) {
            TextButton({ onDelete(row.index) }, Modifier.heightIn(min = TouchSize)) {
                Text(stringResource(R.string.inspector_delete_memory))
            }
        }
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
