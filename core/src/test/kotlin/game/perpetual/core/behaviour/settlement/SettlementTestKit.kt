package game.perpetual.core.behaviour

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.grow

/** Settlements alone: nobody chooses or walks, and nobody's needs change. */
internal class Towns(val s: SimState, val ctx: MapContext = s.mapContext()) {
    val parts = FakeOthers()
    val system = SettlementSystem(parts)

    fun days(count: Int = 1, each: (SimState) -> Unit = {}) = repeat(count) {
        system.update(s, ctx)
        each(s)
        s.tick++
    }

    fun raised(p: Phenomenon) = ctx.fake.signs.raised.filter { it.second == p.ordinal }.map { it.first }
}

fun SimState.events(kind: EventKind): List<SimEvent> = events.filter { it.kind == kind }

fun SimState.membersOf(town: Settlement): List<Int> = (0 until humans.count).filter { humans.settlement[it] == town.id }

/** Edible plants of this biomass everywhere. */
fun SimState.meadow(biomass: Int = 60): Int {
    val plant = addPlant(edible = 8f)
    for (t in 0 until world.tiles) if (world.water[t].toInt() == 0) grow(plant, t, biomass)
    return plant
}
