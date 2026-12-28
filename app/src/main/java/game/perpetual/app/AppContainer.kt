package game.perpetual.app

import android.app.Application
import android.content.Context
import game.perpetual.app.logging.AppLog
import game.perpetual.app.logging.CrashKeeper
import game.perpetual.app.logging.DebugSource
import game.perpetual.app.logging.DeviceInfo
import game.perpetual.app.logging.KeptText
import game.perpetual.app.logging.PhoneState
import game.perpetual.app.session.AndroidHeatSensor
import game.perpetual.app.session.ThreadedSimSession
import game.perpetual.app.settings.DataStoreSettings
import game.perpetual.app.settings.SettingsStore
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.knowledge.TreeLoader
import java.io.File

/** The debug and the speed build offer the debug file, and keep the last crash for it (decision 0004). */
val hasDebugFile: Boolean get() = BuildConfig.BUILD_TYPE != "release"

/** The speed build offers the first speed gate (spec 15.3, J1). */
val hasSpeedTest: Boolean get() = BuildConfig.BUILD_TYPE == "speed"

class PerpetualApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // First of all, so that a fault in making anything else is kept too
        if (hasDebugFile) {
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
    val lastSpeedTest = KeptText.lastSpeedTest(app)

    /** Null if the game's own data cannot be read (spec 11.2). The log says why. */
    val tree: TechTree? = try {
        TreeLoader.load(TreeLoader::class.java.getResourceAsStream("/tech-tree.json")!!.use { it.readBytes().decodeToString() })
    } catch (e: Exception) {
        log.error("the tech tree cannot be read", e)
        null
    }

    /** The caller closes it. */
    fun openSession(tree: TechTree) = ThreadedSimSession(::newSimulation, worlds, tree, settings, AndroidHeatSensor(app), log = log)

    val debugSource = DebugSource(
        device = DeviceInfo.ofThisPhone(),
        buildType = BuildConfig.BUILD_TYPE,
        phone = { PhoneState.now(app) },
        settings = { settings.current.value },
        worlds = worlds,
        lastCrash = KeptText.lastCrash(app)::read,
        lastSpeedTest = lastSpeedTest::read,
        log = { logFile.lastLines(Int.MAX_VALUE) },
    )
}
