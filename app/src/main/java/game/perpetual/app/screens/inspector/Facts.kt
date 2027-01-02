package game.perpetual.app.screens.inspector

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState

/** What the actions need to know and a view does not say. */
internal class Facts(
    val ref: Ref,
    val nodes: Nodes,
    val perpetual: Boolean = false,
    val pinned: Boolean = false,
    /** For a soul: it waits to be born. */
    val waiting: Boolean = false,
    /** For a tile: it is water. */
    val water: Boolean = false,
    /** The chronicle entry about its end, if there is one. */
    val end: SimEvent? = null,
)

internal fun factsOf(s: SimState, ref: Ref): Facts {
    val nodes = Nodes.of(s)
    return when (ref) {
        is Ref.Human -> {
            val slot = s.humans.slotOf(ref.id)
            Facts(
                ref,
                nodes,
                perpetual = slot >= 0 && s.humans.soul[slot] >= 0,
                pinned = ref.id in s.pins,
                end = lastEntry(s) { (it.kind == EventKind.DEATH || it.kind == EventKind.REBIRTH) && it.actor == ref.id },
            )
        }

        is Ref.Settlement -> Facts(ref, nodes, end = lastEntry(s) { it.kind == EventKind.SETTLEMENT_ENDED && it.other == ref.id })

        is Ref.Record -> Facts(ref, nodes, end = lastEntry(s) { it.kind == EventKind.RECORD_LOST && it.other == ref.id })

        is Ref.Soul -> Facts(
            ref,
            nodes,
            waiting = ref.id in s.soulQueue,
            end = lastEntry(s) { it.kind == EventKind.REBIRTH && it.other == ref.id },
        )

        is Ref.Tile -> Facts(ref, nodes, water = ref.index in 0 until s.world.tiles && s.world.water[ref.index] != 0.toByte())

        is Ref.Animal -> Facts(ref, nodes)
    }
}

private fun lastEntry(s: SimState, matches: (SimEvent) -> Boolean): SimEvent? = s.chronicle.lastOrNull(matches)
