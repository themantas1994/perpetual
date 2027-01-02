package game.perpetual.app.screens.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.TouchSize

/**
 * The present step, with the ways past it. It is read out when it changes. It is given a place beside the map, not over it, as most
 * steps are done on the map. Where [modifier] caps its height, the text scrolls and the two buttons stay in view.
 */
@Composable
fun TourCard(tour: Tour, onSkip: () -> Unit, onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val step = tour.step ?: return
    val text = when (step) {
        TourStep.LOOK -> R.string.tour_look
        TourStep.TAP -> R.string.tour_tap
        TourStep.TIME -> R.string.tour_time
        TourStep.WATER -> R.string.tour_water
        TourStep.AIR -> if (tour.lowered) R.string.tour_air_back else R.string.tour_air
        TourStep.PIN -> R.string.tour_pin
    }
    Surface(
        modifier.fillMaxWidth().padding(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            val told = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).then(told)) {
                Text(stringResource(R.string.tour_count, step.ordinal + 1, TourStep.entries.size))
                Text(stringResource(text))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onSkip, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.tour_skip)) }
                TextButton(onEnd, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.tour_end)) }
            }
        }
    }
}

/** On the start screen, until the player has taken or refused the first steps (spec 10.12). */
@Composable
fun FirstRunCard(onStart: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tour_offer))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onStart, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.tour_start)) }
                TextButton(onSkip, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.tour_no)) }
            }
        }
    }
}
