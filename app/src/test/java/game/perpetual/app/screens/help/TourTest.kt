package game.perpetual.app.screens.help

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The six steps of the first run (spec 10.12). Each is shown when the last is done, and each can be skipped. */
class TourTest {
    private fun seen(
        x: Float = 64f,
        y: Float = 64f,
        scale: Float = 4f,
        person: Boolean = false,
        running: Boolean = false,
        oxygen: Float = 7f,
        pinned: Boolean = false,
    ) = Seen(ViewAt(x, y, scale), person, running, oxygen, pinned)

    @Test
    fun theFirstWorldIsTheOneOfTheSpecification() {
        val spec = firstWorldForm("My world").spec()!!
        assertEquals(20260101L, spec.seed)
        assertEquals(128, spec.side)
        assertEquals(30 to 2, spec.founders to spec.perpetualFounders)
        assertEquals(false, spec.blank)
    }

    @Test
    fun theStepsComeInOrderEachWhenTheLastIsDone() {
        val tour = Tour()
        assertEquals(TourStep.LOOK, tour.step)
        tour.see(seen())
        // Both a drag and a pinch
        tour.see(seen(x = 70f))
        assertEquals(TourStep.LOOK, tour.step)
        tour.see(seen(x = 70f, scale = 8f))
        assertEquals(TourStep.TAP, tour.step)
        // Nothing of a later step counts early
        tour.see(seen(running = true, pinned = true))
        tour.painted()
        assertEquals(TourStep.TAP, tour.step)
        tour.see(seen(person = true))
        assertEquals(TourStep.TIME, tour.step)
        tour.see(seen(running = true))
        assertEquals(TourStep.WATER, tour.step)
        tour.painted()
        assertEquals(TourStep.AIR, tour.step)
        tour.see(seen(oxygen = 7f))
        assertEquals(false, tour.lowered)
        tour.see(seen(oxygen = 4f))
        assertEquals(TourStep.AIR, tour.step)
        assertEquals(true, tour.lowered)
        tour.see(seen(oxygen = 7f))
        assertEquals(TourStep.PIN, tour.step)
        tour.see(seen(pinned = true))
        assertEquals(null, tour.step)
    }

    @Test
    fun everyStepCanBeSkipped() {
        val tour = Tour()
        for (step in TourStep.entries) {
            assertEquals(step, tour.step)
            tour.skip()
        }
        assertEquals(null, tour.step)
        tour.skip()
        assertEquals(null, tour.step)
    }

    @Test
    fun aRotationKeepsWhereTheTourIs() {
        val tour = Tour()
        repeat(4) { tour.skip() }
        tour.see(seen(oxygen = 7f))
        tour.see(seen(oxygen = 3f))
        val back = Tour.restore(tour.save())
        assertEquals(TourStep.AIR, back.step)
        assertEquals(true, back.lowered)
        back.see(seen(oxygen = 7f))
        assertEquals(TourStep.PIN, back.step)
    }
}
