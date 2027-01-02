package game.perpetual.app.screens.people

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.screens.chronicle.readWorld
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.core.contracts.Ref

/** The tag of the list, for tests. */
const val PERPETUALS_LIST = "perpetualsList"

/**
 * Every Perpetual, living or waiting (spec 10.8), searched by present and former names. [onOpen] opens one in the inspector; the
 * star follows a living one. [onFollow] as in [ListActions].
 */
@Composable
fun PerpetualsScreen(
    session: SimSession,
    onOpen: (Ref) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onFollow: (human: Int, on: Boolean) -> Unit = { _, _ -> },
) {
    val sender = remember(session) { CommandSender(session) }
    val actions = rememberActions(sender, onFollow)
    var query by rememberSaveable { mutableStateOf("") }
    val read = readWorld(session, actions.changes) { s, _ -> readPerpetuals(s) }
    val all = read.value
    val shown = remember(all, query) { searchPerpetuals(all.orEmpty(), query) }
    Surface(modifier.fillMaxSize()) {
        Column {
            ScreenTitle(stringResource(R.string.perpetuals_title), onBack)
            MessageBar(sender)
            LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(PERPETUALS_LIST)) {
                item {
                    OutlinedTextField(
                        query,
                        { query = it },
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        label = { Text(stringResource(R.string.perpetuals_search)) },
                        singleLine = true,
                    )
                }
                if (read.failed) item { Text(stringResource(R.string.laws_unreadable), Modifier.padding(16.dp)) }
                if (all != null && shown.isEmpty()) {
                    val text = if (all.isEmpty()) R.string.perpetuals_none else R.string.people_none_found
                    item { Text(stringResource(text), Modifier.padding(16.dp)) }
                }
                items(shown, key = { it.soul }) { row -> PerpetualLine(row, actions) { onOpen(row.ref) } }
            }
        }
    }
    RemoveSoulNotice(actions)
}
