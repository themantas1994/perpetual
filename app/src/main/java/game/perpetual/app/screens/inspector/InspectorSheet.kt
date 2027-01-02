package game.perpetual.app.screens.inspector

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import game.perpetual.app.R
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.Settings
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.LocalPerpetuals
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.Notice
import game.perpetual.app.ui.TouchSize
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.InspectView
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Row
import game.perpetual.core.contracts.SimState
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.Row as Line

/** The tag of the list of rows, for tests. */
internal const val INSPECTOR_LIST = "inspectorList"

/**
 * What [SimSession.inspect] shows, or nothing if nothing is selected, with everything that can be done to it (spec 10.6). The
 * host places it, as a bottom sheet or a side panel (spec 10.10), and gives it a bounded height; the rows scroll. Closing also
 * takes the selection away. [LocalInspectorHooks] connects it to the rest of the screen.
 */
@Composable
fun InspectorSheet(session: SimSession, onClose: () -> Unit) {
    val inspect by session.inspect.collectAsStateWithLifecycle()
    val view = inspect ?: return
    // Another thing starts with no form, tab or question left over from the last one
    key(view.ref) { Inspector(session, view, onClose) }
}

/** The forms there are. Which one is open is kept through a rotation, and the form itself is made anew from the world. */
private enum class FormKind { THING, SITE, WATER, GROUND }

private fun formOf(kind: FormKind, ref: Ref, s: SimState): Form? = when (ref) {
    is Ref.Human -> humanForm(s, ref.id)

    is Ref.Animal -> animalForm(s, ref.id)

    is Ref.Settlement -> settlementForm(s, ref.id)

    is Ref.Tile -> when (kind) {
        FormKind.THING -> null
        FormKind.SITE -> siteForm(s, ref.index)
        FormKind.WATER -> waterForm(s, ref.index)
        FormKind.GROUND -> groundForm(s, ref.index)
    }

    is Ref.Record, is Ref.Soul -> null
}

/** A question that is asked before [action] runs. */
private class Question(val text: String, val action: () -> Unit)

@Composable
private fun Inspector(session: SimSession, view: InspectView, onClose: () -> Unit) {
    val hooks = LocalInspectorHooks.current
    val options by remember(hooks) { hooks.settings?.current ?: MutableStateFlow(Settings()) }.collectAsStateWithLifecycle()
    val sender = remember(session) { CommandSender(session) }
    val context = LocalContext.current
    var facts by remember { mutableStateOf<Facts?>(null) }
    var pins by remember { mutableIntStateOf(0) }
    var opened by rememberSaveable { mutableStateOf<FormKind?>(null) }
    var form by remember { mutableStateOf<Form?>(null) }
    var question by remember { mutableStateOf<Question?>(null) }

    LaunchedEffect(view, sender.changes, pins) { facts = session.query { s, _ -> factsOf(s, view.ref) } }

    val known = facts?.takeIf { it.ref == view.ref }
    val names = remember(context, known?.nodes?.ids) { TreeNames(context, known?.nodes ?: Nodes.NONE) }
    val title = title(view, names)

    LaunchedEffect(opened) {
        form = opened?.let { kind -> session.query { s, _ -> formOf(kind, view.ref, s) } }
        // What went away meanwhile has no form
        if (form == null) opened = null
    }

    fun close() {
        opened = null
        form = null
    }

    BackHandler(form != null, ::close)

    Surface(Modifier.fillMaxWidth()) {
        Column {
            Header(
                view = view,
                title = title,
                facts = known,
                onStar = { human, on ->
                    session.pin(human, on) { ok ->
                        if (!ok) {
                            sender.say(R.string.inspector_pins_full)
                        } else {
                            if (on) {
                                hooks.follower?.follow(human)
                            } else if (hooks.follower?.followed == human) {
                                hooks.follower.stop()
                            }
                            pins++
                        }
                    }
                },
                onEdit = when (view.ref) {
                    is Ref.Human, is Ref.Animal, is Ref.Settlement -> ({ opened = FormKind.THING })
                    is Ref.Tile, is Ref.Record, is Ref.Soul -> null
                },
                onClose = {
                    session.select(null)
                    onClose()
                },
            )
            MessageBar(sender)
            val human = (view.ref as? Ref.Human)?.id
            val open = form
            when {
                open != null -> FormView(open, sender, Modifier.weight(1f, fill = false), ::close)

                else -> Body(
                    view = view,
                    names = names,
                    facts = known,
                    select = session::select,
                    onForget = { node -> human?.let { sender.send(Command.ForgetNode(it, node)) } },
                    onDeleteMemory = { index -> human?.let { sender.send(Command.EditMemory(it, index)) } },
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    val current = known ?: return@Body
                    Actions(
                        view = view,
                        facts = current,
                        title = title,
                        settings = options,
                        sender = sender,
                        ask = { question = it },
                        onGive = hooks.onGive,
                        open = { opened = it },
                    )
                }
            }
        }
    }

    question?.let { asked ->
        Notice(
            text = asked.text,
            confirm = stringResource(R.string.inspector_yes),
            onConfirm = {
                question = null
                asked.action()
            },
            dismiss = stringResource(R.string.inspector_cancel),
            onDismiss = { question = null },
        )
    }
}

/** "Gone" for what is no longer there. A record is named by its node. */
@Composable
private fun title(view: InspectView, names: Names): String {
    if (view.gone) return stringResource(R.string.inspector_gone)
    if (view.ref !is Ref.Record) return view.title
    val node = view.sections.flatMap { it.second }.filterIsInstance<Row.Value>().firstOrNull { it.label == "record" }?.value
    return node?.substringAfter(':')?.let(names::node) ?: view.title
}

@Composable
private fun Header(
    view: InspectView,
    title: String,
    facts: Facts?,
    onStar: (human: Int, on: Boolean) -> Unit,
    onEdit: (() -> Unit)?,
    onClose: () -> Unit,
) {
    // At large text the buttons go on a line of their own rather than squeeze the name
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.End,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Line(Modifier.weight(1f).widthIn(min = 160.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            if (facts?.perpetual == true) {
                val label = stringResource(R.string.inspector_perpetual)
                Text(
                    stringResource(R.string.inspector_perpetual_mark),
                    Modifier.padding(start = 8.dp).semantics { contentDescription = label },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        val human = (view.ref as? Ref.Human)?.id
        // A dead person stays pinned, so the pin of someone gone can still be taken away
        if (human != null && facts != null && (!view.gone || facts.pinned)) {
            val label = stringResource(if (facts.pinned) R.string.inspector_star_off else R.string.inspector_star_on)
            val sign = if (facts.pinned) R.string.inspector_star_sign_on else R.string.inspector_star_sign_off
            SignButton(stringResource(sign), label) { onStar(human, !facts.pinned) }
        }
        if (onEdit != null && !view.gone) {
            SignButton(stringResource(R.string.inspector_edit_sign), stringResource(R.string.inspector_edit), onEdit)
        }
        TextButton(onClose, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.inspector_close)) }
    }
}

@Composable
private fun SignButton(sign: String, label: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.heightIn(min = TouchSize).widthIn(min = TouchSize).semantics { contentDescription = label }) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Actions(
    view: InspectView,
    facts: Facts,
    title: String,
    settings: Settings,
    sender: CommandSender,
    ask: (Question) -> Unit,
    onGive: ((Int) -> Unit)?,
    open: (FormKind) -> Unit,
) {
    val askEndLife = stringResource(R.string.inspector_ask_end_life, title)
    val askRemoveSoul = stringResource(R.string.inspector_ask_remove_soul, title)
    val askRemovePerpetual = stringResource(R.string.inspector_ask_remove_perpetual, title)
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        when (val ref = view.ref) {
            is Ref.Human -> {
                if (onGive != null) Action(R.string.inspector_give) { onGive(ref.id) }
                Action(R.string.inspector_heal) { sender.send(Command.Heal(ref.id)) }
                if (LocalPerpetuals.current) {
                    if (facts.perpetual) {
                        Action(R.string.inspector_remove_perpetual) {
                            ask(Question(askRemovePerpetual) { sender.send(Command.SetPerpetual(ref.id, false)) })
                        }
                    } else {
                        Action(R.string.inspector_make_perpetual) { sender.send(Command.SetPerpetual(ref.id, true)) }
                    }
                }
                Action(R.string.inspector_end_life) {
                    val kill = { sender.send(Command.Kill(ref.id)) }
                    if (settings.confirmEndLife) ask(Question(askEndLife, kill)) else kill()
                }
            }

            is Ref.Animal -> Action(R.string.inspector_remove_animal) { sender.send(Command.RemoveAnimal(ref.id)) }

            is Ref.Record -> Action(R.string.inspector_remove_record) { sender.send(Command.RemoveRecord(ref.id)) }

            is Ref.Soul -> if (facts.waiting) {
                Action(R.string.inspector_remove_soul) {
                    ask(Question(askRemoveSoul) { sender.send(Command.RemoveSoul(ref.id)) })
                }
            }

            is Ref.Tile -> {
                Action(R.string.inspector_edit_site) { open(FormKind.SITE) }
                if (facts.water) Action(R.string.inspector_edit_water) { open(FormKind.WATER) }
                if (settings.tileEditing && !facts.water) Action(R.string.inspector_edit_ground) { open(FormKind.GROUND) }
            }

            is Ref.Settlement -> Unit
        }
    }
}

@Composable
private fun Action(text: Int, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(onClick, Modifier.heightIn(min = TouchSize)) { Text(stringResource(text)) }
}

/** The tabs of a person and the sections each holds (spec 10.6). */
private enum class PersonTab(val title: Int, val sections: Set<String>) {
    ABOUT(R.string.inspector_tab_about, setOf("about", "needs", "work", "traits", "appearance", "limits", "inspect_error")),
    MIND(R.string.inspector_tab_mind, setOf("memories", "experience", "seen")),
    SKILLS(R.string.inspector_tab_skills, setOf("skills")),
    FAMILY(R.string.inspector_tab_family, setOf("family", "bonds")),
    LIVES(R.string.inspector_tab_lives, setOf("lives")),
}

/** The rows, with the tabs of a person above them and [actions] and the link to the chronicle below. */
@Composable
private fun Body(
    view: InspectView,
    names: Names,
    facts: Facts?,
    select: (Ref) -> Unit,
    onForget: (Int) -> Unit,
    onDeleteMemory: (Int) -> Unit,
    modifier: Modifier,
    actions: @Composable () -> Unit,
) {
    val hooks = LocalInspectorHooks.current
    val person = view.ref is Ref.Human
    var chosen by rememberSaveable { mutableStateOf(PersonTab.ABOUT) }
    // Only a Perpetual has lives
    val tabs = PersonTab.entries.filter { tab -> tab != PersonTab.LIVES || view.sections.any { it.first == "lives" } }
    val tab = if (chosen in tabs) chosen else PersonTab.ABOUT
    val sections = if (person) view.sections.filter { it.first in tab.sections } else view.sections
    val alive = person && !view.gone

    Column(modifier) {
        if (person) {
            PrimaryScrollableTabRow(selectedTabIndex = tabs.indexOf(tab), edgePadding = 0.dp) {
                for (t in tabs) Tab(t == tab, { chosen = t }, text = { Text(stringResource(t.title)) })
            }
        }
        RowList(
            sections = sections,
            names = names,
            select = select,
            onNode = hooks.onNode?.let { open -> { id: String -> facts?.nodes?.index(id)?.takeIf { it >= 0 }?.let(open) } },
            onForget = if (alive) ({ id -> facts?.nodes?.index(id)?.takeIf { it >= 0 }?.let(onForget) }) else null,
            onDeleteMemory = onDeleteMemory.takeIf { alive },
            empty = R.string.inspector_no_skills.takeIf { person && tab == PersonTab.SKILLS },
            modifier = Modifier.weight(1f, fill = false),
        ) {
            if (!view.gone) {
                if (!person || tab == PersonTab.ABOUT) item { actions() }
            } else {
                val end = facts?.end
                val open = hooks.onChronicle
                if (end != null && open != null) {
                    item {
                        TextButton({ open(end) }, Modifier.fillMaxWidth().heightIn(min = TouchSize).padding(horizontal = 16.dp)) {
                            Text(stringResource(R.string.inspector_chronicle))
                        }
                    }
                }
            }
        }
    }
}
