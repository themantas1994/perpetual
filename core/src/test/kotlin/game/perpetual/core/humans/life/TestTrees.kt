package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.phenomenonIds

/** One node for each of [ids], which gives the action of the same name. */
internal fun treeOf(vararg ids: Pair<String, Mode>): TechTree = TechTree(
    nodes = ids.indices.map {
        TechNode(
            it, "node$it", "Node $it", 0,
            IntArray(
                0,
            ),
            emptyList(), emptyList(), IntArray(0), intArrayOf(it), IntArray(0), false, 6, 0f,
        )
    },
    actions = ids.mapIndexed { i, (id, mode) -> ActionDef(i, id, Purpose.MAKE, mode, 0, i) },
    phenomena = phenomenonIds,
    version = 2,
)

internal fun chillTree(): TechTree = treeOf("chill" to Mode.PRESERVE)

internal fun workTree(): TechTree = treeOf(
    "mine" to Mode.EXTRACT,
    "hunt" to Mode.HARVEST_ANIMAL,
    "buildHut" to Mode.BUILD_HOME,
    "makePowder" to Mode.FUEL_MAKE,
    "operate" to Mode.TREAT,
    "assistBirth" to Mode.MIDWIFE,
)
