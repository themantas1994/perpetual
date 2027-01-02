package game.perpetual.app.screens.inspector

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.LinkRow
import game.perpetual.app.ui.TouchSize

/** The tags of the search box and of the list of nodes, for tests. */
internal const val NODE_SEARCH = "nodeSearch"
internal const val NODE_LIST = "nodeList"

/** The nodes that the person does not know yet, by name. [owned] holds `node:<id>` of those they do; [onPick] gets an index. */
@Composable
internal fun NodePicker(
    title: String,
    nodes: Nodes,
    owned: Set<String>,
    names: Names,
    onPick: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val named = remember(nodes.ids, names) { nodes.ids.map(names::node) }
    val offered = nodes.ids.indices.filter { "node:${nodes.ids[it]}" !in owned && named[it].contains(search.trim(), ignoreCase = true) }
    Column(modifier.padding(horizontal = 16.dp)) {
        Text(
            stringResource(R.string.inspector_give_title, title),
            Modifier.padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text(stringResource(R.string.inspector_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag(NODE_SEARCH),
        )
        TextButton(onCancel, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.inspector_cancel)) }
        if (offered.isEmpty()) Text(stringResource(R.string.inspector_no_nodes))
        LazyColumn(Modifier.weight(1f, fill = false).testTag(NODE_LIST)) {
            items(offered, key = { it }) { node -> LinkRow(named[node], { onPick(node) }) }
        }
    }
}
