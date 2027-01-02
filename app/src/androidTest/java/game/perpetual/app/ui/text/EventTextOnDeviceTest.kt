package game.perpetual.app.ui.text

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** With Android's own resources: the formats of every sentence and the names that are looked up by name. */
@RunWith(AndroidJUnit4::class)
class EventTextOnDeviceTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun everyKindOfEventGivesASentence() {
        for (kind in EventKind.entries) {
            val e = SimEvent(1, kind, 1, 2, 3, "make-fire", "Ona", "Aru")
            for (text in listOf(eventText(res, e), memoryText(res, e), eventText(res, SimEvent(1, kind)))) {
                assertTrue("$kind: $text", text.endsWith(".") && "%" !in text && kind.name !in text)
            }
        }
    }

    @Test
    fun namesAreReadFromTheTreeStrings() {
        assertEquals("Make fire", nodeName(res, "make-fire", "?"))
        assertEquals("a wild fire", phenomenonName(res, "naturalFire"))
        assertEquals("light fire", actionName(res, "lightFire"))
    }
}
