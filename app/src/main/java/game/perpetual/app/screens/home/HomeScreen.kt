package game.perpetual.app.screens.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.session.SaveSlot
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.Notice
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.saveErrorText
import game.perpetual.app.ui.yearOf

/** The start screen (spec 10.2). A null action hides its button. [extra] stands under the buttons. */
@Composable
fun HomeScreen(
    session: SimSession,
    onNewWorld: () -> Unit,
    onOpenWorld: (slot: String) -> Unit,
    onSavedWorlds: (() -> Unit)?,
    onSettings: () -> Unit,
    onHelp: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onSpeedTest: (() -> Unit)? = null,
    onDebugFile: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
) {
    val saves by produceState(emptyList<SaveSlot>(), session) { value = session.slots() }
    val loader = rememberLoader(session, onOpenWorld)
    val latest = continueSlot(saves)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
        val button = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = TouchSize)
        if (latest != null) {
            val header = latest.header!!
            Button({ loader.load(latest) }, button, enabled = !loader.busy) {
                Column {
                    Text(stringResource(R.string.home_continue))
                    Text(stringResource(R.string.home_continue_world, header.name, yearOf(header.tick)))
                }
            }
        }
        if (loader.busy) CircularProgressIndicator()
        Button(onNewWorld, button, enabled = !loader.busy) { Text(stringResource(R.string.home_new_world)) }
        if (onSavedWorlds != null) OutlinedButton(onSavedWorlds, button) { Text(stringResource(R.string.home_saved_worlds)) }
        OutlinedButton(onSettings, button) { Text(stringResource(R.string.home_settings)) }
        if (onHelp != null) OutlinedButton(onHelp, button) { Text(stringResource(R.string.home_help)) }
        if (onSpeedTest != null) OutlinedButton(onSpeedTest, button) { Text(stringResource(R.string.debug_speed_test)) }
        if (onDebugFile != null) OutlinedButton(onDebugFile, button) { Text(stringResource(R.string.debug_file)) }
        extra()
    }
    LoadProblemDialog(loader)
}

/** The saved worlds, the newest first, and import from a file. */
@Composable
fun SavedWorldsScreen(session: SimSession, onOpenWorld: (slot: String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val saves by produceState<List<SaveSlot>?>(null, session) { value = session.slots() }
    val loader = rememberLoader(session, onOpenWorld)
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        // A file that is gone or may not be read counts as one that cannot be opened
        if (uri != null) loader.import { runCatching { resolver.openInputStream(uri) }.getOrNull() }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.home_saved_worlds_title), onBack)
        OutlinedButton({ picker.launch(arrayOf("*/*")) }, Modifier.heightIn(min = TouchSize), enabled = !loader.busy) {
            Text(stringResource(R.string.home_import))
        }
        if (loader.busy) CircularProgressIndicator()
        if (saves?.isEmpty() == true) Text(stringResource(R.string.home_no_saves))
        for (save in saves.orEmpty()) {
            val header = save.header
            OutlinedButton({ loader.load(save) }, Modifier.fillMaxWidth().heightIn(min = TouchSize), enabled = !loader.busy) {
                Text(
                    if (header == null) {
                        stringResource(R.string.home_unreadable_save, save.slot)
                    } else {
                        stringResource(R.string.home_save_line, header.name, yearOf(header.tick), header.people)
                    },
                )
            }
        }
    }
    LoadProblemDialog(loader)
}

@Composable
private fun rememberLoader(session: SimSession, onOpenWorld: (String) -> Unit): WorldLoader {
    val scope = rememberCoroutineScope()
    val open by rememberUpdatedState(onOpenWorld)
    return remember(session) { WorldLoader(session, scope) { open(it) } }
}

@Composable
private fun LoadProblemDialog(loader: WorldLoader) {
    when (val problem = loader.problem) {
        null -> Unit

        is LoadProblem.Dropped -> Notice(
            stringResource(R.string.home_dropped, problem.lines.joinToString("\n")),
            confirm = stringResource(R.string.home_ok),
            onConfirm = loader::accept,
        )

        is LoadProblem.Failed -> if (problem.hasBackup) {
            Notice(
                stringResource(saveErrorText(problem.reason)),
                confirm = stringResource(R.string.home_open_backup),
                onConfirm = loader::loadBackup,
                dismiss = stringResource(R.string.home_cancel),
                onDismiss = loader::dismiss,
            )
        } else {
            Notice(stringResource(saveErrorText(problem.reason)), stringResource(R.string.home_ok), loader::dismiss)
        }
    }
}
