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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import game.perpetual.app.logging.DebugFileResult
import game.perpetual.app.map.MapCamera
import game.perpetual.app.screens.chronicle.ChronicleScreen
import game.perpetual.app.screens.help.ErrorReportWriter
import game.perpetual.app.screens.help.FirstRunCard
import game.perpetual.app.screens.help.FirstWorldScreen
import game.perpetual.app.screens.help.HelpScreen
import game.perpetual.app.screens.home.HomeScreen
import game.perpetual.app.screens.home.SavedWorldsScreen
import game.perpetual.app.screens.inspector.Follower
import game.perpetual.app.screens.laws.WorldLawsScreen
import game.perpetual.app.screens.newworld.NewWorldScreen
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.screens.people.PeopleScreen
import game.perpetual.app.screens.people.PerpetualsScreen
import game.perpetual.app.screens.settings.SettingItem
import game.perpetual.app.screens.settings.SettingsScreen
import game.perpetual.app.screens.speed.SpeedScreen
import game.perpetual.app.screens.tree.TreeScreen
import game.perpetual.app.screens.world.WorldMenuItem
import game.perpetual.app.screens.world.WorldScreen
import game.perpetual.app.screens.world.tools.EventState
import game.perpetual.app.screens.world.tools.LifeState
import game.perpetual.app.screens.world.tools.PlaceState
import game.perpetual.app.screens.world.tools.eventsTool
import game.perpetual.app.screens.world.tools.lifeTool
import game.perpetual.app.screens.world.tools.peopleTool
import game.perpetual.app.session.SimSession
import game.perpetual.app.settings.SettingsStore
import game.perpetual.app.ui.Notice
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val HOME = "home"
private const val SAVED = "saved"
private const val NEW = "new"
private const val SETTINGS = "settings"
private const val SPEED = "speed"
private const val HELP = "help?tour={tour}"
private const val FIRST = "first"
private const val WORLD = "world/{slot}"
private const val LAWS = "laws"
private const val CHRONICLE = "chronicle?about={about}"
private const val PEOPLE = "people"
private const val PERPETUALS = "perpetuals"
private const val TREE = "tree?person={person}&node={node}"

// What there is something behind (spec 15.3)

private val stageMenu = setOf(
    WorldMenuItem.CHRONICLE,
    WorldMenuItem.PEOPLE,
    WorldMenuItem.PERPETUALS,
    WorldMenuItem.TECH_TREE,
    WorldMenuItem.WORLD_LAWS,
    WorldMenuItem.MAP_MODES,
    WorldMenuItem.SAVE,
    WorldMenuItem.EXPORT,
    WorldMenuItem.SETTINGS,
    WorldMenuItem.HELP,
    WorldMenuItem.HOME,
)
private val stageSettings = setOf(
    SettingItem.AUTOSAVE,
    SettingItem.HEAT_LIMITS,
    SettingItem.FRAME_CAP,
    SettingItem.KEEP_SCREEN_ON,
    SettingItem.PALETTE,
    SettingItem.THEME,
    SettingItem.REDUCE_MOTION,
    SettingItem.NEWS_LINE,
    SettingItem.PAUSE_ON_EVENT,
    SettingItem.CONFIRM_END_LIFE,
    SettingItem.TUTORIAL,
    SettingItem.TILE_EDITING,
)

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
            errorReport = { out -> game.container.writeErrorReport(out, session) },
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

/** What belongs to one visit to a world: where the player looks, and whom the camera stays with. The map starts in its usual colours. */
internal class VisitModel(session: SimSession) : ViewModel() {
    val camera = MapCamera()
    val follower = Follower()

    /** What the star of a list does to the camera (spec 10.6, 10.8). */
    fun follow(human: Int, on: Boolean) {
        if (on) {
            follower.follow(human)
        } else if (follower.followed == human) {
            follower.stop()
        }
    }

    fun lookAt(tile: TileIndex) {
        follower.stop()
        camera.goTo(tile)
    }

    /** Opens [ref] in the inspector, with the map at where it is. */
    fun open(session: SimSession, ref: Ref) {
        session.select(ref)
        // Whoever is followed has the camera already
        if (ref is Ref.Human && ref.id == follower.followed) return
        viewModelScope.launch {
            val tile = try {
                session.query { s, _ -> placeOf(s, ref) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                -1
            }
            if (tile >= 0) lookAt(tile)
        }
    }

    private fun placeOf(s: SimState, ref: Ref): TileIndex = when (ref) {
        is Ref.Human -> s.humans.slotOf(ref.id).let { if (it < 0) -1 else s.humans.tile[it] }
        is Ref.Settlement -> s.settlement(ref.id)?.home ?: -1
        else -> -1
    }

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
    errorReport: ErrorReportWriter? = null,
) {
    val options by settings.current.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    fun setTutorialDone(done: Boolean) {
        scope.launch { settings.update { it.copy(tutorialDone = done) } }
    }

    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }

    // A second tap on Back must not take Home away as well
    fun back() {
        if (nav.previousBackStackEntry != null) nav.popBackStack()
    }

    fun startTour() {
        setTutorialDone(false)
        go(FIRST)
    }

    fun openWorld(slot: String) = nav.navigate("world/$slot") {
        popUpTo(HOME)
        launchSingleTop = true
    }

    fun backToMap() = nav.popBackStack(WORLD, inclusive = false)

    fun open(visit: VisitModel, ref: Ref) {
        visit.open(session, ref)
        backToMap()
    }

    fun openTree(person: Int?, node: Int?) = go("tree?person=${person ?: NOBODY}&node=${node ?: NOBODY}")

    // Without transitions, because the map has a surface of its own that does not fade with the screen
    NavHost(nav, HOME, modifier, enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) {
        composable(HOME) {
            HomeScreen(
                session,
                onNewWorld = { go(NEW) },
                onOpenWorld = ::openWorld,
                onSavedWorlds = { go(SAVED) },
                onSettings = { go(SETTINGS) },
                onHelp = { go("help?tour=true") },
                onSpeedTest = onSpeedResult?.let { { go(SPEED) } },
                onDebugFile = onDebugFile,
                extra = { if (!options.tutorialDone) FirstRunCard(::startTour, { setTutorialDone(true) }) },
            )
        }
        composable(HELP, listOf(navArgument("tour") { type = NavType.BoolType })) { entry ->
            // Only from Home: over an open world, the first world would take its place without a save under its name
            val fromHome = entry.arguments?.getBoolean("tour") == true
            HelpScreen(::back, if (fromHome) ::startTour else null, errorReport)
        }
        composable(FIRST) { FirstWorldScreen(session, maker, ::openWorld, ::back) }
        composable(SAVED) { SavedWorldsScreen(session, ::openWorld, ::back) }
        composable(NEW) { NewWorldScreen(session, maker, ::openWorld, ::back, palette = options.palette) }
        composable(SETTINGS) { SettingsScreen(settings, ::back, available = stageSettings) }
        composable(LAWS) { WorldLawsScreen(session, ::back) }
        composable(CHRONICLE, listOf(navArgument("about") { nullable = true })) { entry ->
            val visit = nav.visit(entry, session)
            ChronicleScreen(
                session,
                onGoTo = { tile ->
                    visit.lookAt(tile)
                    backToMap()
                },
                onBack = ::back,
                about = refOf(entry.arguments?.getString("about")),
            )
        }
        composable(PEOPLE) { entry ->
            val visit = nav.visit(entry, session)
            PeopleScreen(session, { open(visit, it) }, ::back, onFollow = visit::follow)
        }
        composable(PERPETUALS) { entry ->
            val visit = nav.visit(entry, session)
            PerpetualsScreen(session, { open(visit, it) }, ::back, onFollow = visit::follow)
        }
        composable(TREE, listOf("person", "node").map { navArgument(it) { type = NavType.IntType } }) { entry ->
            val visit = nav.visit(entry, session)
            fun given(name: String) = entry.arguments?.getInt(name)?.takeIf { it != NOBODY }
            TreeScreen(session, ::back, person = given("person"), node = given("node"), onOpen = { open(visit, it) })
        }
        // Gone from the release, code and all; the other builds reach it only with `onSpeedResult`
        if (BuildConfig.DEV_TOOLS) composable(SPEED) { SpeedScreen(onResult = { onSpeedResult?.invoke(it) }, onBack = ::back) }
        composable(WORLD) { entry ->
            val visit = viewModel { VisitModel(session) }
            val life = rememberSaveable(saver = LifeState.Saver) { LifeState() }
            val people = rememberSaveable(saver = PlaceState.Saver) { PlaceState() }
            val events = rememberSaveable(saver = EventState.Saver) { EventState() }
            WorldScreen(
                session,
                settings,
                slot = entry.arguments?.getString("slot").orEmpty(),
                onHome = { nav.popBackStack(HOME, inclusive = false) },
                onMenu = { item ->
                    when (item) {
                        WorldMenuItem.CHRONICLE -> go("chronicle")
                        WorldMenuItem.PEOPLE -> go(PEOPLE)
                        WorldMenuItem.PERPETUALS -> go(PERPETUALS)
                        WorldMenuItem.TECH_TREE -> openTree(null, null)
                        WorldMenuItem.WORLD_LAWS -> go(LAWS)
                        WorldMenuItem.SETTINGS -> go(SETTINGS)
                        WorldMenuItem.HELP -> go("help?tour=false")
                        WorldMenuItem.DEBUG_FILE -> onDebugFile?.invoke()
                        else -> Unit
                    }
                },
                menu = if (onDebugFile == null) stageMenu else stageMenu + WorldMenuItem.DEBUG_FILE,
                extraTools = remember(life, people, events) { listOf(lifeTool(life), peopleTool(people), eventsTool(events)) },
                camera = visit.camera,
                follower = visit.follower,
                onTree = ::openTree,
                onChronicle = { about -> go("chronicle?about=${about.key()}") },
                errorReport = errorReport,
            )
        }
    }
    LaunchedEffect(Unit) { if (newProcess()) nav.popBackStack(HOME, inclusive = false) }
}

/** In a route, for a person or a node that is not given. */
private const val NOBODY = -1

/** The visit to the world that the screen of [entry] was opened from. */
@Composable
private fun NavHostController.visit(entry: NavBackStackEntry, session: SimSession): VisitModel {
    val world = remember(entry) { getBackStackEntry(WORLD) }
    return viewModel(world) { VisitModel(session) }
}

/** A thing in the world as a part of a route, and back. */
private fun Ref.key(): String = when (this) {
    is Ref.Tile -> "tile-$index"
    is Ref.Animal -> "animal-$id"
    is Ref.Human -> "human-$id"
    is Ref.Settlement -> "settlement-$id"
    is Ref.Record -> "record-$id"
    is Ref.Soul -> "soul-$id"
}

private fun refOf(key: String?): Ref? {
    val id = key?.substringAfter('-')?.toIntOrNull() ?: return null
    return when (key.substringBefore('-')) {
        "tile" -> Ref.Tile(id)
        "animal" -> Ref.Animal(id)
        "human" -> Ref.Human(id)
        "settlement" -> Ref.Settlement(id)
        "record" -> Ref.Record(id)
        "soul" -> Ref.Soul(id)
        else -> null
    }
}
