package game.perpetual.app.screens.world

import android.provider.Settings.Global
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import game.perpetual.app.R
import game.perpetual.app.map.MapCamera
import game.perpetual.app.map.MapKey
import game.perpetual.app.map.MapTool
import game.perpetual.app.map.MapView
import game.perpetual.app.map.worldKeys
import game.perpetual.app.screens.chronicle.ChroniclePanel
import game.perpetual.app.screens.help.ErrorReportWriter
import game.perpetual.app.screens.help.FIRST_SEED
import game.perpetual.app.screens.help.FIRST_SIDE
import game.perpetual.app.screens.help.Seen
import game.perpetual.app.screens.help.Tour
import game.perpetual.app.screens.help.TourCard
import game.perpetual.app.screens.help.ViewAt
import game.perpetual.app.screens.help.rememberErrorExport
import game.perpetual.app.screens.inspector.FollowCamera
import game.perpetual.app.screens.inspector.Follower
import game.perpetual.app.screens.inspector.InspectorHooks
import game.perpetual.app.screens.inspector.InspectorSheet
import game.perpetual.app.screens.inspector.LocalInspectorHooks
import game.perpetual.app.screens.inspector.inspectLongPress
import game.perpetual.app.screens.inspector.inspectTap
import game.perpetual.app.screens.inspector.stopsFollowing
import game.perpetual.app.screens.newworld.depositName
import game.perpetual.app.screens.world.paint.PaintSheet
import game.perpetual.app.screens.world.paint.PaintState
import game.perpetual.app.screens.world.paint.PaintTab
import game.perpetual.app.screens.world.paint.worldData
import game.perpetual.app.session.Heat
import game.perpetual.app.session.SaveOutcome
import game.perpetual.app.session.SimSession
import game.perpetual.app.session.Speed
import game.perpetual.app.settings.SettingsStore
import game.perpetual.app.ui.CommandSender
import game.perpetual.app.ui.MessageBar
import game.perpetual.app.ui.Notice
import game.perpetual.app.ui.RadioRow
import game.perpetual.app.ui.Season
import game.perpetual.app.ui.TouchSize
import game.perpetual.app.ui.autosaveOf
import game.perpetual.app.ui.saveFailureText
import game.perpetual.app.ui.seasonOf
import game.perpetual.app.ui.text.eventText
import game.perpetual.app.ui.yearOf
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HUD_EVERY_MS = 250L
private const val NEWS_FOR_MS = 4_000L
private const val TOUR_EVERY_MS = 300L

/** How much of the room that it shares with a sheet the card of the first steps may take. The rest is the sheet's. */
private const val CARD_SHARE = 0.6f

/**
 * The map and everything around it (spec 10.4, 10.5). [slot] is where Save and leaving write the world to. [menu], [extraTools],
 * [paintTabs] and [modes] are what there is something behind. [onMenu] gets the entries that open another screen, and the debug
 * file, which is offered after a fault of the simulation too. [camera] and [follower], who keeps it with a person, should outlast a
 * rotation. [onTree] opens the tech tree, for a person and at a node if they are given, and [onChronicle] the chronicle at what is
 * gone; on a wide window the chronicle stands beside the map instead (spec 10.10). [errorReport] is offered after a fault too
 * (spec 11.4). In the first world the steps of spec 10.12 are shown until the setting says that they are done: under the map, or
 * beside it on a window that is sideways or wide, and never over it.
 */
@Composable
fun WorldScreen(
    session: SimSession,
    settings: SettingsStore,
    slot: String,
    onHome: () -> Unit,
    onMenu: (WorldMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    menu: Set<WorldMenuItem> = WorldMenuItem.entries.toSet(),
    extraTools: List<ExtraTool> = emptyList(),
    paintTabs: Set<PaintTab> = PaintTab.entries.toSet(),
    camera: MapCamera = remember { MapCamera() },
    follower: Follower = remember { Follower() },
    modes: Set<MapMode> = MapMode.entries.toSet(),
    onTree: (person: Int?, node: Int?) -> Unit = { _, _ -> },
    onChronicle: (Ref) -> Unit = {},
    errorReport: ErrorReportWriter? = null,
) {
    val scope = rememberCoroutineScope()
    val options by settings.current.collectAsStateWithLifecycle()
    val status by session.status.collectAsStateWithLifecycle()
    val inspected by session.inspect.collectAsStateWithLifecycle()
    val sender = remember(session) { CommandSender(session) }
    val paint = rememberSaveable(saver = PaintState.Saver) { PaintState() }
    var toolIndex by rememberSaveable { mutableIntStateOf(ToolChoice.LOOK.index) }
    val tool = ToolChoice(toolIndex)
    var menuOpen by remember { mutableStateOf(false) }
    var mapModes by remember { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(MapMode.NORMAL) }
    var deposit by rememberSaveable { mutableStateOf(Deposit.COPPER) }
    var saveFailed by remember { mutableStateOf<SaveOutcome.Failed?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var docked by rememberSaveable { mutableStateOf(false) }
    var about by remember { mutableStateOf<Ref?>(null) }
    val data = if (tool == ToolChoice.PAINT) worldData(sender) else null

    val tour = rememberSaveable(saver = Tour.Saver) { Tour() }
    var firstWorld by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session) { firstWorld = isFirstWorld(session) }
    // Asked for again in Settings after it was finished here
    LaunchedEffect(options.tutorialDone) { if (!options.tutorialDone && tour.step == null) tour.restart() }
    val touring = firstWorld && !options.tutorialDone && tour.step != null

    var hud by remember(session) { mutableStateOf(hudOf(session.latest.get())) }
    LaunchedEffect(session) {
        while (true) {
            hud = hudOf(session.latest.get())
            delay(HUD_EVERY_MS)
        }
    }

    // A world that stopped with an error is not saved over the last good save (spec 11.2)
    val crashed = status.crashedAt
    fun leave() {
        if (leaving) return
        leaving = true
        scope.launch {
            val outcome = if (crashed == null) session.save(slot) else null
            if (outcome is SaveOutcome.Failed) {
                saveFailed = outcome
                leaving = false
            } else {
                session.stop()
                onHome()
            }
        }
    }

    fun save() {
        if (crashed != null) return
        scope.launch {
            when (val outcome = session.save(slot)) {
                is SaveOutcome.Failed -> saveFailed = outcome
                is SaveOutcome.Done -> saved = true
            }
        }
    }

    val resolver = LocalContext.current.contentResolver
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            scope.launch {
                val out = withContext(Dispatchers.IO) { runCatching { resolver.openOutputStream(uri) }.getOrNull() }
                val outcome = out?.use { session.export(it) }
                if (outcome is SaveOutcome.Done) saved = true else sender.say(R.string.world_export_failed)
            }
        }
    }

    fun setTool(choice: ToolChoice) {
        toolIndex = choice.index
    }

    BackHandler {
        when (backStep(inspected != null, menuOpen, tool)) {
            BackStep.CLOSE_INSPECTOR -> session.select(null)
            BackStep.CLOSE_MENU -> menuOpen = false
            BackStep.CLOSE_TOOL -> setTool(ToolChoice.LOOK)
            BackStep.LEAVE -> leave()
        }
    }

    val view = LocalView.current
    val awake = options.keepScreenOn && status.speed != Speed.PAUSED
    DisposableEffect(awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }
    // Android's "remove animations" sets this scale to 0
    val reduceMotion = options.reduceMotion ?: (Global.getFloat(resolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f)

    fun stroke(tiles: IntArray) {
        val command = paint.command(tiles)
        if (command == null) {
            sender.say(if (paint.tab == PaintTab.WATER) R.string.world_choose_water else R.string.world_choose_plant)
        } else {
            sender.send(command) { if (command is Command.PaintWater && command.body > 0) tour.painted() }
        }
    }

    fun lookAt(tile: TileIndex) {
        follower.stop()
        camera.goTo(tile)
    }

    fun longPress(tile: TileIndex) {
        // With a tool in hand nobody wants the map to move away (spec 10.9)
        scope.launch { if (tool == ToolChoice.LOOK) inspectLongPress(session, follower, tile) else inspectTap(session, tile) }
    }

    fun tap(tile: TileIndex) {
        when (tool.mapTool(extraTools)) {
            MapTool.LOOK -> scope.launch { inspectTap(session, tile) }

            MapTool.PAINT -> Unit

            // MapView sends a stroke for a tap
            MapTool.PLACE -> tool.extra(extraTools)?.onTap?.invoke(tile, sender)
        }
    }

    var lastSpeed by rememberSaveable { mutableStateOf(Speed.DAY) }
    if (status.speed != Speed.PAUSED) lastSpeed = status.speed

    fun key(key: MapKey) {
        when (key) {
            MapKey.Pause -> session.setSpeed(if (status.speed == Speed.PAUSED) lastSpeed else Speed.PAUSED)

            // The speeds stand in this order, after Pause
            is MapKey.Speed -> session.setSpeed(Speed.entries[key.number])

            MapKey.Undo -> sender.send(Command.UndoPaint)
        }
    }

    /** Takes the map and the inspector to the nearest of something, as TalkBack has no other way to find it (spec 10.11). */
    fun nearest(find: (SimState, TileIndex) -> Place?, none: Int) {
        scope.launch {
            val from = camera.centre
            val place = session.query { s, _ -> find(s, from) }
            if (place == null) {
                sender.say(none)
            } else {
                lookAt(place.tile)
                session.select(place.ref)
            }
        }
    }

    if (touring) {
        TourWatch(session, camera, tour, inspected?.ref is Ref.Human, status.speed != Speed.PAUSED)
    }
    fun endTour() {
        scope.launch { settings.update { it.copy(tutorialDone = true) } }
    }
    LaunchedEffect(firstWorld, tour.step) { if (firstWorld && tour.step == null && !options.tutorialDone) endTour() }

    val nearPerson = CustomAccessibilityAction(stringResource(R.string.world_nearest_person)) {
        nearest(::nearestPerson, R.string.world_nobody)
        true
    }
    val nearSettlement = CustomAccessibilityAction(stringResource(R.string.world_nearest_settlement)) {
        nearest(::nearestSettlement, R.string.world_no_settlement)
        true
    }
    val mapLabel = stringResource(R.string.world_map)
    val whatIsHere = CustomAccessibilityAction(stringResource(R.string.world_what_is_here)) {
        session.select(Ref.Tile(camera.centre))
        true
    }
    FollowCamera(session, camera, follower)
    BoxWithConstraints(modifier.fillMaxSize().worldKeys(::key)) {
        val layout = layoutFor(maxWidth.value.toInt(), maxHeight.value.toInt())
        val halfHeight = maxHeight / 2
        val sheet: (@Composable (Modifier) -> Unit)? = if (tool == ToolChoice.LOOK) {
            null
        } else {
            { m ->
                Surface(m, tonalElevation = 2.dp) {
                    if (tool == ToolChoice.PAINT) {
                        PaintSheet(sender, paint, data, paintTabs, { setTool(ToolChoice.LOOK) })
                    } else {
                        tool.extra(extraTools)?.sheet?.invoke(sender) { setTool(ToolChoice.LOOK) }
                    }
                }
            }
        }
        val person = (inspected?.ref as? Ref.Human)?.id
        val hooks = InspectorHooks(
            settings,
            follower,
            onNode = { node -> onTree(person, node) },
            onGive = { human -> onTree(human, null) },
            onChronicle = {
                inspected?.ref?.let { gone ->
                    if (layout == WorldLayout.WIDE) {
                        about = gone
                        docked = true
                        session.select(null)
                    } else {
                        onChronicle(gone)
                    }
                }
            },
        )
        val inspector: (@Composable (Modifier) -> Unit)? = inspected?.let {
            { m ->
                CompositionLocalProvider(LocalInspectorHooks provides hooks) {
                    Box(m) { InspectorSheet(session) { session.select(null) } }
                }
            }
        }

        @Composable
        fun toolButtons(button: @Composable (ToolChoice, Int) -> Unit) {
            button(ToolChoice.LOOK, R.string.world_tool_look)
            button(ToolChoice.PAINT, R.string.world_tool_paint)
            extraTools.forEachIndexed { i, extra -> button(ToolChoice(i), extra.label) }
        }

        Row(Modifier.fillMaxSize()) {
            if (layout == WorldLayout.WIDE) {
                Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(4.dp), Arrangement.spacedBy(8.dp)) {
                    toolButtons { choice, label -> ModeButton(stringResource(label), choice == tool) { setTool(choice) } }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        hud?.let { h ->
                            val season = stringResource(seasonName(seasonOf(h.tick)))
                            Text(stringResource(R.string.world_date, yearOf(h.tick), season))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Stat(R.string.world_stat_people, R.string.world_stat_people_label, h.people)
                                Stat(R.string.world_stat_perpetuals, R.string.world_stat_perpetuals_label, h.perpetuals)
                                Stat(R.string.world_stat_animals, R.string.world_stat_animals_label, h.animals)
                            }
                        }
                    }
                    Box {
                        val label = stringResource(R.string.world_menu)
                        TextButton({ menuOpen = true }, Modifier.heightIn(min = TouchSize).semantics { contentDescription = label }) {
                            Text(stringResource(R.string.world_menu_sign))
                        }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            for (item in WorldMenuItem.entries.filter { it in menu }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(menuName(item))) },
                                    onClick = {
                                        menuOpen = false
                                        when (item) {
                                            WorldMenuItem.MAP_MODES -> mapModes = true
                                            WorldMenuItem.SAVE -> save()
                                            WorldMenuItem.EXPORT -> exporter.launch("$slot.ppw")
                                            WorldMenuItem.HOME -> leave()
                                            WorldMenuItem.CHRONICLE -> if (layout == WorldLayout.WIDE) docked = !docked else onMenu(item)
                                            else -> onMenu(item)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    MapView(
                        session = session,
                        camera = camera,
                        tool = tool.mapTool(extraTools),
                        brush = if (tool == ToolChoice.PAINT) paint.brush else 0,
                        reduceMotion = reduceMotion,
                        onTap = ::tap,
                        onLongPress = ::longPress,
                        onStroke = { if (tool == ToolChoice.PAINT) stroke(it) },
                        palette = options.palette,
                        modifier = Modifier.fillMaxSize().stopsFollowing(follower).semantics {
                            contentDescription = mapLabel
                            customActions = listOf(whatIsHere, nearPerson, nearSettlement)
                        },
                    )
                    Column(Modifier.align(Alignment.TopCenter)) {
                        ToolBanner(tool.mapTool(extraTools))
                        if (status.heat == Heat.SEVERE) Banner(stringResource(R.string.world_heat_notice))
                        hud?.soulsLeftWaiting?.takeIf { it > 0 }?.let {
                            Banner(pluralStringResource(R.plurals.world_souls_waiting, it, it))
                        }
                        MessageBar(sender)
                        FollowSign(session, follower)
                    }
                    Column(Modifier.align(Alignment.CenterEnd).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                        ZoomButton(R.string.world_zoom_in, stringResource(R.string.world_zoom_in_sign)) { camera.zoomBy(2f) }
                        ZoomButton(R.string.world_zoom_out, stringResource(R.string.world_zoom_out_sign)) { camera.zoomBy(0.5f) }
                    }
                    if (options.newsLine) NewsLine(hud, ::lookAt, Modifier.align(Alignment.BottomCenter))
                }
                if (layout == WorldLayout.PHONE || layout == WorldLayout.MEDIUM) {
                    // On a phone both would leave no map, so the inspector takes the sheet's place
                    val under = if (layout == WorldLayout.PHONE) inspector ?: sheet else sheet
                    // The first steps share the half of the window that a sheet may take, so that the two never take more
                    Column(Modifier.fillMaxWidth().heightIn(max = halfHeight)) {
                        if (touring) TourCard(tour, tour::skip, ::endTour, Modifier.heightIn(max = halfHeight * CARD_SHARE))
                        under?.invoke(Modifier.fillMaxWidth().weight(1f, fill = false))
                    }
                }
                // 8 dp between the two rows of buttons (spec 10.11)
                val bar = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                FlowRow(
                    bar,
                    horizontalArrangement = if (layout == WorldLayout.SIDEWAYS) Arrangement.Start else Arrangement.SpaceEvenly,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    for (speed in Speed.entries) {
                        val label = stringResource(speedDescription(speed))
                        ModeButton(stringResource(speedName(speed)), status.speed == speed, label) { session.setSpeed(speed) }
                    }
                    val rate = hud?.ticksPerSecond ?: 0f
                    if (hud != null && showRate(status.speed, rate)) Text(stringResource(R.string.world_rate, rate))
                }
                if (layout != WorldLayout.WIDE) {
                    FlowRow(bar, horizontalArrangement = Arrangement.SpaceEvenly) {
                        toolButtons { choice, label -> ModeButton(stringResource(label), choice == tool) { setTool(choice) } }
                    }
                }
            }
            // Beside the map: sheets on a phone held sideways, the inspector from 600 dp up (spec 10.10)
            val beside: Pair<Dp, @Composable (Modifier) -> Unit>? = when (layout) {
                WorldLayout.PHONE -> null

                WorldLayout.SIDEWAYS -> (inspector ?: sheet)?.let { 360.dp to it }

                WorldLayout.MEDIUM -> inspector?.let { 360.dp to it }

                // All at once would leave no map, so they stand before each other: what was tapped, the tool, the chronicle
                WorldLayout.WIDE -> if (inspector != null) {
                    400.dp to inspector
                } else if (sheet != null) {
                    320.dp to sheet
                } else if (docked) {
                    360.dp to { m -> DockedChronicle(session, ::lookAt, about, { docked = false }, m) }
                } else {
                    null
                }
            }
            val cardBeside = touring && (layout == WorldLayout.SIDEWAYS || layout == WorldLayout.WIDE)
            if (beside != null || cardBeside) {
                Column(Modifier.width(beside?.first ?: 320.dp).fillMaxHeight()) {
                    if (cardBeside) {
                        val most = if (beside == null) this@BoxWithConstraints.maxHeight else halfHeight * 2 * CARD_SHARE
                        TourCard(tour, tour::skip, ::endTour, Modifier.heightIn(max = most))
                    }
                    beside?.second?.invoke(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }

    if (mapModes) {
        MapModeDialog(modes, mode, deposit, onPick = { m, d ->
            mode = m
            deposit = d
            session.setMapMode(m, d.takeIf { m == MapMode.DEPOSIT })
        }, onClose = { mapModes = false })
    }
    if (saved) Notice(stringResource(R.string.world_saved), stringResource(R.string.home_ok), { saved = false })
    val exportReport = errorReport?.let { rememberErrorExport(it) }
    CrashAndSaveNotices(session, slot, crashed, status.saveFailed, saveFailed, exportReport, onSaveNoticeClosed = {
        saveFailed = null
    }, onLeave = ::leave, onDebugFile = if (WorldMenuItem.DEBUG_FILE in menu) ({ onMenu(WorldMenuItem.DEBUG_FILE) }) else null)
}

private fun seasonName(season: Season): Int = when (season) {
    Season.SPRING -> R.string.world_season_spring
    Season.SUMMER -> R.string.world_season_summer
    Season.AUTUMN -> R.string.world_season_autumn
    Season.WINTER -> R.string.world_season_winter
}

@Composable
private fun CrashAndSaveNotices(
    session: SimSession,
    slot: String,
    crashedAt: Int?,
    autosaveFailed: SaveOutcome.Failed?,
    saveFailed: SaveOutcome.Failed?,
    onErrorReport: (() -> Unit)?,
    onSaveNoticeClosed: () -> Unit,
    onLeave: () -> Unit,
    onDebugFile: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    var seen by remember { mutableStateOf<SaveOutcome.Failed?>(null) }
    var reopenFailed by remember { mutableStateOf(false) }
    val failed = saveFailed ?: autosaveFailed?.takeIf { it !== seen }
    if (failed != null) {
        Notice(stringResource(R.string.world_save_failed, saveFailureText(failed)), stringResource(R.string.home_ok), {
            seen = autosaveFailed
            onSaveNoticeClosed()
        })
    }
    if (crashedAt != null) {
        val text = stringResource(R.string.world_crashed, yearOf(crashedAt))
        Notice(
            if (reopenFailed) text + "\n" + stringResource(R.string.world_reopen_failed) else text,
            confirm = stringResource(R.string.world_reopen_autosave),
            onConfirm = {
                scope.launch {
                    val saves = session.slots()
                    // A world that could not be started cannot be asked, but its save says which it is
                    val (name, seed) = try {
                        session.query { s, _ -> s.name to s.spec.seed }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        saves.firstOrNull { it.slot == slot }?.header.let { it?.name to it?.seed }
                    }
                    val auto = if (name == null || seed == null) null else autosaveOf(name, seed, saves)
                    reopenFailed = auto == null || session.load(auto.slot) is SaveOutcome.Failed
                }
            },
            dismiss = stringResource(R.string.world_menu_home),
            onDismiss = onLeave,
            extra = onDebugFile?.let { stringResource(R.string.debug_file) to it },
            more = onErrorReport?.let { stringResource(R.string.help_report) to it },
        )
    }
}

@Composable
private fun Stat(text: Int, description: Int, value: Int) {
    val label = stringResource(description, value)
    Text(stringResource(text, value), Modifier.semantics { contentDescription = label })
}

@Composable
private fun ModeButton(text: String, chosen: Boolean, description: String? = null, onClick: () -> Unit) {
    val modifier = Modifier.heightIn(min = TouchSize).widthIn(min = TouchSize).semantics {
        selected = chosen
        if (description != null) contentDescription = description
    }
    val padding = ButtonDefaults.TextButtonContentPadding
    if (chosen) {
        Button(onClick, modifier, contentPadding = padding) { Text(text) }
    } else {
        OutlinedButton(onClick, modifier, contentPadding = padding) { Text(text) }
    }
}

@Composable
private fun ZoomButton(description: Int, sign: String, onClick: () -> Unit) {
    val label = stringResource(description)
    Button(onClick, Modifier.heightIn(min = TouchSize).widthIn(min = TouchSize).semantics { contentDescription = label }) {
        Text(sign)
    }
}

@Composable
private fun Banner(text: String) {
    val told = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    Surface(color = MaterialTheme.colorScheme.error, modifier = told) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable
private fun ToolBanner(tool: MapTool) {
    when (tool) {
        MapTool.LOOK -> Unit
        MapTool.PAINT -> Banner(stringResource(R.string.world_painting))
        MapTool.PLACE -> Banner(stringResource(R.string.world_placing))
    }
}

/** Whether this is the world of spec 10.12. */
private suspend fun isFirstWorld(session: SimSession): Boolean = try {
    session.query { s, _ -> s.spec.seed == FIRST_SEED && s.spec.side == FIRST_SIDE }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/** Looks at the map and the world a few times a second, and moves the first steps on. */
@Composable
private fun TourWatch(session: SimSession, camera: MapCamera, tour: Tour, person: Boolean, running: Boolean) {
    val inspecting by rememberUpdatedState(person)
    val going by rememberUpdatedState(running)
    LaunchedEffect(session, camera, tour) {
        while (true) {
            val world = try {
                session.query { s, _ ->
                    s.world.airBase.oxygen to s.pins.any { s.humans.slotOf(it).let { i -> i >= 0 && s.humans.soul[i] >= 0 } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val view = camera.view?.let { ViewAt(it.x, it.y, it.scale) }
            tour.see(Seen(view, inspecting, going, world?.first, world?.second == true))
            delay(TOUR_EVERY_MS)
        }
    }
}

/** Says whom the camera stays with, while it does. A tap lets them go. */
@Composable
private fun FollowSign(session: SimSession, follower: Follower) {
    val id = follower.followed
    var name by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        if (id < 0) return@LaunchedEffect
        name = try {
            session.query { s, _ -> s.humans.slotOf(id).let { slot -> if (slot < 0) null else s.humans.name[slot] } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val followed = name ?: return
    val label = stringResource(R.string.world_following_label, followed)
    Surface(
        onClick = follower::stop,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.padding(4.dp).heightIn(min = TouchSize).semantics { contentDescription = label },
    ) {
        Text(stringResource(R.string.world_following, followed), Modifier.padding(12.dp))
    }
}

/** The chronicle beside the map (spec 10.10). */
@Composable
private fun DockedChronicle(session: SimSession, onGoTo: (TileIndex) -> Unit, about: Ref?, onClose: () -> Unit, modifier: Modifier) {
    Surface(modifier, tonalElevation = 2.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.world_menu_chronicle),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClose, Modifier.heightIn(min = TouchSize)) { Text(stringResource(R.string.world_close_chronicle)) }
            }
            ChroniclePanel(session, onGoTo, Modifier.weight(1f), about)
        }
    }
}

/** Each new chronicle entry, for 4 seconds. A tap goes to where it happened. */
@Composable
private fun NewsLine(hud: Hud?, onGoTo: (TileIndex) -> Unit, modifier: Modifier) {
    val tracker = remember { NewsTracker() }
    var shown by remember { mutableStateOf<SimEvent?>(null) }
    LaunchedEffect(hud == null, hud?.newest) {
        if (hud == null) return@LaunchedEffect
        tracker.see(hud.newest)?.let {
            shown = it
            delay(NEWS_FOR_MS)
            shown = null
        }
    }
    val event = shown ?: return
    val resources = LocalResources.current
    Surface(
        onClick = { if (event.tile >= 0) onGoTo(event.tile) },
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth().heightIn(min = TouchSize),
    ) {
        Text(stringResource(R.string.world_news, eventText(resources, event)), Modifier.padding(12.dp))
    }
}

@Composable
private fun MapModeDialog(
    offered: Set<MapMode>,
    mode: MapMode,
    deposit: Deposit,
    onPick: (MapMode, Deposit) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.world_menu_map_modes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (m in MapMode.entries.filter { it in offered }) RadioRow(stringResource(modeName(m)), m == mode, { onPick(m, deposit) })
                if (mode == MapMode.DEPOSIT) {
                    Spacer(Modifier.padding(4.dp))
                    for (d in Deposit.entries) {
                        RadioRow(stringResource(depositName(d)), d == deposit, { onPick(mode, d) }, Modifier.padding(start = 24.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.world_done)) } },
    )
}

private fun menuName(item: WorldMenuItem): Int = when (item) {
    WorldMenuItem.CHRONICLE -> R.string.world_menu_chronicle
    WorldMenuItem.PEOPLE -> R.string.world_menu_people
    WorldMenuItem.PERPETUALS -> R.string.perpetuals_title
    WorldMenuItem.TECH_TREE -> R.string.world_menu_tech_tree
    WorldMenuItem.WORLD_LAWS -> R.string.laws_title
    WorldMenuItem.MAP_MODES -> R.string.world_menu_map_modes
    WorldMenuItem.SAVE -> R.string.world_menu_save
    WorldMenuItem.EXPORT -> R.string.world_menu_export
    WorldMenuItem.SETTINGS -> R.string.settings_title
    WorldMenuItem.HELP -> R.string.world_menu_help
    WorldMenuItem.DEBUG_FILE -> R.string.debug_file
    WorldMenuItem.HOME -> R.string.world_menu_home
}

private fun speedName(speed: Speed): Int = when (speed) {
    Speed.PAUSED -> R.string.world_speed_pause
    Speed.DAY -> R.string.world_speed_day
    Speed.WEEK -> R.string.world_speed_week
    Speed.MONTH -> R.string.world_speed_month
    Speed.MAX -> R.string.world_speed_max
}

private fun speedDescription(speed: Speed): Int = when (speed) {
    Speed.PAUSED -> R.string.world_speed_pause_label
    Speed.DAY -> R.string.world_speed_day_label
    Speed.WEEK -> R.string.world_speed_week_label
    Speed.MONTH -> R.string.world_speed_month_label
    Speed.MAX -> R.string.world_speed_max_label
}

private fun modeName(mode: MapMode): Int = when (mode) {
    MapMode.NORMAL -> R.string.world_mode_normal
    MapMode.FERTILITY -> R.string.world_mode_fertility
    MapMode.POISON -> R.string.world_mode_poison
    MapMode.MOISTURE -> R.string.world_mode_moisture
    MapMode.WARMTH -> R.string.world_mode_warmth
    MapMode.SETTLEMENTS -> R.string.world_mode_settlements
    MapMode.KNOWLEDGE -> R.string.world_mode_knowledge
    MapMode.DEPOSIT -> R.string.world_mode_deposit
}
