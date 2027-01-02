package game.perpetual.app.screens.world.tools

import game.perpetual.core.contracts.Command
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Every command can be sent from some screen (spec 15.3, B15). It looks for each one where the screens build commands. Those of
 * the inspector's buttons and forms (B14) are asked for as soon as the inspector sends anything.
 */
class EveryCommandTest {
    private val main = File("src/main/java/game/perpetual/app/screens")

    private fun sources(folder: File) = folder.walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }

    @Test
    fun `every command can be sent from some screen`() {
        val all = Command::class.java.declaredClasses.map { it.simpleName }.filter { it != "DefaultImpls" }.toSet()
        assertEquals(27, all.size, "$all")
        val screens = sources(main)
        val missing = all.filterNot { Regex("\\bCommand\\.$it\\b").containsMatchIn(screens) }.toSet()
        val inspector = sources(File(main, "inspector"))
        val expected = if ("Command." in inspector) emptySet() else INSPECTOR
        assertEquals(emptySet<String>(), missing - expected)
    }

    private companion object {
        /** What spec 10.6 gives to the inspector alone: its buttons, and the forms behind the pencil. */
        val INSPECTOR = setOf(
            "EditAnimal", "RemoveAnimal", "EditHuman", "EditMemory", "Heal", "Kill", "SetPerpetual", "RemoveRecord", "EditSite",
            "EditSettlement", "EditTile",
        )
    }
}
