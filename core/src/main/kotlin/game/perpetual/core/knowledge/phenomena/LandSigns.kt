package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates
import game.perpetual.core.world.effective
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.materialAt

/**
 * What sky, land, water, plants and animals show without anyone's work (spec 5.3).
 *
 * Fire, flood, wind and cold are looked at everywhere every day. The rest of the land changes slowly: each block has its turn every
 * 10 days, and then rolls for all of these days at once.
 */
internal class LandSigns(private val signs: DaySigns) {
    private var warmth = FloatArray(0)
    private val saltBody = BooleanArray(IDS)
    private val fish = BooleanArray(IDS)

    /** For each animal species a bit for each phenomenon that one of them could show. */
    private val shows = LongArray(IDS)

    /** The ids of the plants that count as edible, as wood, and of all. */
    private val edible = Plants()
    private val woody = Plants()
    private val every = Plants()

    fun look(s: SimState, ctx: SimContext, rng: Rng) {
        prepare(s)
        sky(s, ctx, rng)
        everyBlock(s, ctx, rng)
        val blocks = signs.across * signs.across
        var block = s.tick % PhenomenaRates.LAND_EVERY
        while (block < blocks) {
            overLand(s, block, ctx, rng)
            block += PhenomenaRates.LAND_EVERY
        }
        animals(s, ctx)
    }

    private fun prepare(s: SimState) {
        val side = s.world.side
        if (warmth.size != side) warmth = FloatArray(side)
        for (y in 0 until side) warmth[y] = effectiveWarmth(s, y * side)
        saltBody.fill(false)
        for (i in s.world.bodies.indices) saltBody[s.world.bodies[i].id] = s.world.bodies[i].salt >= WorldRates.SALT_WATER
        edible.count = 0
        woody.count = 0
        every.count = 0
        for (i in s.plantSpecies.indices) {
            val species = s.plantSpecies[i]
            every.add(species.id)
            if (species.edible >= WorldRates.EDIBLE_VALUE) edible.add(species.id)
            if (species.woody >= WorldRates.WOOD_VALUE) woody.add(species.id)
        }
        for (i in s.animalSpecies.indices) {
            val species = s.animalSpecies[i]
            fish[species.id] = species.habitat == Habitat.WATER
            shows[species.id] = (if (species.flies) BIRD else 0L) or (if (fish[species.id]) FISH else TRACKS)
        }
    }

    private fun sky(s: SimState, ctx: SimContext, rng: Rng) {
        val world = s.world
        val clear = world.air.rain < PhenomenaRates.NIGHT_SKY_RAIN && rng.chance(PhenomenaRates.NIGHT_SKY_CHANCE)
        if (clear) signs.raiseEverywhere(ctx, Phenomenon.NIGHT_SKY)
        if (world.droughtDaysLeft > 0) signs.raiseEverywhere(ctx, Phenomenon.DROUGHT)
        if (world.air.poison - world.airBase.poison >= PhenomenaRates.POLLUTED_AIR) signs.raiseEverywhere(ctx, Phenomenon.POLLUTION)
    }

    private fun everyBlock(s: SimState, ctx: SimContext, rng: Rng) {
        val world = s.world
        val fires = world.fireDays
        val floods = world.floodDays
        for (t in 0 until world.tiles) {
            if (fires[t].toInt() or floods[t].toInt() == 0 || world.water[t] != NONE) continue
            val block = signs.blockOf(t)
            if (fires[t] != NONE) fire(s, block, t, ctx, rng)
            if (floods[t] != NONE) signs.raise(ctx, block, t, Phenomenon.FLOOD)
        }
        for (block in 0 until signs.across * signs.across) {
            val first = signs.firstTile(block)
            var coldest = first
            for (y in first / world.side until endOf(first / world.side, world.side)) {
                if (warmth[y] < warmth[coldest / world.side]) coldest = y * world.side + first % world.side
            }
            val least = warmth[coldest / world.side]
            if (least - PhenomenaRates.NIGHT_COOLING < PhenomenaRates.COLD_NIGHT) signs.raise(ctx, block, coldest, Phenomenon.COLD_NIGHT)
            val wind = world.windy && signs.isNew(block, Phenomenon.WIND_PUSH)
            val ice = least < PhenomenaRates.FREEZING && signs.isNew(block, Phenomenon.ICE_FORMED)
            if (wind || ice) onWater(s, block, first, ctx)
        }
    }

    /** What wind and frost do to the water of a block. */
    private fun onWater(s: SimState, block: Int, first: TileIndex, ctx: SimContext) {
        val side = s.world.side
        for (y in first / side until endOf(first / side, side)) {
            for (t in y * side + first % side until y * side + endOf(first % side, side)) {
                if (s.world.water[t] == NONE) continue
                if (s.world.windy) signs.raise(ctx, block, t, Phenomenon.WIND_PUSH)
                if (warmth[y] < PhenomenaRates.FREEZING) signs.raise(ctx, block, t, Phenomenon.ICE_FORMED)
                break
            }
        }
    }

    /** Where the block that begins at [start], in either direction, ends. */
    private fun endOf(start: Int, side: Int): Int = minOf(side, start + Limits.BLOCK)

    /** `fireDays` is already 0 on a fire's last day, and a fire that was lit today has not burnt anything yet. */
    private fun fire(s: SimState, block: Int, t: TileIndex, ctx: SimContext, rng: Rng) {
        if (s.world.windy) signs.raise(ctx, block, t, Phenomenon.WIND_FIRE)
        if (s.supply[t] and CLAY != 0) signs.raise(ctx, block, t, Phenomenon.CLAY_HARDENED)
        if (s.world.carrion[t] != NONE || edible.on(s, t) >= PhenomenaRates.COOKED_BIOMASS) {
            signs.raise(ctx, block, t, Phenomenon.COOKED_BY_FIRE)
        }
        if (signs.isNew(block, Phenomenon.FLASH_BURN) &&
            rng.chance(PhenomenaRates.FLASH_CHANCE) &&
            isRichNear(s, t, Deposit.SALTPETRE)
        ) {
            signs.raise(ctx, block, t, Phenomenon.FLASH_BURN)
        }
    }

    private fun overLand(s: SimState, block: Int, ctx: SimContext, rng: Rng) {
        val world = s.world
        val side = world.side
        val first = signs.firstTile(block)
        var tiles = 0
        var fields = 0
        for (y in first / side until endOf(first / side, side)) {
            for (x in first % side until endOf(first % side, side)) {
                val t = y * side + x
                tiles++
                if (world.water[t] != NONE) {
                    water(s, block, t, ctx, rng)
                    continue
                }
                ground(s, block, t, ctx)
                plants(s, block, t, warmth[y] >= PhenomenaRates.WARM, ctx, rng)
                if (world.siteType[t].toInt() == SiteType.FIELD.ordinal) {
                    fields++
                    if (world.fatigue[t] >= PhenomenaRates.TIRED_FATIGUE) signs.raise(ctx, block, t, Phenomenon.SOIL_TIRED)
                }
            }
        }
        if (fields > PhenomenaRates.PEST_FIELDS * tiles && rng.chance(PEST)) pests(s, block, first, ctx)
    }

    /** Half of what was tended in the block is lost, and with it half of its harvest. */
    private fun pests(s: SimState, block: Int, first: TileIndex, ctx: SimContext) {
        val world = s.world
        signs.raise(ctx, block, first, Phenomenon.PEST_SWARM)
        for (y in first / world.side until endOf(first / world.side, world.side)) {
            for (x in first % world.side until endOf(first % world.side, world.side)) {
                val t = y * world.side + x
                world.tended[t] = (world.tended[t] / 2).toShort()
            }
        }
    }

    private fun water(s: SimState, block: Int, t: TileIndex, ctx: SimContext, rng: Rng) {
        if (s.supply[t] and RIVER != 0) signs.raise(ctx, block, t, Phenomenon.FLOWING_WATER)
        if (signs.isNew(block, Phenomenon.FLOATING_LOG) && rng.chance(FLOATING)) {
            val wood = anyNear(s.world.side, t, 1) {
                s.world.water[it] == NONE && woody.on(s, it) >= PhenomenaRates.FLOATING_BIOMASS
            }
            if (wood) signs.raise(ctx, block, t, Phenomenon.FLOATING_LOG)
        }
    }

    private fun ground(s: SimState, block: Int, t: TileIndex, ctx: SimContext) {
        val world = s.world
        val material = materialAt(s, t)
        val clay = s.supply[t] and CLAY != 0
        val moisture = world.moisture[t]
        if (moisture < PhenomenaRates.DROUGHT_MOISTURE) signs.raise(ctx, block, t, Phenomenon.DROUGHT)
        if (signs.isNew(block, Phenomenon.COLORED_EARTH) &&
            (clay || isColoured(s, material, t))
        ) {
            signs.raise(ctx, block, t, Phenomenon.COLORED_EARTH)
        }
        if (clay && moisture < PhenomenaRates.CLAY_DRY_MOISTURE) signs.raise(ctx, block, t, Phenomenon.CLAY_HARDENED)
        if (effective(s, material, Deposit.OIL, t) >= PhenomenaRates.RICH) signs.raise(ctx, block, t, Phenomenon.OIL_SEEP)
        if (world.taint[t] >= PhenomenaRates.POLLUTED_TAINT) signs.raise(ctx, block, t, Phenomenon.POLLUTION)
        if (moisture < PhenomenaRates.SALT_MOISTURE && signs.isNew(block, Phenomenon.SALT_CRUST)) {
            if (anyNear(world.side, t, 1) { saltBody[world.water[it].toInt() and 0xFF] }) {
                signs.raise(ctx, block, t, Phenomenon.SALT_CRUST)
            }
        }
    }

    private fun isColoured(s: SimState, material: Material, t: TileIndex): Boolean =
        effective(s, material, Deposit.COPPER, t) >= PhenomenaRates.COLOURED_RICHNESS ||
            effective(s, material, Deposit.IRON, t) >= PhenomenaRates.COLOURED_RICHNESS

    private fun plants(s: SimState, block: Int, t: TileIndex, warm: Boolean, ctx: SimContext, rng: Rng) {
        if (warm && !signs.hasAll(block, FROM_FOOD)) {
            val food = edible.on(s, t)
            val dries = s.world.moisture[t] < PhenomenaRates.DRIED_MOISTURE &&
                (food >= PhenomenaRates.DRIED_BIOMASS || s.world.carrion[t] != NONE)
            if (dries) roll(block, t, Phenomenon.DRIED_FOOD, DRIED, ctx, rng)
            if (food >= PhenomenaRates.FERMENTED_BIOMASS) roll(block, t, Phenomenon.FERMENTED_FOOD, FERMENTED, ctx, rng)
        }
        if (!signs.hasAll(block, FROM_WOOD)) {
            val wood = woody.on(s, t)
            if (wood >= PhenomenaRates.BENT_BIOMASS) roll(block, t, Phenomenon.BENT_BRANCH, BENT, ctx, rng)
            if (wood >= PhenomenaRates.ROLLING_BIOMASS) roll(block, t, Phenomenon.ROLLING_LOG, ROLLING, ctx, rng)
        }
    }

    private fun roll(block: Int, t: TileIndex, p: Phenomenon, chance: Float, ctx: SimContext, rng: Rng) {
        if (signs.isNew(block, p) && rng.chance(chance)) signs.raise(ctx, block, t, p)
    }

    private fun animals(s: SimState, ctx: SimContext) {
        val animals = s.animals
        val world = s.world
        for (slot in 0 until animals.count) {
            val species = animals.species[slot].toInt() and 0xFF
            val tame = animals.owner[slot] >= 0
            val t = animals.tile[slot]
            val block = signs.blockOf(t)
            if (signs.hasAll(block, if (tame) shows[species] or RICH else shows[species]) || animals.health[slot] <= 0f) continue
            if (shows[species] and BIRD != 0L) signs.raise(ctx, block, t, Phenomenon.BIRD_FLIGHT)
            val inWater = world.water[t] != NONE
            if (inWater && fish[species]) signs.raise(ctx, block, t, Phenomenon.FISH_SEEN)
            if (inWater || fish[species]) continue
            if (world.moisture[t] >= PhenomenaRates.TRACKS_MOISTURE) signs.raise(ctx, block, t, Phenomenon.ANIMAL_TRACKS)
            if (tame && every.on(s, t) >= PhenomenaRates.RICH_BIOMASS) signs.raise(ctx, block, t, Phenomenon.RICH_GROWTH)
        }
    }

    /** Some of the plant species. */
    private class Plants {
        private val ids = IntArray(Limits.MAX_PLANT_SPECIES)
        var count = 0

        fun add(id: Int) {
            ids[count++] = id
        }

        /** Their biomass on a tile. */
        fun on(s: SimState, t: TileIndex): Int {
            val first = t * Limits.MAX_PLANT_SPECIES
            var sum = 0
            for (i in 0 until count) sum += s.plants[first + ids[i]]
            return sum
        }
    }

    private companion object {
        const val NONE: Byte = 0

        /** Water bodies and species have ids below this. */
        const val IDS = 256
        val CLAY = 1 shl ResourceTag.CLAY.ordinal
        val RIVER = 1 shl ResourceTag.RIVER.ordinal

        fun bit(p: Phenomenon): Long = 1L shl p.ordinal
        val BIRD = bit(Phenomenon.BIRD_FLIGHT)
        val FISH = bit(Phenomenon.FISH_SEEN)
        val TRACKS = bit(Phenomenon.ANIMAL_TRACKS)
        val RICH = bit(Phenomenon.RICH_GROWTH)
        val FROM_FOOD = bit(Phenomenon.DRIED_FOOD) or bit(Phenomenon.FERMENTED_FOOD)
        val FROM_WOOD = bit(Phenomenon.BENT_BRANCH) or bit(Phenomenon.ROLLING_LOG)

        // The chance of a sign on at least one of the days between two looks
        val DRIED = overDays(PhenomenaRates.DRIED_CHANCE)
        val BENT = overDays(PhenomenaRates.BENT_CHANCE)
        val FLOATING = overDays(PhenomenaRates.FLOATING_CHANCE)
        val ROLLING = overDays(PhenomenaRates.ROLLING_TREES_CHANCE)
        val FERMENTED = overDays(PhenomenaRates.FERMENTED_CHANCE)
        val PEST = overDays(PhenomenaRates.PEST_CHANCE)

        fun overDays(chance: Float): Float {
            var never = 1.0
            repeat(PhenomenaRates.LAND_EVERY) { never *= 1.0 - chance }
            return (1.0 - never).toFloat()
        }
    }
}

/** Whether land on or beside [t] holds enough of the deposit to show. */
internal fun isRichNear(s: SimState, t: TileIndex, deposit: Deposit): Boolean = anyNear(s.world.side, t, 1) {
    s.world.water[it].toInt() == 0 &&
        effective(s, materialAt(s, it), deposit, it) >= PhenomenaRates.RICH
}

/** Whether any tile within [range] of [centre], itself included, passes the [test]. */
internal inline fun anyNear(side: Int, centre: TileIndex, range: Int, test: (TileIndex) -> Boolean): Boolean {
    val x = centre % side
    val y = centre / side
    for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
        for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) if (test(ny * side + nx)) return true
    }
    return false
}
