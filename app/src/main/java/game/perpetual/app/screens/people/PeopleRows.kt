package game.perpetual.app.screens.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.Notice
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.Command

/**
 * What the two lists share: following with the star, and removing a waiting soul after asking. [changes] grows when the list must
 * be read again. [onFollow] is told when a pin or an unpin is taken, so that the camera follows or stops (spec 10.6); when
 * unpinning, the caller stops only if that person is the one followed.
 */
class ListActions(val sender: CommandSender, private val onFollow: (human: Int, on: Boolean) -> Unit = { _, _ -> }) {
    private var pins by mutableIntStateOf(0)
    var asked by mutableStateOf<PerpetualRow?>(null)

    val changes: Int get() = pins + sender.changes

    fun pin(human: Int, on: Boolean) {
        sender.session.pin(human, on) { done ->
            if (done) {
                onFollow(human, on)
                pins++
            } else {
                sender.say(R.string.people_pins_full)
            }
        }
    }
}

@Composable
fun rememberActions(sender: CommandSender, onFollow: (human: Int, on: Boolean) -> Unit): ListActions {
    val follow by rememberUpdatedState(onFollow)
    return remember(sender) { ListActions(sender) { human, on -> follow(human, on) } }
}

/** The question of spec 10.5 before a soul is removed. */
@Composable
fun RemoveSoulNotice(actions: ListActions) {
    val soul = actions.asked ?: return
    Notice(
        text = stringResource(R.string.people_remove_soul_ask, soul.name),
        confirm = stringResource(R.string.people_remove_soul),
        onConfirm = {
            actions.asked = null
            actions.sender.send(Command.RemoveSoul(soul.soul))
        },
        dismiss = stringResource(R.string.home_cancel),
        onDismiss = { actions.asked = null },
    )
}

/** A name with a line under it. A tap opens it; [end] stands beside it. */
@Composable
private fun NameRow(name: String, details: String, onOpen: () -> Unit, end: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).heightIn(min = TouchSize)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(details, style = MaterialTheme.typography.bodyMedium)
        }
        end()
    }
}

@Composable
private fun Star(name: String, pinned: Boolean, onChange: (Boolean) -> Unit) {
    val label = stringResource(if (pinned) R.string.people_unfollow else R.string.people_follow, name)
    TextButton(
        { onChange(!pinned) },
        Modifier.heightIn(min = TouchSize).widthIn(min = TouchSize).semantics { contentDescription = label },
    ) {
        Text(stringResource(if (pinned) R.string.people_star_on else R.string.people_star_off))
    }
}

@Composable
private fun separator() = stringResource(R.string.people_separator)

@Composable
fun PersonLine(p: PersonRow, actions: ListActions, onOpen: () -> Unit) {
    val details = listOfNotNull(
        pluralStringResource(R.plurals.people_years, p.years, p.years),
        stringResource(R.string.people_perpetual_mark).takeIf { p.perpetual },
        stringResource(R.string.people_sick_mark).takeIf { p.sick },
        pluralStringResource(R.plurals.people_nodes, p.nodes, p.nodes),
        stringResource(R.string.people_skill, p.skill),
    ).joinToString(separator())
    NameRow(p.name, details, onOpen) { Star(p.name, p.pinned) { actions.pin(p.id, it) } }
}

@Composable
fun PerpetualLine(p: PerpetualRow, actions: ListActions, onOpen: () -> Unit) {
    val state = when {
        p.living -> pluralStringResource(R.plurals.people_years, p.years, p.years)
        p.onTheWay -> stringResource(R.string.perpetuals_on_the_way)
        else -> stringResource(R.string.perpetuals_waiting, yearOf(p.waitingSince))
    }
    val former = p.formerNames.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.perpetuals_former, it.joinToString()) }
    val lives = pluralStringResource(R.plurals.perpetuals_lives, p.lives, p.lives)
    val details = listOfNotNull(state, lives, former).joinToString(separator())
    NameRow(p.name, details, onOpen) {
        if (p.living) {
            Star(p.name, p.pinned) { actions.pin(p.human, it) }
        } else if (p.removable) {
            val label = stringResource(R.string.people_remove_soul_label, p.name)
            TextButton({ actions.asked = p }, Modifier.heightIn(min = TouchSize).semantics { contentDescription = label }) {
                Text(stringResource(R.string.people_remove_soul))
            }
        }
    }
}
