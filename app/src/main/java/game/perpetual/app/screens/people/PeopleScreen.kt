package game.perpetual.app.screens.people

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.screens.chronicle.readWorld
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LocalPerpetuals
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.core.contracts.Ref

/** The tag of the list, for tests. */
const val PEOPLE_LIST = "peopleList"

/** The people (spec 10.8): search, sort and filter, with the waiting souls on top. [onFollow] as in [ListActions]. */
@Composable
fun PeopleScreen(
    session: SimSession,
    onOpen: (Ref) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onFollow: (human: Int, on: Boolean) -> Unit = { _, _ -> },
) {
    val sender = remember(session) { CommandSender(session) }
    val actions = rememberActions(sender, onFollow)
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(PeopleSort.NAME) }
    var filter by rememberSaveable { mutableStateOf(PeopleFilter.ALL) }
    val read = readWorld(session, actions.changes) { s, _ -> readPeople(s) }
    val data = read.value
    val shown = remember(data, query, sort, filter) { shownPeople(data?.people.orEmpty(), query, sort, filter) }
    // Waiting souls are not people with an age or an illness, so they stand on top only of the list of everyone or of Perpetuals
    val waiting = remember(data, query, filter) {
        if (filter == PeopleFilter.ALL ||
            filter == PeopleFilter.PERPETUAL
        ) {
            searchPerpetuals(data?.waiting.orEmpty(), query)
        } else {
            emptyList()
        }
    }
    Surface(modifier.fillMaxSize()) {
        Column {
            ScreenTitle(stringResource(R.string.world_menu_people), onBack)
            MessageBar(sender)
            LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(PEOPLE_LIST)) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        OutlinedTextField(
                            query,
                            { query = it },
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.people_search)) },
                            singleLine = true,
                        )
                        Heading(R.string.people_sort)
                        Choices(PeopleSort.entries, sort, { stringResource(sortName(it)) }, { sort = it })
                        Heading(R.string.people_show)
                        val filters = if (LocalPerpetuals.current) PeopleFilter.entries else PeopleFilter.entries - PeopleFilter.PERPETUAL
                        Choices(filters, filter, { stringResource(filterName(it)) }, { filter = it })
                    }
                }
                if (read.failed) item { Text(stringResource(R.string.laws_unreadable), Modifier.padding(16.dp)) }
                if (waiting.isNotEmpty()) {
                    item { Heading(R.string.people_waiting, Modifier.padding(horizontal = 16.dp)) }
                    items(waiting, key = { "soul ${it.soul}" }) { row -> PerpetualLine(row, actions) { onOpen(row.ref) } }
                }
                if (data != null && shown.isEmpty() && waiting.isEmpty()) {
                    val text = if (data.people.isEmpty()) R.string.people_none else R.string.people_none_found
                    item { Text(stringResource(text), Modifier.padding(16.dp)) }
                }
                items(shown, key = { it.id }) { p -> PersonLine(p, actions) { onOpen(Ref.Human(p.id)) } }
            }
        }
    }
    RemoveSoulNotice(actions)
}

@Composable
private fun Heading(text: Int, modifier: Modifier = Modifier) {
    Text(stringResource(text), modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

private fun sortName(sort: PeopleSort): Int = when (sort) {
    PeopleSort.NAME -> R.string.people_sort_name
    PeopleSort.AGE -> R.string.people_sort_age
    PeopleSort.SKILL -> R.string.people_sort_skill
    PeopleSort.NODES -> R.string.people_sort_nodes
}

private fun filterName(filter: PeopleFilter): Int = when (filter) {
    PeopleFilter.ALL -> R.string.people_filter_all
    PeopleFilter.PERPETUAL -> R.string.people_filter_perpetual
    PeopleFilter.PINNED -> R.string.people_filter_pinned
    PeopleFilter.SICK -> R.string.people_filter_sick
}
