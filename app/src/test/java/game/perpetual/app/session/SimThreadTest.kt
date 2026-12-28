package game.perpetual.app.session

import game.perpetual.core.contracts.AirPatch
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.fixtures.makeState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** The real thread, with the real clock. */
class SimThreadTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `it runs on one thread called sim, saves on stop and ends on close`() = runBlocking {
        val kit = Kit(File(dir, "worlds"), driver = SimThread(), clock = FakeClock())
        val session = kit.session
        session.start(makeState())
        session.setSpeed(Speed.MAX)

        withTimeout(10_000) { while (session.query { s, _ -> s.tick } < 50) delay(1) }
        assertEquals("sim", session.query { _, _ -> Thread.currentThread().name })
        val result = CompletableDeferred<CommandResult>()
        session.send(Command.SetAir(AirPatch(oxygen = 3f))) { result.complete(it) }
        assertEquals(CommandResult.Ok(), withTimeout(10_000) { result.await() })

        session.stop()
        assertTrue(File(dir, "worlds/auto.ppw").length() > 0, "stop returns when the save is on disk")
        val at = session.query { s, _ -> s.tick }
        delay(50)
        assertEquals(at, session.query { s, _ -> s.tick })

        assertTrue(session.save("one") is SaveOutcome.Done)
        assertTrue(session.load("one") is SaveOutcome.Done)
        session.close()
        withTimeout(10_000) { while (Thread.getAllStackTraces().keys.any { it.name == "sim" && it.isAlive }) delay(1) }
    }

    @Test
    fun `a turn that keeps throwing does not spin the thread`() {
        val thread = SimThread()
        val turns = AtomicInteger()
        thread.start {
            turns.incrementAndGet()
            error("every turn fails")
        }

        Thread.sleep(300)
        thread.close()

        assertTrue(turns.get() in 1..3, "turns: ${turns.get()}")
    }

    @Test
    fun `a task that throws does not end the thread`() {
        val thread = SimThread()
        val turns = AtomicInteger()
        val ran = java.util.concurrent.CountDownLatch(1)
        thread.start {
            turns.incrementAndGet()
            Long.MAX_VALUE
        }
        thread.post { error("boom") }
        thread.post { ran.countDown() }

        assertTrue(ran.await(10, java.util.concurrent.TimeUnit.SECONDS))
        thread.close()
    }
}
