package game.perpetual.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import game.perpetual.app.session.SimSession
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Refusal

/** Sends the player's commands and keeps what the message bar says: the reason of a refusal, until it is dismissed. */
@Stable
class CommandSender(val session: SimSession) {
    var message by mutableStateOf<Int?>(null)
        private set

    /** Counts the commands that were carried out, so that a screen knows when to read the world again. */
    var changes by mutableIntStateOf(0)
        private set

    fun send(command: Command, onOk: (newId: Int) -> Unit = {}) = send(command, null, onOk)

    /** As [send], but a refusal for [expected] goes unsaid. */
    fun sendExpecting(command: Command, expected: Refusal?) = send(command, expected) {}

    private fun send(command: Command, expected: Refusal?, onOk: (Int) -> Unit) {
        session.send(command) { result ->
            when (result) {
                is CommandResult.Ok -> {
                    changes++
                    onOk(result.newId)
                }

                is CommandResult.Refused -> if (result.reason != expected) message = refusalText(result.reason)
            }
        }
    }

    fun say(@StringRes text: Int) {
        message = text
    }

    fun dismiss() {
        message = null
    }
}
