package game.perpetual.core.nature

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.growthFactor
import game.perpetual.core.world.poisonAt

/** One day of plants (spec 3.3). The arrays are scratch space. */
internal class PlantGrowth {
    /** `region column * 24 + species` for the present row: stress of warmth and oxygen, and the poison that is borne. */
    private var climate = FloatArray(0)
    private var bearable = FloatArray(0)
    private val found = BooleanArray(Limits.MAX_PLANT_SPECIES)

    fun update(state: SimState, ctx: SimContext, rng: Rng) {
        val side = state.world.side
        val across = regionsAcross(side)
        if (climate.size != across * SPECIES) {
            climate = FloatArray(across * SPECIES)
            bearable = FloatArray(across * SPECIES)
        }
        var y = state.tick % NatureRates.PLANTS_EVERY
        while (y < side) {
            lookAtRow(state, y, across)
            for (x in 0 until side) grow(state, ctx, rng, y * side + x, x / NatureRates.REGION * SPECIES)
            y += NatureRates.PLANTS_EVERY
        }
        adapt(state, across)
        if (state.tick % NatureRates.COUNT_PLANTS_EVERY == 0) count(state, ctx)
    }

    private fun lookAtRow(state: SimState, y: Int, across: Int) {
        val warmth = effectiveWarmth(state, y * state.world.side)
        val oxygen = state.world.air.oxygen
        val firstRegion = y / NatureRates.REGION * across
        for (rx in 0 until across) {
            for (i in state.plantSpecies.indices) {
                val species = state.plantSpecies[i]
                val shift = ((firstRegion + rx) * SPECIES + species.id) * 2
                val at = rx * SPECIES + species.id
                climate[at] = stress(species.tolerance, 0, warmth, oxygen, 0f, warmthShift = state.plantShift[shift])
                bearable[at] = species.tolerance[POISON_MAX] + state.plantShift[shift + 1]
            }
        }
    }

    /** Ten days of the plants on one tile. [region] is where its region begins in [climate]. */
    private fun grow(state: SimState, ctx: SimContext, rng: Rng, t: TileIndex, region: Int) {
        val plants = state.plants
        val first = t * SPECIES
        val kinds = state.plantSpecies
        var total = 0
        for (i in kinds.indices) total += plants[first + kinds[i].id]
        if (total == 0) return

        val ground = growthFactor(state, t)
        val poison = poisonFor(state, t)
        val salt = saltOf(state, t)
        for (i in kinds.indices) {
            val species = kinds[i]
            val at = first + species.id
            val biomass = plants[at].toInt()
            if (biomass == 0) continue
            var growth = 0f
            val stress = climate[region + species.id] +
                maxOf(0f, poison - bearable[region + species.id]) +
                maxOf(0f, salt - species.tolerance[SALT_MAX])
            if (stress < NatureRates.PLANT_STRESS && suits(state, species.habitat, t)) {
                growth = ground * (1 - stress / NatureRates.PLANT_STRESS)
                if (species.id == NatureRates.DRY_SCRUB) growth *= scrubGain(state, t)
            }
            val room = 100 * growth
            val change = if (room > total) {
                species.growth * growth * biomass * (1 - total / room)
            } else {
                -NatureRates.CROWDED_LOSS * biomass
            }
            plants[at] = minOf(100, byChance(rng, biomass + change)).toByte()
            if (biomass >= NatureRates.SEEDING_BIOMASS && rng.chance(NatureRates.SEEDING_CHANCE)) seed(state, ctx, rng, t, species)
        }
    }

    /** How much better dry scrub does than [growthFactor] says, because it needs less water. */
    private fun scrubGain(state: SimState, t: TileIndex): Float {
        val moisture = state.world.moisture[t]
        if (moisture <= 0 || !isLand(state, t)) return 1f
        return minOf(1f, moisture / NatureRates.SCRUB_WET) / minOf(1f, moisture / WorldRates.GROWTH_WET)
    }

    /** Puts a seedling on one of the tiles around [from] where this species can grow and does not yet. */
    private fun seed(state: SimState, ctx: SimContext, rng: Rng, from: TileIndex, species: PlantSpecies) {
        val side = state.world.side
        var free = 0
        forSquare(side, from, 1) { if (canTakeRoot(state, species, it)) free++ }
        if (free == 0) return
        var left = rng.int(free)
        forSquare(side, from, 1) { t ->
            if (canTakeRoot(state, species, t) && left-- == 0) {
                state.plants[t * SPECIES + species.id] = NatureRates.SEEDLING.toByte()
                if (species.edible >= WorldRates.EDIBLE_VALUE) ctx.signs.raise(t, Phenomenon.SEED_SPROUTING.ordinal)
                return
            }
        }
    }

    private fun canTakeRoot(state: SimState, species: PlantSpecies, t: TileIndex): Boolean =
        state.plants[t * SPECIES + species.id] == NOTHING && isFertile(state, t) && suits(state, species.habitat, t)

    /** The regions of this day: plants under stress that live there move slowly towards what they live in. */
    private fun adapt(state: SimState, across: Int) {
        val side = state.world.side
        var region = state.tick % NatureRates.ADAPT_EVERY
        while (region < across * across) {
            val left = region % across * NatureRates.REGION
            val top = region / across * NatureRates.REGION
            val right = minOf(side, left + NatureRates.REGION)
            val bottom = minOf(side, top + NatureRates.REGION)
            val warmth = effectiveWarmth(state, (top + bottom) / 2 * side)
            for (i in state.plantSpecies.indices) adapt(state, state.plantSpecies[i], region, warmth, left, top, right, bottom)
            region += NatureRates.ADAPT_EVERY
        }
    }

    private fun adapt(state: SimState, species: PlantSpecies, region: Int, warmth: Float, left: Int, top: Int, right: Int, bottom: Int) {
        val side = state.world.side
        var living = 0
        var poison = 0f
        for (y in top until bottom) {
            for (x in left until right) {
                val t = y * side + x
                if (state.plants[t * SPECIES + species.id] == NOTHING) continue
                living++
                poison += poisonFor(state, t)
            }
        }
        if (living == 0) return
        val at = (region * SPECIES + species.id) * 2
        val shift = state.plantShift
        val step = NatureRates.ADAPT_PER_YEAR * NatureRates.ADAPT_EVERY / Limits.DAYS_PER_YEAR
        val most = NatureRates.MAX_SHIFT
        if (warmth < species.tolerance[WARMTH_MIN] + shift[at]) shift[at] = maxOf(-most, shift[at] - step)
        if (warmth > species.tolerance[WARMTH_MAX] + shift[at]) shift[at] = minOf(most, shift[at] + step)
        if (poison / living > species.tolerance[POISON_MAX] + shift[at + 1]) shift[at + 1] = minOf(most, shift[at + 1] + step)
    }

    /** Notes which species live, and tells of those that lived at the last count and are gone. */
    private fun count(state: SimState, ctx: SimContext) {
        found.fill(false)
        var missing = state.plantSpecies.size
        var first = 0
        while (first < state.plants.size && missing > 0) {
            for (i in state.plantSpecies.indices) {
                val id = state.plantSpecies[i].id
                if (state.plants[first + id] != NOTHING && !found[id]) {
                    found[id] = true
                    missing--
                }
            }
            first += SPECIES
        }
        for (i in state.plantSpecies.indices) {
            val species = state.plantSpecies[i]
            if (species.alive && !found[species.id]) {
                ctx.events += SimEvent(state.tick, EventKind.EXTINCTION, other = species.id, tag = species.name, keep = true)
            }
            species.alive = found[species.id]
        }
    }

    private companion object {
        const val SPECIES = Limits.MAX_PLANT_SPECIES
        const val NOTHING: Byte = 0

        fun regionsAcross(side: Int): Int = (side + NatureRates.REGION - 1) / NatureRates.REGION
    }
}

/** Poison that a plant or animal on this tile lives in (spec 3.1), with that of the water it is in (spec 2.3). */
internal fun poisonFor(s: SimState, t: TileIndex): Float {
    val poison = maxOf(poisonAt(s, t), s.world.air.poison)
    return if (isLand(s, t)) poison else maxOf(poison, s.world.body(s.world.water[t].toInt() and 0xFF)?.poison ?: 0f)
}

/** Salt of the water, and 0 on land: it matters only to what lives in the water (spec 3.1). */
internal fun saltOf(s: SimState, t: TileIndex): Float = if (isLand(s, t)) {
    0f
} else {
    s.world.body(s.world.water[t].toInt() and 0xFF)?.salt
        ?: 0f
}

/** Whether the ground, or the water, feeds plants at all. */
internal fun isFertile(s: SimState, t: TileIndex): Boolean = if (isLand(s, t)) {
    s.world.materials[s.world.material[t].toInt() and 0xFF].fertility > 0
} else {
    (s.world.body(s.world.water[t].toInt() and 0xFF)?.nourishment ?: 0f) > 0
}
