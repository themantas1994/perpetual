package game.perpetual.app.session

import game.perpetual.app.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The table of spec 9.9, with a fake sensor. */
class HeatRulesTest {
    private val sensor = FakeHeat()
    private val rules = HeatRules(sensor)
    private var now = 0L
    private val on = Settings(heatLimits = true)
    private val off = Settings(heatLimits = false)

    private fun after(seconds: Int) {
        repeat(seconds) {
            now += SECOND
            rules.update(now)
        }
    }

    private fun read(status: Int = 0, headroom: Float = 0.5f, saver: Boolean = false) {
        sensor.status = status
        sensor.headroom = headroom
        sensor.batterySaver = saver
        rules.update(now)
    }

    private fun assertState(heat: Heat, frames: Int, ticks: Float, settings: Settings = on) {
        assertEquals(heat, rules.heat)
        assertEquals(frames, rules.frameCap(settings), "frames")
        assertEquals(ticks, rules.tickCap(settings), "ticks")
    }

    @Test
    fun `a cool phone has no cap`() {
        read()
        assertState(Heat.NONE, 60, NO_CAP)
        assertEquals(30, rules.frameCap(Settings(frameCap = 30)))
    }

    @Test
    fun `each thermal status gives its row`() {
        val rows = listOf(
            0 to Triple(Heat.NONE, 60, NO_CAP),
            1 to Triple(Heat.LIGHT, 30, NO_CAP),
            2 to Triple(Heat.MODERATE, 30, 15f),
            3 to Triple(Heat.SEVERE, 30, 3f),
            4 to Triple(Heat.SEVERE, 30, 3f),
            6 to Triple(Heat.SEVERE, 30, 3f),
        )
        for ((status, row) in rows) {
            val fresh = HeatRules(FakeHeat(status = status))
            fresh.update(0)
            assertEquals(row.first, fresh.heat, "status $status")
            assertEquals(row.second, fresh.frameCap(on), "frames at status $status")
            assertEquals(row.third, fresh.tickCap(on), "ticks at status $status")
        }
    }

    @Test
    fun `each line of headroom gives its row`() {
        val rows = listOf(
            0.79f to Heat.NONE,
            0.80f to Heat.LIGHT,
            0.89f to Heat.LIGHT,
            0.90f to Heat.MODERATE,
            0.99f to Heat.MODERATE,
            1.00f to Heat.SEVERE,
            1.30f to Heat.SEVERE,
        )
        for ((headroom, heat) in rows) {
            val fresh = HeatRules(FakeHeat(headroom = headroom))
            fresh.update(0)
            assertEquals(heat, fresh.heat, "headroom $headroom")
        }
    }

    @Test
    fun `the hotter of status and headroom wins`() {
        read(status = 2, headroom = 0.5f)
        assertEquals(Heat.MODERATE, rules.heat)
        after(1)
        sensor.status = 0
        sensor.headroom = 1.1f
        after(10)
        assertEquals(Heat.SEVERE, rules.heat)
    }

    @Test
    fun `recovery needs 60 seconds below the line`() {
        read(status = 2)
        sensor.status = 0
        after(1) // the first cool reading
        after(59)
        assertState(Heat.MODERATE, 30, 15f)
        after(1)
        assertState(Heat.NONE, 60, NO_CAP)
    }

    @Test
    fun `a hot reading starts the 60 seconds again`() {
        read(status = 3)
        sensor.status = 1
        after(50)
        sensor.status = 3
        after(1)
        sensor.status = 1
        after(60)
        assertEquals(Heat.SEVERE, rules.heat)
        after(1)
        assertEquals(Heat.LIGHT, rules.heat)
    }

    @Test
    fun `after 60 seconds it falls to the hottest reading of those seconds`() {
        read(status = 3)
        sensor.status = 2
        after(1)
        sensor.status = 0
        after(60)
        assertEquals(Heat.MODERATE, rules.heat)
    }

    @Test
    fun `the player can turn off the first two rows but not the last`() {
        read(status = 1)
        assertState(Heat.LIGHT, 60, NO_CAP, off)
        read(status = 2)
        assertState(Heat.MODERATE, 60, NO_CAP, off)
        read(status = 3)
        assertState(Heat.SEVERE, 60, 3f, off)
    }

    @Test
    fun `battery saver caps like the first row`() {
        read(saver = true)
        assertState(Heat.NONE, 30, NO_CAP)
        assertState(Heat.NONE, 60, NO_CAP, off)
        read(saver = false)
        assertState(Heat.NONE, 60, NO_CAP)
    }

    @Test
    fun `headroom is asked for at most once every 10 seconds`() {
        read()
        after(9)
        assertEquals(1, sensor.headroomCalls)
        after(1)
        assertEquals(2, sensor.headroomCalls)
        after(100)
        assertEquals(12, sensor.headroomCalls)
    }

    @Test
    fun `a phone whose first headroom is not a number is not asked again`() {
        for (first in listOf(Float.NaN, 0f)) {
            val unsupported = FakeHeat(headroom = first)
            val fresh = HeatRules(unsupported)
            fresh.update(0)
            unsupported.headroom = 1.2f
            fresh.update(30 * SECOND)
            assertEquals(1, unsupported.headroomCalls, "first reading $first")
            assertEquals(Heat.NONE, fresh.heat)
        }
    }

    @Test
    fun `a later reading that is not a number counts as no reading`() {
        read(headroom = 0.5f)
        sensor.headroom = Float.NaN
        after(10)
        sensor.headroom = 0.95f
        after(10)
        assertEquals(Heat.MODERATE, rules.heat)
    }

    private companion object {
        const val SECOND = 1_000_000_000L
        val NO_CAP = Float.POSITIVE_INFINITY
    }
}
