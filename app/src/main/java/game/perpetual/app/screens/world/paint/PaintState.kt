package game.perpetual.app.screens.world.paint

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind

enum class PaintTab { LAND, WATER, PLANTS }

const val MAX_BRUSH = 8

/** What the next stroke paints (spec 2.12). */
@Stable
class PaintState {
    var tab by mutableStateOf(PaintTab.LAND)
    var brush by mutableIntStateOf(1)
    var material by mutableIntStateOf(0)

    /** A water body's id, 0 to take water away, or -1 while none is chosen. */
    var body by mutableIntStateOf(-1)

    /** A plant species' id, or -1 while none is chosen. */
    var plant by mutableIntStateOf(-1)
    var amount by mutableIntStateOf(50)
    var erase by mutableStateOf(false)

    /** One stroke over [tiles], which is one command and one step to undo. Null while nothing is chosen. */
    fun command(tiles: IntArray): Command? = when (tab) {
        PaintTab.LAND -> Command.Paint(tiles, material)

        PaintTab.WATER -> if (body < 0) null else Command.PaintWater(tiles, body)

        PaintTab.PLANTS -> when {
            erase -> Command.SetPlants(tiles, EVERY_PLANT, 0)
            plant < 0 -> null
            else -> Command.SetPlants(tiles, plant, amount)
        }
    }

    companion object {
        /** What stands for all plants when they are erased (spec 8.1). */
        private const val EVERY_PLANT = -1

        /** So that a rotation keeps the choice. */
        val Saver = listSaver<PaintState, Int>(
            save = { listOf(it.tab.ordinal, it.brush, it.material, it.body, it.plant, it.amount, if (it.erase) 1 else 0) },
            restore = {
                PaintState().apply {
                    tab = PaintTab.entries[it[0]]
                    brush = it[1]
                    material = it[2]
                    body = it[3]
                    plant = it[4]
                    amount = it[5]
                    erase = it[6] == 1
                }
            },
        )
    }
}

/** A new body with the properties of its kind (spec 2.3). */
fun newWater(kind: WaterKind, name: String): WaterBody = WaterBody(
    id = -1,
    name = name,
    kind = kind,
    salt = if (kind == WaterKind.SEA) 8f else 0f,
    poison = 0f,
    acid = 1f,
    nourishment = if (kind == WaterKind.RIVER) 5f else 6f,
)
