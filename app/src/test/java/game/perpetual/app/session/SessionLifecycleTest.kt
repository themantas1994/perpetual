package game.perpetual.app.session

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Leaving and coming back (spec 9.6). */
class SessionLifecycleTest {
    @TempDir
    lateinit var dir: File

    private val owner = object : LifecycleOwner {
        override val lifecycle: Lifecycle get() = error("not asked for")
    }

    @Test
    fun `leaving saves and pauses, turning the phone does neither`() {
        val kit = Kit(File(dir, "worlds"))
        var turning = true
        val observer = SessionLifecycle(kit.session) { turning }
        kit.session.start(makeState())
        kit.session.setSpeed(Speed.DAY)

        observer.onStop(owner)
        assertEquals(Speed.DAY, kit.status.speed)
        assertFalse(File(dir, "worlds/auto.ppw").exists())

        turning = false
        observer.onStop(owner)
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertTrue(File(dir, "worlds/auto.ppw").isFile)
        assertEquals(Long.MAX_VALUE, kit.turn())

        observer.onStart(owner)
        assertEquals(Speed.PAUSED, kit.status.speed)
        assertTrue(kit.turn() < Long.MAX_VALUE)
        runBlocking { kit.session.flush() }
    }
}
