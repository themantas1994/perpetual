package game.perpetual.core.god

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.humans.Genes
import game.perpetual.core.humans.PopulationCap
import game.perpetual.core.humans.createHuman
import game.perpetual.core.humans.freeName
import game.perpetual.core.humans.kill
import game.perpetual.core.humans.randomGenes
import game.perpetual.core.perpetual.setPerpetual

private const val FULL = 100f
private const val NEEDS = 5
private const val TRAITS = 8
private const val TOLERANCES = 5

/** The oxygen that a grown person who was not born stands, as a founder does (spec 4.2). */
private const val OXYGEN_MIN = 3f

internal fun placeHuman(s: SimState, c: Command.PlaceHuman, ctx: SimContext): CommandResult {
    if (c.tile !in 0 until s.world.tiles) return refused(Refusal.OUT_OF_MAP)
    if (c.ageYears !in 0f..GodRates.OLDEST_PLACED) return refused(Refusal.VALUE_OUT_OF_RANGE)
    if (isWater(s, c.tile)) return refused(Refusal.ON_WATER)
    if (!PopulationCap.tryReserve(s, 1)) return refused(Refusal.HUMAN_LIMIT)

    val age = if (c.perpetual) GodRates.PERPETUAL_AGE else c.ageYears
    val drawn = randomGenes(ctx.rng(Stream.GOD))
    val tolerance = drawn.tolerance.copyOf()
    tolerance[Tol.OXYGEN_MIN.ordinal] = OXYGEN_MIN
    val genes = Genes(drawn.traits, drawn.looks, drawn.maxAgeYears, tolerance)
    val id = createHuman(s, c.tile, c.sex, s.tick - days(age), genes, -1, -1, ctx)
    if (c.perpetual) setPerpetual(s, id, true, ctx)
    return CommandResult.Ok(id)
}

internal fun editHuman(s: SimState, id: Int, patch: HumanPatch): CommandResult {
    val h = s.humans
    val slot = h.slotOf(id)
    if (slot < 0) return refused(Refusal.NOT_FOUND)

    val tolerance = h.tolerance.copyOfRange(slot * TOLERANCES, (slot + 1) * TOLERANCES)
    for (which in Tol.entries) patch.tolerance[which]?.let { tolerance[which.ordinal] = it }
    val maxAge = patch.maxAgeYears ?: h.maxAgeYears[slot]
    val age = patch.ageYears ?: ((s.tick - h.bornTick[slot]).toFloat() / Limits.DAYS_PER_YEAR)
    val tile = patch.tile

    val inRange = patch.health.within(0f, FULL) &&
        patch.wound.within(0f, FULL) &&
        patch.needs.values.all { it in 0f..FULL } &&
        patch.traits.values.all { it in 0f..1f } &&
        patch.tolerance.values.all { it in 0f..10f } &&
        (patch.tolerance.isEmpty() || tolerance[Tol.WARMTH_MIN.ordinal] <= tolerance[Tol.WARMTH_MAX.ordinal]) &&
        patch.maxAgeYears.within(Limits.MAX_AGE_LOW, Limits.MAX_AGE_HIGH) &&
        patch.ageYears.within(0f, Limits.MAX_AGE_HIGH) &&
        // Only a change of one of the two is held to this: a Perpetual may be older already
        ((patch.ageYears == null && patch.maxAgeYears == null) || age < maxAge) &&
        (tile == null || tile in 0 until s.world.tiles)
    if (!inRange) return refused(Refusal.VALUE_OUT_OF_RANGE)
    if (tile != null && isWater(s, tile)) return refused(Refusal.ON_WATER)
    val name = patch.name?.trim()
    if (name != null && name.isEmpty()) return refused(Refusal.NAME_EMPTY)

    name?.let { h.name[slot] = free(s, slot, it) }
    tile?.let {
        h.tile[slot] = it
        h.purpose[slot] = -1
    }
    patch.health?.let {
        // Health that the player takes is the player's doing, should it end the life
        if (it < h.health[slot]) h.hurt(slot, DeathCause.GOD, h.health[slot] - it)
        h.health[slot] = it
    }
    for (need in Need.entries) patch.needs[need]?.let { h.needs[slot * NEEDS + need.ordinal] = it }
    for (trait in Trait.entries) patch.traits[trait]?.let { h.traits[slot * TRAITS + trait.ordinal] = it }
    tolerance.copyInto(h.tolerance, slot * TOLERANCES)
    patch.maxAgeYears?.let { h.maxAgeYears[slot] = it }
    patch.ageYears?.let { h.bornTick[slot] = s.tick - days(it) }
    patch.wound?.let { h.wound[slot] = it }
    return CommandResult.Ok()
}

internal fun grantNode(s: SimState, c: Command.GrantNode, ctx: SimContext, parts: GodParts): CommandResult {
    val slot = s.humans.slotOf(c.human)
    if (slot < 0) return refused(Refusal.NOT_FOUND)
    if (c.node !in s.tree.nodes.indices) return refused(Refusal.UNKNOWN_NODE)
    if (knows(s, slot, c.node)) return refused(Refusal.ALREADY_KNOWN)
    parts.grant(s, c.human, c.node, ctx)
    return CommandResult.Ok()
}

internal fun forgetNode(s: SimState, c: Command.ForgetNode, parts: GodParts): CommandResult {
    val slot = s.humans.slotOf(c.human)
    if (slot < 0) return refused(Refusal.NOT_FOUND)
    if (c.node !in s.tree.nodes.indices) return refused(Refusal.UNKNOWN_NODE)
    if (!knows(s, slot, c.node)) return refused(Refusal.NOT_KNOWN)
    parts.forget(s, c.human, c.node)
    return CommandResult.Ok()
}

internal fun editMemory(s: SimState, c: Command.EditMemory): CommandResult {
    // The minds also hold those who died since memories were last worked out
    if (s.humans.slotOf(c.human) < 0) return refused(Refusal.NOT_FOUND)
    val memories = s.minds[c.human]?.memories
    if (memories == null || c.index !in memories.indices) return refused(Refusal.NOT_FOUND)
    memories.removeAt(c.index)
    return CommandResult.Ok()
}

internal fun heal(s: SimState, id: Int): CommandResult {
    val h = s.humans
    val slot = h.slotOf(id)
    if (slot < 0) return refused(Refusal.NOT_FOUND)
    h.health[slot] = FULL
    h.needs.fill(0f, slot * NEEDS, (slot + 1) * NEEDS)
    h.infection[slot] = -1
    h.infectionDays[slot] = 0
    h.treated[slot] = 0f
    h.wound[slot] = 0f
    // What was healed must not name the cause of a later death
    h.harm.fill(0f, slot * DeathCause.entries.size, (slot + 1) * DeathCause.entries.size)
    return CommandResult.Ok()
}

internal fun killPerson(s: SimState, id: Int, ctx: SimContext): CommandResult {
    if (s.humans.slotOf(id) < 0) return refused(Refusal.NOT_FOUND)
    kill(s, id, DeathCause.GOD, ctx)
    return CommandResult.Ok()
}

internal fun changeSoul(s: SimState, c: Command.SetPerpetual, ctx: SimContext): CommandResult {
    val slot = s.humans.slotOf(c.id)
    if (slot < 0) return refused(Refusal.NOT_FOUND)
    if ((s.humans.soul[slot] >= 0) == c.value) return refused(Refusal.ALREADY_SET)
    setPerpetual(s, c.id, c.value, ctx)
    return CommandResult.Ok()
}

/** A waiting soul goes, and with it what only it held (spec 7.5). */
internal fun removeSoul(s: SimState, soul: Int): CommandResult {
    if (s.souls.none { it.id == soul }) return refused(Refusal.NOT_FOUND)
    if (soul !in s.soulQueue) return refused(Refusal.SOUL_NOT_WAITING)
    s.soulQueue.remove(soul)
    s.souls.removeAll { it.id == soul }
    return CommandResult.Ok()
}

internal fun isWater(s: SimState, t: TileIndex): Boolean = s.world.water[t] != 0.toByte()

private fun days(years: Float): Int = (years * Limits.DAYS_PER_YEAR).toInt()

private fun Float?.within(least: Float, most: Float): Boolean = this == null || this in least..most

private fun knows(s: SimState, slot: Int, node: Int): Boolean =
    s.humans.known[slot * 6 + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

/** [name], with that of a living parent or a number if another living person has it (spec 4.1). */
private fun free(s: SimState, slot: Int, name: String): String {
    val h = s.humans
    val parent = intArrayOf(h.mother[slot], h.father[slot]).firstOrNull { h.slotOf(it) >= 0 }
    return freeName(name, { asked -> (0 until h.count).any { it != slot && h.name[it] == asked } }, parent?.let { h.name[h.slotOf(it)] })
}
