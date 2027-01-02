package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.humans.infect
import game.perpetual.core.humans.startStrain
import game.perpetual.core.world.WorldRates
import game.perpetual.core.world.ignite

/** The radius of what covers the whole world, in the event. */
private const val WHOLE_WORLD = -1

/** The disasters of spec 8.2. A radius is a square around the place, as a storm's is. Each one that happens raises DISASTER. */
internal fun disaster(s: SimState, c: Command.Disaster, ctx: SimContext): CommandResult {
    // A drought is world-wide, so it asks for no place and no radius
    if (c.kind == DisasterKind.DROUGHT) {
        s.world.droughtDaysLeft = WorldRates.DROUGHT_DAYS
        return told(s, c.kind, WHOLE_WORLD, -1, ctx)
    }
    if (c.tile !in 0 until s.world.tiles) return refused(Refusal.OUT_OF_MAP)
    if (c.radius !in GodRates.LEAST_RADIUS..GodRates.MOST_RADIUS) return refused(Refusal.VALUE_OUT_OF_RANGE)

    val refusal = when (c.kind) {
        DisasterKind.STORM -> {
            s.world.storms += Storm(c.tile, c.radius, GodRates.STORM_DAYS)
            null
        }

        DisasterKind.FLOOD -> flood(s, c.tile, c.radius)

        DisasterKind.FIRE -> fire(s, c.tile, c.radius)

        DisasterKind.DISEASE -> disease(s, c.tile, c.radius, ctx)

        DisasterKind.CALM -> calm(s, c.tile, c.radius)

        DisasterKind.DROUGHT -> error("done above")
    }
    return if (refusal != null) refused(refusal) else told(s, c.kind, c.radius, c.tile, ctx)
}

private fun told(s: SimState, kind: DisasterKind, radius: Int, tile: TileIndex, ctx: SimContext): CommandResult {
    ctx.events += SimEvent(s.tick, EventKind.DISASTER, other = radius, tile = tile, tag = kind.name, keep = true)
    return CommandResult.Ok()
}

private fun flood(s: SimState, centre: TileIndex, radius: Int): Refusal? {
    var any = false
    forSquare(s, centre, radius) { t ->
        if (!isWater(s, t) && nearWater(s, t)) {
            s.world.floodDays[t] = WorldRates.FLOOD_DAYS.toByte()
            any = true
        }
    }
    return if (any) null else Refusal.NOTHING_TO_AFFECT
}

private fun nearWater(s: SimState, t: TileIndex): Boolean {
    var near = false
    forSquare(s, t, GodRates.FLOOD_FROM_WATER) { near = near || isWater(s, it) }
    return near
}

/** The player is not a person in the world, so what burns is natural fire (spec 2.8). */
private fun fire(s: SimState, centre: TileIndex, radius: Int): Refusal? {
    if (s.world.air.oxygen < Limits.FIRE_OXYGEN) return Refusal.NO_OXYGEN_FOR_FIRE
    var any = false
    forSquare(s, centre, radius) { if (ignite(s, it, byPerson = false)) any = true }
    return if (any) null else Refusal.NOTHING_TO_AFFECT
}

/** A new strain for up to 5 people who are there and not sick already, drawn by chance. */
private fun disease(s: SimState, centre: TileIndex, radius: Int, ctx: SimContext): Refusal? {
    val h = s.humans
    val side = s.world.side
    val there = IntArray(h.count)
    var count = 0
    for (slot in 0 until h.count) {
        if (h.awayUntil[slot] > s.tick || h.health[slot] <= 0f || h.infection[slot] >= 0) continue
        if (distance(side, centre, h.tile[slot]) <= radius) there[count++] = slot
    }
    if (count == 0) return Refusal.NOTHING_TO_AFFECT
    if (s.strains.none { it == null }) return Refusal.LIMIT_REACHED

    val rng = ctx.rng(Stream.GOD)
    val strain = startStrain(s, rng)
    for (i in 0 until minOf(GodRates.MOST_INFECTED, count)) {
        val pick = i + rng.int(count - i)
        val slot = there[pick]
        there[pick] = there[i]
        infect(s, slot, strain)
    }
    return null
}

/** Ends the drought, the storms that reach into the square and the fires in it. */
private fun calm(s: SimState, centre: TileIndex, radius: Int): Refusal? {
    val w = s.world
    var any = w.droughtDaysLeft > 0
    w.droughtDaysLeft = 0
    if (w.storms.removeAll { distance(w.side, centre, it.tile) <= radius + it.radius }) any = true
    forSquare(s, centre, radius) { t ->
        if (w.fireDays[t] > 0) {
            w.fireDays[t] = 0
            w.litByPerson[t] = 0
            any = true
        }
    }
    return if (any) null else Refusal.NOTHING_TO_AFFECT
}

private inline fun forSquare(s: SimState, centre: TileIndex, radius: Int, action: (TileIndex) -> Unit) {
    val side = s.world.side
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - radius)..minOf(side - 1, y + radius)) {
        for (nx in maxOf(0, x - radius)..minOf(side - 1, x + radius)) action(ny * side + nx)
    }
}

private fun distance(side: Int, a: TileIndex, b: TileIndex): Int = maxOf(Math.abs(a % side - b % side), Math.abs(a / side - b / side))
