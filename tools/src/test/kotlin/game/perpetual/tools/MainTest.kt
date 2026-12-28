package game.perpetual.tools

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MainTest {
    @Test
    fun `an unknown command fails`() {
        assertEquals(2, run(emptyList()))
        assertEquals(2, run(listOf("sock")))
    }
}
