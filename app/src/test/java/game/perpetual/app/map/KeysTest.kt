package game.perpetual.app.map

import androidx.compose.ui.input.key.Key
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The keys of spec 10.9 that the screen acts on. */
class KeysTest {
    @Test
    fun spacePausesAndTheNumbersAreTheFourSpeeds() {
        assertEquals(MapKey.Pause, mapKey(Key.Spacebar, ctrl = false))
        val numbers = listOf(Key.One, Key.Two, Key.Three, Key.Four)
        val pad = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4)
        for (i in 0..3) {
            assertEquals(MapKey.Speed(i + 1), mapKey(numbers[i], ctrl = false))
            assertEquals(MapKey.Speed(i + 1), mapKey(pad[i], ctrl = false))
        }
    }

    @Test
    fun ctrlZUndoes() {
        assertEquals(MapKey.Undo, mapKey(Key.Z, ctrl = true))
    }

    @Test
    fun otherKeysAreLeftAlone() {
        assertEquals(null, mapKey(Key.Z, ctrl = false))
        assertEquals(null, mapKey(Key.Five, ctrl = false))
        // A shortcut of the system or the keyboard is not a speed
        assertEquals(null, mapKey(Key.One, ctrl = true))
        assertEquals(null, mapKey(Key.Spacebar, ctrl = true))
    }
}
