package game.perpetual.app.screens.help

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import game.perpetual.app.R
import game.perpetual.app.ui.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Writes the error report of spec 11.4 into a file that the player picked. */
typealias ErrorReportWriter = suspend (OutputStream) -> Unit

/**
 * What "Export error report" does: asks where to with the system picker, writes, and says how it went. Returns the action. Nothing
 * is ever sent.
 */
@Composable
fun rememberErrorExport(write: ErrorReportWriter): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var written by remember { mutableStateOf<Boolean?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            written = try {
                val out = withContext(Dispatchers.IO) { resolver.openOutputStream(uri) }
                out?.use { write(it) } != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The provider that the player picked can throw anything
                false
            }
        }
    }
    written?.let { done ->
        val text = if (done) R.string.help_report_saved else R.string.help_report_failed
        Notice(stringResource(text), stringResource(R.string.home_ok), { written = null })
    }
    return { picker.launch("perpetual-error-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.txt") }
}
