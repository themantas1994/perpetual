package game.perpetual.app.session

import android.content.Context
import android.os.Build
import android.os.PowerManager

/** [HeatSensor] from Android's `PowerManager` (spec 9.9). [close] stops listening. */
class AndroidHeatSensor(context: Context) : HeatSensor {
    private val power = context.applicationContext.getSystemService(PowerManager::class.java)

    @Volatile
    override var status: Int = power.currentThermalStatus
        private set

    private val listener = PowerManager.OnThermalStatusChangedListener { status = it }

    init {
        power.addThermalStatusListener({ it.run() }, listener)
    }

    override val batterySaver: Boolean get() = power.isPowerSaveMode

    override fun headroom(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) power.getThermalHeadroom(FORECAST_SECONDS) else Float.NaN

    override fun close() = power.removeThermalStatusListener(listener)

    private companion object {
        const val FORECAST_SECONDS = 10
    }
}
