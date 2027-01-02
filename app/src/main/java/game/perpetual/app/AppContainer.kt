package game.perpetual.app

import android.app.Application
import android.content.Context
import game.perpetual.app.logging.AppLog
import game.perpetual.app.logging.CrashKeeper
import game.perpetual.app.logging.DebugSource
import game.perpetual.app.logging.DeviceInfo
import game.perpetual.app.logging.KeptText
import game.perpetual.app.logging.PhoneState
import game.perpetual.app.logging.writeErrorReport
import game.perpetual.app.screens.newworld.GeneratingWorldMaker
import game.perpetual.app.screens.newworld.WorldMaker
import game.perpetual.app.session.AndroidHeatSensor
import game.perpetual.app.session.SimSession
import game.perpetual.app.session.ThreadedSimSession
import game.perpetual.app.settings.DataStoreSettings
import game.perpetual.app.settings.SettingsStore
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.knowledge.TreeLoader
import java.io.File
import java.io.OutputStream

class PerpetualApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // For the debug file (decision 0004). First of all, so that a fault in making anything else is kept too
        if (BuildConfig.DEV_TOOLS) {
            val next = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler(CrashKeeper(KeptText.lastCrash(this), BuildConfig.VERSION_NAME, next = next))
        }
    }
}

/** What the app has one of, wired by hand (spec 9.3). It lives as long as the process. */
class AppContainer(private val app: Context) {
    val settings: SettingsStore = DataStoreSettings.open(app)
    private val logFile = AppLog.file(app)
    private val log = AppLog.open(logFile)
    private val worlds = File(app.filesDir, "worlds")

    /** Null if the game's own data cannot be read (spec 11.2). The log says why. */
    val tree: TechTree? = try {
        TreeLoader.load(TreeLoader::class.java.getResourceAsStream("/tech-tree.json")!!.use { it.readBytes().decodeToString() })
    } catch (e: Exception) {
        log.error("the tech tree cannot be read", e)
        null
    }

    /** The caller closes it. */
    fun openSession(tree: TechTree) = ThreadedSimSession(::newSimulation, worlds, tree, settings, AndroidHeatSensor(app), log = log)

    fun worldMaker(tree: TechTree): WorldMaker = GeneratingWorldMaker(tree, log)

    fun keepSpeedTest(report: String) = KeptText.lastSpeedTest(app).keep(report)

    /** The error report of spec 11.4, into a file that the player picked. */
    suspend fun writeErrorReport(out: OutputStream, session: SimSession) = writeErrorReport(out, session, logFile, DeviceInfo.ofThisPhone())

    fun debugSource() = DebugSource(
        device = DeviceInfo.ofThisPhone(),
        buildType = BuildConfig.BUILD_TYPE,
        phone = { PhoneState.now(app) },
        settings = { settings.current.value },
        worlds = worlds,
        lastCrash = KeptText.lastCrash(app)::read,
        lastSpeedTest = KeptText.lastSpeedTest(app)::read,
        log = { logFile.lastLines(Int.MAX_VALUE) },
    )
}
