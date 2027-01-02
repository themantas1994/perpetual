package game.perpetual.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import game.perpetual.app.logging.DebugFileResult
import game.perpetual.app.map.MapCamera
import game.perpetual.app.screens.home.HomeScreen
import game.perpetual.app.screens.home.SavedWorldsScreen
import game.perpetual.app.screens.laws.WorldLawsScreen
import game.perpetual.app.screens.newworld.NewWorldScreen
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.screens.settings.SettingItem
import game.perpetual.app.screens.settings.SettingsScreen
import game.perpetual.app.screens.speed.SpeedScreen
import game.perpetual.app.screens.world.WorldMenuItem
import game.perpetual.app.screens.world.WorldScreen
import game.perpetual.app.screens.world.tools.LifeState
import game.perpetual.app.screens.world.tools.lifeTool
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.SettingsStore
import game.perpetual.app.ui.Notice
import game.perpetual.core.contracts.MapMode
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val HOME = "home"
private const val SAVED = "saved"
private const val NEW = "new"
private const val SETTINGS = "settings"
private const val SPEED = "speed"
private const val WORLD = "world/{slot}"
private const val LAWS = "laws"

// What stage 2 has something behind (spec 15.3, J1 and J2). J3 and J4 add to these

private val stageMenu = setOf(
    WorldMenuItem.WORLD_LAWS,
    WorldMenuItem.MAP_MODES,
    WorldMenuItem.SAVE,
    WorldMenuItem.EXPORT,
    WorldMenuItem.SETTINGS,
    WorldMenuItem.HOME,
)
private val stageSettings = setOf(
    SettingItem.AUTOSAVE,
    SettingItem.HEAT_LIMITS,
    SettingItem.FRAME_CAP,
    SettingItem.KEEP_SCREEN_ON,
    SettingItem.THEME,
    SettingItem.REDUCE_MOTION,
)

// Nobody has a settlement or knows anything yet: these two would paint the land in one colour
private val stageMapModes = MapMode.entries.toSet() - MapMode.SETTLEMENTS - MapMode.KNOWLEDGE

// Until B15 an event has no sentence, only the name of its kind. Then this goes, and NEWS_LINE comes into the settings
private const val STAGE_NEWS = false

/** The whole app under the theme: the screens, and the debug file, which works even when the game's data cannot be read. */
@Composable
internal fun Game(game: GameModel, modifier: Modifier = Modifier) {
    val debugFile = if (BuildConfig.DEV_TOOLS) rememberDebugFile(game) else null
    val session = game.session
    val maker = game.maker
    if (session == null || maker == null) {
        Column(modifier.fillMaxSize().padding(24.dp)) {
            Text(stringResource(R.string.debug_no_data))
            if (debugFile != null) OutlinedButton(debugFile) { Text(stringResource(R.string.debug_file)) }
        }
    } else {
        AppScreens(
            session,
            game.container.settings,
            maker,
            newProcess = { !game.shown.also { game.shown = true } },
            modifier,
            onDebugFile = debugFile,
            onSpeedResult = if (BuildConfig.DEV_TOOLS && BuildConfig.BUILD_TYPE == "speed") game.container::keepSpeedTest else null,
        )
    }
}

/** What the "Debug file" buttons do (decision 0004): ask where to, write it, and say how it went. */
@Composable
private fun rememberDebugFile(game: GameModel): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) game.writeDebugFile { resolver.openOutputStream(uri) }
    }
    game.debugFile?.let { result ->
        val holds = when (result) {
            DebugFileResult.OPEN_WORLD -> R.string.debug_file_open_world
            DebugFileResult.AUTOSAVE -> R.string.debug_file_autosave
            DebugFileResult.NO_WORLD -> R.string.debug_file_no_world
            DebugFileResult.FAILED -> null
        }
        val text = if (holds == null) {
            stringResource(R.string.debug_file_failed)
        } else {
            stringResource(R.string.debug_file_saved, stringResource(holds))
        }
        Notice(text, stringResource(R.string.home_ok), game::debugFileSeen)
    }
    return {
        game.debugFileAsked()
        picker.launch("perpetual-debug-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.txt")
    }
}

/** What belongs to one visit to a world: where the player looks. The map starts in its usual colours. */
private class VisitModel(session: SimSession) : ViewModel() {
    val camera = MapCamera()

    init {
        session.setMapMode(MapMode.NORMAL)
    }
}

/**
 * The screens and the ways between them (spec 10.1). [newProcess] is asked once for each composition: after the system ended the
 * process there is no open world, so the player begins at Home, which offers to continue (spec 9.6). A null [onDebugFile] or
 * [onSpeedResult] hides what it is for.
 */
@Composable
internal fun AppScreens(
    session: SimSession,
    settings: SettingsStore,
    maker: WorldMaker,
    newProcess: () -> Boolean,
    modifier: Modifier = Modifier,
    nav: NavHostController = rememberNavController(),
    onDebugFile: (() -> Unit)? = null,
    onSpeedResult: ((String) -> Unit)? = null,
) {
    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }

    // A second tap on Back must not take Home away as well
    fun back() {
        if (nav.previousBackStackEntry != null) nav.popBackStack()
    }

    fun openWorld(slot: String) = nav.navigate("world/$slot") {
        popUpTo(HOME)
        launchSingleTop = true
    }

    // Without transitions, because the map has a surface of its own that does not fade with the screen
    NavHost(nav, HOME, modifier, enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) {
        composable(HOME) {
            HomeScreen(
                session,
                onNewWorld = { go(NEW) },
                onOpenWorld = ::openWorld,
                onSavedWorlds = { go(SAVED) },
                onSettings = { go(SETTINGS) },
                onHelp = null,
                onSpeedTest = onSpeedResult?.let { { go(SPEED) } },
                onDebugFile = onDebugFile,
            )
        }
        composable(SAVED) { SavedWorldsScreen(session, ::openWorld, ::back) }
        composable(NEW) { NewWorldScreen(session, maker, ::openWorld, ::back, people = false) }
        composable(SETTINGS) { SettingsScreen(settings, ::back, available = stageSettings) }
        composable(LAWS) { WorldLawsScreen(session, ::back) }
        // Gone from the release, code and all; the other builds reach it only with `onSpeedResult`
        if (BuildConfig.DEV_TOOLS) composable(SPEED) { SpeedScreen(onResult = { onSpeedResult?.invoke(it) }, onBack = ::back) }
        composable(WORLD) { entry ->
            val visit = viewModel { VisitModel(session) }
            val life = rememberSaveable(saver = LifeState.Saver) { LifeState() }
            WorldScreen(
                session,
                settings,
                slot = entry.arguments?.getString("slot").orEmpty(),
                onHome = { nav.popBackStack(HOME, inclusive = false) },
                onMenu = { item ->
                    when (item) {
                        WorldMenuItem.WORLD_LAWS -> go(LAWS)
                        WorldMenuItem.SETTINGS -> go(SETTINGS)
                        WorldMenuItem.DEBUG_FILE -> onDebugFile?.invoke()
                        else -> Unit
                    }
                },
                menu = if (onDebugFile == null) stageMenu else stageMenu + WorldMenuItem.DEBUG_FILE,
                extraTools = remember(life) { listOf(lifeTool(life)) },
                camera = visit.camera,
                modes = stageMapModes,
                news = STAGE_NEWS,
            )
        }
    }
    LaunchedEffect(Unit) { if (newProcess()) nav.popBackStack(HOME, inclusive = false) }
}
