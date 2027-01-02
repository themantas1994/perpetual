package game.perpetual.app.screens.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import game.perpetual.app.R
import game.perpetual.app.ui.ScreenTitle
import game.perpetual.app.ui.TouchSize

/** Each heading with what stands under it. */
private val SECTIONS = listOf(
    R.string.help_look_title to R.string.help_look,
    R.string.help_time_title to R.string.help_time,
    R.string.help_shape_title to R.string.help_shape,
    R.string.help_life_title to R.string.help_life,
    R.string.help_people_title to R.string.help_people,
    R.string.help_keys_title to R.string.help_keys,
    R.string.help_reader_title to R.string.help_reader,
)

/**
 * Help (spec 10.1). [onTour] starts the first steps again (spec 10.12); where it is null, the text says how to get to it. A null
 * [report] hides the error report (spec 11.4).
 */
@Composable
fun HelpScreen(onBack: () -> Unit, onTour: (() -> Unit)?, report: ErrorReportWriter?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.world_menu_help), onBack)
        if (onTour != null) {
            Button(onTour, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.help_tour)) }
        } else {
            Text(stringResource(R.string.help_tour_from_home))
        }
        for ((title, text) in SECTIONS) {
            Heading(title)
            Text(stringResource(text))
        }
        if (report != null) {
            val export = rememberErrorExport(report)
            Heading(R.string.help_problem_title)
            Text(stringResource(R.string.help_problem))
            OutlinedButton(export, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.help_report)) }
        }
    }
}

@Composable
private fun Heading(text: Int) {
    Text(stringResource(text), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}
