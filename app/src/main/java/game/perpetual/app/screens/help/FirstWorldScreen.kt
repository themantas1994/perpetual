package game.perpetual.app.screens.help

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import game.perpetual.app.R
import game.perpetual.app.screens.newworld.NewWorldState
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.session.SimSession
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.saveFailureText

private class FirstWorldModel(session: SimSession, maker: WorldMaker, name: String) : ViewModel() {
    val state = NewWorldState(session, maker, viewModelScope, firstWorldForm(name))
}

/** Makes the world of spec 10.12 and opens it. [onCreated] gets its slot. */
@Composable
fun FirstWorldScreen(
    session: SimSession,
    maker: WorldMaker,
    onCreated: (slot: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(R.string.tour_world_name)
    val model = viewModel<FirstWorldModel>(
        factory = viewModelFactory { initializer { FirstWorldModel(session, maker, name) } },
    )
    val state = model.state
    LaunchedEffect(state) { state.create() }
    LaunchedEffect(state.createdSlot) {
        state.createdSlot?.let {
            state.consumeCreated()
            onCreated(it)
        }
    }

    fun leave() {
        // Too late to give up: the new world is taking the place of the open one, and this screen goes on to it
        if (state.creating && !state.canCancel) return
        state.cancel()
        onBack()
    }
    BackHandler(onBack = ::leave)
    val view = LocalView.current
    DisposableEffect(state.creating) {
        view.keepScreenOn = state.creating
        onDispose { view.keepScreenOn = false }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.tour_title), ::leave)
        val refused = state.refused
        when {
            state.failed -> Text(stringResource(R.string.newworld_failed), color = MaterialTheme.colorScheme.error)

            refused != null -> Text(
                stringResource(R.string.newworld_refused, saveFailureText(refused)),
                color = MaterialTheme.colorScheme.error,
            )

            else -> {
                Text(
                    stringResource(R.string.newworld_creating),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.newworld_growing))
                val progress = state.progress
                if (progress == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                    Text(stringResource(R.string.newworld_percent, (progress * 100).toInt()))
                }
                OutlinedButton(::leave, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.home_cancel)) }
            }
        }
    }
}
