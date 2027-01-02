package game.perpetual.app.screens.tree

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.screens.chronicle.readWorld
import game.perpetual.app.screens.newworld.depositName
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.text.actionName
import game.perpetual.app.ui.text.nodeName
import game.perpetual.app.ui.text.phenomenonName
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.ResourceTag

/** The tag of the list of nodes, for tests. */
const val TREE_LIST = "treeList"

/** The tag of a node's page, for tests. */
const val NODE_PAGE = "nodePage"

/**
 * The tech tree (spec 10.7): a list by era, and a page for each node. With [person] the page shows what they meet of it and lets
 * the player give it to them. [node] opens that page at once.
 */
@Composable
fun TreeScreen(
    session: SimSession,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    person: Int? = null,
    node: Int? = null,
    onOpen: (Ref) -> Unit = {},
) {
    var chosen by rememberSaveable { mutableIntStateOf(node ?: -1) }
    var query by rememberSaveable { mutableStateOf("") }
    // A bit for each era that is unfolded
    var open by rememberSaveable { mutableIntStateOf(0) }
    val sender = remember(session) { CommandSender(session) }
    Surface(modifier.fillMaxSize()) {
        Column {
            val back = { if (chosen >= 0) chosen = -1 else onBack() }
            BackHandler(enabled = chosen >= 0) { chosen = -1 }
            ScreenTitle(stringResource(R.string.tree_title), back)
            MessageBar(sender)
            if (chosen < 0) {
                NodeList(session, sender.changes, query, { query = it }, open, { open = open xor (1 shl it) }, { chosen = it })
            } else {
                key(chosen) {
                    val read = readWorld(session, sender.changes) { s, ctx -> readNode(s, ctx, chosen, person) }
                    if (read.failed) Text(stringResource(R.string.laws_unreadable), Modifier.padding(16.dp))
                    read.value?.let { Page(it, sender, { i -> chosen = i }, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun NodeList(
    session: SimSession,
    changes: Int,
    query: String,
    onQuery: (String) -> Unit,
    open: Int,
    onEra: (Int) -> Unit,
    onNode: (Int) -> Unit,
) {
    val read = readWorld(session, changes) { s, _ -> readTree(s) }
    val lines = read.value.orEmpty()
    val res = LocalResources.current
    val found = remember(lines, query, res) {
        val q = query.trim()
        if (q.isEmpty()) emptyList() else lines.filter { nodeName(res, it.id, it.name).contains(q, ignoreCase = true) }
    }
    val eras = remember(lines) { lines.groupBy { it.era }.toSortedMap() }
    LazyColumn(Modifier.fillMaxWidth().testTag(TREE_LIST)) {
        item {
            OutlinedTextField(
                query,
                onQuery,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.tree_search)) },
                singleLine = true,
            )
        }
        if (read.failed) item { Text(stringResource(R.string.laws_unreadable), Modifier.padding(16.dp)) }
        if (query.isNotBlank()) {
            if (read.value != null && found.isEmpty()) item { Text(stringResource(R.string.tree_none_found), Modifier.padding(16.dp)) }
            items(found, key = { it.index }) { NodeRow(res, it, onNode) }
        } else {
            for ((era, nodes) in eras) {
                val unfolded = open and (1 shl era) != 0
                item(key = "era $era") { EraRow(era, nodes, unfolded) { onEra(era) } }
                if (unfolded) items(nodes, key = { it.index }) { NodeRow(res, it, onNode) }
            }
        }
    }
}

@Composable
private fun EraRow(era: Int, nodes: List<NodeLine>, unfolded: Boolean, onClick: () -> Unit) {
    val held = nodes.count { it.held != Held.NOBODY }
    val text = stringResource(R.string.tree_era_line, stringResource(eraName(era)), held, nodes.size)
    val state = stringResource(if (unfolded) R.string.tree_open else R.string.tree_closed)
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = TouchSize)
            .semantics {
                stateDescription = state
                heading()
            }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            stringResource(if (unfolded) R.string.tree_era_open else R.string.tree_era_closed, text),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** A mark and words, so that nothing is told by the mark alone. */
@Composable
private fun NodeRow(res: Resources, line: NodeLine, onNode: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { onNode(line.index) }.heightIn(min = TouchSize)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        val mark = when (line.held) {
            Held.LIVING -> R.string.tree_mark_living
            Held.REMEMBERED -> R.string.tree_mark_remembered
            Held.NOBODY -> R.string.tree_mark_nobody
        }
        Text(stringResource(mark, nodeName(res, line.id, line.name)))
        Text(holdersText(line), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun holdersText(line: NodeLine): String = when (line.held) {
    Held.LIVING -> pluralStringResource(R.plurals.tree_holders, line.holders, line.holders)
    Held.REMEMBERED -> stringResource(R.string.tree_remembered)
    Held.NOBODY -> stringResource(R.string.tree_nobody)
}

@Composable
private fun Page(page: NodePage, sender: CommandSender, onNode: (Int) -> Unit, onOpen: (Ref) -> Unit) {
    val res = LocalResources.current
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag(NODE_PAGE).padding(bottom = 16.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                nodeName(res, page.line.id, page.line.name),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(stringResource(eraName(page.line.era)))
            Text(holdersText(page.line))
            page.first?.let {
                Text(
                    if (it.name == null) {
                        stringResource(R.string.tree_first_year, it.year)
                    } else {
                        stringResource(R.string.tree_first_by, it.name, it.year)
                    },
                )
            }
        }
        page.person?.let { GiveButtons(page, it, sender) }

        if (page.earlier.isNotEmpty() || page.anyOf.isNotEmpty()) {
            Heading(R.string.tree_earlier)
            for (e in page.earlier) EarlierRow(res, e, onNode)
            for (group in page.anyOf) {
                Text(stringResource(R.string.tree_one_of), Modifier.padding(horizontal = 16.dp))
                for (e in group) EarlierRow(res, e, onNode)
            }
        }
        Heading(R.string.tree_experience)
        for (x in page.experiences) Marked(x.met, exposureText(res, x.exposure, page.actions))
        Marked(page.person?.oldEnough, pluralStringResource(R.plurals.tree_age, page.minAge, page.minAge))

        if (page.needs.isNotEmpty()) {
            Heading(R.string.tree_needs)
            for (need in page.needs) {
                val tags = need.tags.joinToString(stringResource(R.string.tree_or)) { res.getString(tagName(it)) }
                Marked(need.met, tags)
                val near = when (need.near) {
                    null -> stringResource(R.string.tree_no_settlement)
                    true -> stringResource(R.string.tree_near, page.settlement.orEmpty())
                    false -> stringResource(R.string.tree_not_near, page.settlement.orEmpty())
                }
                Text(near, Modifier.padding(start = 32.dp, end = 16.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (page.gives.isNotEmpty()) {
            Heading(R.string.tree_gives)
            for (id in page.gives) Text(actionName(res, id), Modifier.padding(horizontal = 16.dp))
        }
        if (page.improves.isNotEmpty()) {
            Heading(R.string.tree_improves)
            for (id in page.improves) Text(actionName(res, id), Modifier.padding(horizontal = 16.dp))
        }
        Heading(R.string.tree_known_by)
        if (page.holders.isEmpty()) Text(stringResource(R.string.tree_nobody), Modifier.padding(horizontal = 16.dp))
        for (holder in page.holders) {
            Link(holder.name) { onOpen(Ref.Human(holder.id)) }
        }
        val more = page.line.holders - page.holders.size
        if (more > 0) Text(pluralStringResource(R.plurals.tree_more, more, more), Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun GiveButtons(page: NodePage, person: Person, sender: CommandSender) {
    val modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = TouchSize)
    if (person.knows) {
        OutlinedButton({ sender.send(Command.ForgetNode(person.id, page.line.index)) }, modifier) {
            Text(stringResource(R.string.tree_forget, person.name))
        }
    } else {
        Button({ sender.send(Command.GrantNode(person.id, page.line.index)) }, modifier) {
            Text(stringResource(R.string.tree_give, person.name))
        }
    }
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

/** A requirement, with ✓ or ✗ when there is a person. */
@Composable
private fun Marked(met: Boolean?, text: String) {
    val line = when (met) {
        null -> text
        true -> stringResource(R.string.tree_met, text)
        false -> stringResource(R.string.tree_unmet, text)
    }
    val state = met?.let { stringResource(if (it) R.string.tree_met_label else R.string.tree_unmet_label) }
    Text(
        line,
        Modifier.padding(horizontal = 16.dp, vertical = 2.dp).semantics { if (state != null) stateDescription = state },
    )
}

@Composable
private fun EarlierRow(res: Resources, e: Earlier, onNode: (Int) -> Unit) {
    val name = nodeName(res, e.id, e.name)
    val text = when (e.met) {
        null -> name
        true -> stringResource(R.string.tree_met, name)
        false -> stringResource(R.string.tree_unmet, name)
    }
    Link(text) { onNode(e.index) }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = TouchSize)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.primary)
    }
}

/** What an exposure of spec 5.2 asks for, in words. */
fun exposureText(res: Resources, exposure: Exposure, actions: List<String>): String = when (exposure) {
    is Exposure.PhenomenonSeen -> {
        val phenomenon = Phenomenon.entries[exposure.index]
        val id = phenomenon.name.lowercase().split('_').reduce { a, b -> a + b.replaceFirstChar(Char::uppercaseChar) }
        res.getString(R.string.tree_seen, phenomenonName(res, id))
    }

    is Exposure.Experience -> res.getString(counterText(Counter.entries[exposure.index]), exposure.atLeast)

    is Exposure.Did -> {
        val done = if (exposure.index < Instinct.entries.size) {
            res.getString(instinctName(Instinct.entries[exposure.index]))
        } else {
            actions.getOrNull(exposure.index - Instinct.entries.size)?.let { actionName(res, it) }.orEmpty()
        }
        res.getString(R.string.tree_did, done, exposure.atLeast)
    }

    is Exposure.MaterialSeen -> res.getString(
        if (exposure.handled) R.string.tree_handled_material else R.string.tree_seen_material,
        exposure.min.entries.joinToString(res.getString(R.string.tree_and)) { (property, least) ->
            res.getString(R.string.tree_at_least, res.getString(propertyName(property)), least.toInt())
        },
    )

    is Exposure.DepositSeen -> res.getString(
        if (exposure.handled) R.string.tree_handled_deposit else R.string.tree_seen_deposit,
        exposure.anyOf.joinToString(res.getString(R.string.tree_or)) { res.getString(depositName(it)) },
        exposure.min.toInt(),
    )
}

private fun propertyName(property: String): Int = when (property) {
    "hardness" -> R.string.inspector_label_hardness
    "edge" -> R.string.inspector_label_edge
    "fertility" -> R.string.inspector_label_fertility
    "poison" -> R.string.inspector_label_poison
    else -> R.string.inspector_label_fuel
}

private fun counterText(counter: Counter): Int = when (counter) {
    Counter.GROUP_YEARS -> R.string.tree_counter_group_years
    Counter.BIRTHS_ATTENDED -> R.string.tree_counter_births
    Counter.STORES_KEPT -> R.string.tree_counter_stores
    Counter.DEATHS_SEEN -> R.string.tree_counter_deaths
    Counter.STRANGERS_MET -> R.string.tree_counter_strangers
    Counter.DEBTS_HELD -> R.string.tree_counter_debts
    Counter.LAND_DISPUTES -> R.string.tree_counter_land_disputes
    Counter.DISPUTES_SEEN -> R.string.tree_counter_disputes
    Counter.PUPILS_TAUGHT -> R.string.tree_counter_pupils
    Counter.CROWDED_LIVING -> R.string.tree_counter_crowded
}

private fun instinctName(instinct: Instinct): Int = when (instinct) {
    Instinct.EAT -> R.string.tree_instinct_eat
    Instinct.DRINK -> R.string.tree_instinct_drink
    Instinct.SLEEP -> R.string.tree_instinct_sleep
    Instinct.MOVE -> R.string.tree_instinct_move
    Instinct.SHELTER_NATURAL -> R.string.tree_instinct_shelter
    Instinct.FLEE -> R.string.tree_instinct_flee
    Instinct.FIGHT_BODY -> R.string.tree_instinct_fight
    Instinct.MATE -> R.string.tree_instinct_mate
    Instinct.CARE_FOR_YOUNG -> R.string.tree_instinct_care
    Instinct.CALL_OUT -> R.string.tree_instinct_call
    Instinct.IMITATE -> R.string.tree_instinct_imitate
}

private fun eraName(era: Int): Int = when (era) {
    0 -> R.string.tree_era_stone
    1 -> R.string.tree_era_farming
    2 -> R.string.tree_era_early_metal
    3 -> R.string.tree_era_iron
    4 -> R.string.tree_era_medieval
    5 -> R.string.tree_era_early_modern
    6 -> R.string.tree_era_industrial
    7 -> R.string.tree_era_electric
    8 -> R.string.tree_era_modern
    else -> R.string.tree_era_frontier
}

private fun tagName(tag: ResourceTag): Int = when (tag) {
    ResourceTag.FIRE -> R.string.tree_tag_fire
    ResourceTag.HOT_FIRE -> R.string.tree_tag_hot_fire
    ResourceTag.COAL -> R.string.tree_tag_coal
    ResourceTag.OIL -> R.string.tree_tag_oil
    ResourceTag.STONE -> R.string.tree_tag_stone
    ResourceTag.SHARP_STONE -> R.string.tree_tag_sharp_stone
    ResourceTag.CLAY -> R.string.tree_tag_clay
    ResourceTag.SAND -> R.string.tree_tag_sand
    ResourceTag.SOIL -> R.string.tree_tag_soil
    ResourceTag.COPPER -> R.string.tree_tag_copper
    ResourceTag.TIN -> R.string.tree_tag_tin
    ResourceTag.LEAD -> R.string.tree_tag_lead
    ResourceTag.PRECIOUS_METAL -> R.string.tree_tag_precious_metal
    ResourceTag.IRON -> R.string.tree_tag_iron
    ResourceTag.LODESTONE -> R.string.tree_tag_lodestone
    ResourceTag.SULFUR -> R.string.tree_tag_sulfur
    ResourceTag.SALTPETRE -> R.string.tree_tag_saltpetre
    ResourceTag.BAUXITE -> R.string.tree_tag_bauxite
    ResourceTag.URANIUM -> R.string.tree_tag_uranium
    ResourceTag.WATER -> R.string.tree_tag_water
    ResourceTag.FRESH_WATER -> R.string.tree_tag_fresh_water
    ResourceTag.SALT_WATER -> R.string.tree_tag_salt_water
    ResourceTag.FISH_WATER -> R.string.tree_tag_fish_water
    ResourceTag.RIVER -> R.string.tree_tag_river
    ResourceTag.WOOD -> R.string.tree_tag_wood
    ResourceTag.FIBRE -> R.string.tree_tag_fibre
    ResourceTag.EDIBLE -> R.string.tree_tag_edible
    ResourceTag.SAP -> R.string.tree_tag_sap
    ResourceTag.ANIMAL -> R.string.tree_tag_animal
    ResourceTag.BIG_ANIMAL -> R.string.tree_tag_big_animal
    ResourceTag.TAME_ANIMAL -> R.string.tree_tag_tame_animal
    ResourceTag.POWER -> R.string.tree_tag_power
}
