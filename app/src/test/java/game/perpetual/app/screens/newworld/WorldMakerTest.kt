package game.perpetual.app.screens.newworld

import game.perpetual.app.session.Lines
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.fixtureTree
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.Collections

class WorldMakerTest {
    private val log = Lines()
    private val maker = GeneratingWorldMaker(fixtureTree, log, strict = true)
    private val spec = WorldSpec(7, 128, 0.45f, 2f, 1f, defaultAir, founders = 0, perpetualFounders = 0)

    @Test
    fun `the preview has no life, a new world has five years of it`() = runBlocking {
        assertEquals(0, maker.preview(spec).animals.count)
        val told = Collections.synchronizedList(ArrayList<Float>())
        val made = maker.create(spec) { told += it }
        assertEquals(5 * 365, made.tick)
        assertTrue(made.animals.count > 1000, "${made.animals.count} animals")
        assertEquals(1f, told.last())
    }

    @Test
    fun `cancelling ends it within days, not years`() = runBlocking {
        val begun = CompletableDeferred<Unit>()
        var last = 0f
        val job = launch {
            maker.create(spec) {
                last = it
                begun.complete(Unit)
            }
        }
        begun.await()
        job.cancelAndJoin()
        assertTrue(last < 0.5f, "stopped at $last")
        assertEquals(emptyList<String>(), log.all)
    }

    @Test
    fun `a fault is logged and passed on`() {
        assertThrows<IllegalArgumentException> { runBlocking { maker.create(spec.copy(side = 100)) {} } }
        assertTrue(log.all.single().startsWith("ERROR a new world could not be made"))
    }
}
