package game.perpetual.app.screens.chronicle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.Choices
import game.perpetual.app.ui.LocalPerpetuals
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.text.eventText
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.TileIndex

/** The tag of the list of entries, for tests. */
const val CHRONICLE_LIST = "chronicleList"

/** The chronicle over the map (spec 10.8). [about] scrolls to the newest entry about it. */
@Composable
fun ChronicleScreen(
    session: SimSession,
    onGoTo: (TileIndex) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    about: Ref? = null,
) {
    Surface(modifier.fillMaxSize()) {
        Column {
            ScreenTitle(stringResource(R.string.world_menu_chronicle), onBack)
            ChroniclePanel(session, onGoTo, Modifier.weight(1f), about)
        }
    }
}

/** The list alone, which can also stand docked beside the map from 840 dp (spec 10.10). */
@Composable
fun ChroniclePanel(session: SimSession, onGoTo: (TileIndex) -> Unit, modifier: Modifier = Modifier, about: Ref? = null) {
    var filter by rememberSaveable { mutableStateOf(ChronicleFilter.ALL) }
    val read = readWorld(session) { s, _ -> readChronicle(s) }
    val data = read.value
    val years = remember(data, filter) { data?.let { chronicleYears(it, filter) }.orEmpty() }
    val list = rememberLazyListState()
    var scrolled by rememberSaveable(about?.toString()) { mutableStateOf(false) }
    LaunchedEffect(data != null, about) {
        if (about == null || data == null || scrolled) return@LaunchedEffect
        // Item 0 is the filters; then each year has a heading before its entries
        var item = 1
        for (year in years) {
            item++
            val found = year.entries.indexOfFirst { isAbout(it, about) }
            if (found >= 0) {
                list.scrollToItem(item + found)
                break
            }
            item += year.entries.size
        }
        scrolled = true
    }
    val res = LocalResources.current
    LazyColumn(modifier.fillMaxWidth().testTag(CHRONICLE_LIST), list) {
        item(key = "filters") {
            Choices(
                if (LocalPerpetuals.current) ChronicleFilter.entries else ChronicleFilter.entries - ChronicleFilter.PERPETUALS,
                filter,
                { stringResource(filterName(it)) },
                { filter = it },
                Modifier.padding(horizontal = 12.dp),
            )
        }
        if (read.failed) item(key = "failed") { Line(stringResource(R.string.laws_unreadable)) }
        if (data != null && years.isEmpty()) item(key = "empty") { Line(stringResource(R.string.chronicle_empty)) }
        for (year in years) {
            item(key = "year ${year.year}") { YearHeading(year) }
            items(year.entries, key = { data!!.keyOf(it) }) { Entry(eventText(res, it), it, data?.pinned.orEmpty(), onGoTo) }
        }
    }
}

@Composable
private fun YearHeading(year: ChronicleYear) {
    Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(stringResource(R.string.chronicle_year, year.year), style = MaterialTheme.typography.titleMedium)
        year.totals?.let {
            val births = pluralStringResource(R.plurals.chronicle_births, it.births, it.births)
            val deaths = pluralStringResource(R.plurals.chronicle_deaths, it.deaths, it.deaths)
            Text(stringResource(R.string.chronicle_totals, births, deaths), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** One entry; a tap goes to where it happened. The star marks someone who is followed (spec 10.6). */
@Composable
private fun Entry(text: String, e: SimEvent, pinned: Set<Int>, onGoTo: (TileIndex) -> Unit) {
    val go = if (e.tile >= 0) Modifier.clickable(role = Role.Button) { onGoTo(e.tile) } else Modifier
    Row(
        Modifier.fillMaxWidth().then(go).heightIn(min = TouchSize).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val followed = e.actor in pinned && e.kind != EventKind.EXTINCTION
        Text(if (followed) stringResource(R.string.chronicle_followed, text) else text)
    }
}

@Composable
private fun Line(text: String) = Text(text, Modifier.padding(16.dp))

private fun filterName(filter: ChronicleFilter): Int = when (filter) {
    ChronicleFilter.ALL -> R.string.chronicle_filter_all
    ChronicleFilter.FIRSTS -> R.string.chronicle_filter_firsts
    ChronicleFilter.PINNED_DEATHS -> R.string.chronicle_filter_pinned_deaths
    ChronicleFilter.DISASTERS -> R.string.chronicle_filter_disasters
    ChronicleFilter.LOSSES -> R.string.chronicle_filter_losses
    ChronicleFilter.PERPETUALS -> R.string.chronicle_filter_perpetuals
}
