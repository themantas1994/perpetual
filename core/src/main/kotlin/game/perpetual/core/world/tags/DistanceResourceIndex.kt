package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind

/**
 * For each of the 32 tags the Chebyshev distance from every tile to the nearest tile that supplies it (spec 2.13).
 *
 * The distances depend on [SimState.supply] alone. Only the tags whose supply has changed are worked out again.
 */
class DistanceResourceIndex : ResourceIndex {
    private var side = 0

    /** `tag * tiles + tile`. */
    private var distances = ByteArray(0)

    /** The supply that [distances] were worked out from. */
    private var built = IntArray(0)

    /** A bit per tag that some tile supplies. */
    private var present = 0

    /** A map with a border of one tile, for the two passes of a distance transform. */
    private var grid = IntArray(0)

    /** By reach and tile: what [mask] said since the distances last changed, [UNKNOWN] where it was not asked. */
    private val masks = Array(REACHES) { IntArray(0) }
    private val maskReach = IntArray(REACHES) { -1 }
    private var nextMask = 0

    private var marked = BooleanArray(0)
    private var blockAnimals = IntArray(0)
    private val bodyTags = IntArray(IDS)
    private val fishBody = BooleanArray(IDS)

    override fun rebuild(state: SimState) {
        val fresh = resize(state.world.side)
        supply(state, null)
        spread(state, fresh)
    }

    /** Looks again at the supply within 10 tiles of [tiles]. The distances are right over the whole map afterwards. */
    override fun rebuildNear(state: SimState, tiles: IntArray) {
        val world = state.world
        val side = world.side
        val fresh = resize(side)
        marked.fill(false)
        val reach = WorldRates.REPAINT_REACH
        for (t in tiles) {
            for (y in maxOf(0, t / side - reach)..minOf(side - 1, t / side + reach)) {
                marked.fill(true, y * side + maxOf(0, t % side - reach), y * side + minOf(side - 1, t % side + reach) + 1)
            }
        }
        supply(state, marked)
        spread(state, fresh)
    }

    override fun distance(tag: ResourceTag, tile: TileIndex): Int = distances[tag.ordinal * side * side + tile].toInt() and 0xFF

    /** A tag that nothing supplies is in no mask, however far the reach, although its [distance] is 255. */
    override fun mask(tile: TileIndex, reach: Int): Int {
        val kept = masksOf(reach)
        val known = kept[tile]
        return if (known != UNKNOWN) known else look(tile, reach).also { kept[tile] = it }
    }

    /** The answers for this [reach]. People have one of five, so there is room for all. */
    private fun masksOf(reach: Int): IntArray {
        for (i in 0 until REACHES) if (maskReach[i] == reach) return masks[i]
        val i = nextMask++ % REACHES
        maskReach[i] = reach
        if (masks[i].size != side * side) masks[i] = IntArray(side * side)
        masks[i].fill(UNKNOWN)
        return masks[i]
    }

    private fun look(tile: TileIndex, reach: Int): Int {
        val tiles = side * side
        var mask = 0
        for (tag in 0 until TAGS) {
            if (present and (1 shl tag) != 0 && distances[tag * tiles + tile].toInt() and 0xFF <= reach) mask = mask or (1 shl tag)
        }
        return mask
    }

    override fun restore(state: SimState) {
        resize(state.world.side)
        spread(state, true)
    }

    /** Makes room for a map of this size. True if there are no distances for it yet. */
    private fun resize(side: Int): Boolean {
        if (side == this.side) return false
        this.side = side
        distances = ByteArray(TAGS * side * side)
        built = IntArray(side * side)
        grid = IntArray((side + 2) * (side + 2))
        marked = BooleanArray(side * side)
        val blocks = (side + Limits.BLOCK - 1) / Limits.BLOCK
        blockAnimals = IntArray(blocks * blocks)
        return true
    }

    /** Writes [SimState.supply] for the tiles [only] marks, or for all of them. */
    private fun supply(state: SimState, only: BooleanArray?) {
        val world = state.world
        lookAtBodies(state)
        lookAtAnimals(state)
        val kinds = state.plantSpecies.size
        val columns = IntArray(kinds) { state.plantSpecies[it].id }
        val plantTags = IntArray(kinds) { i ->
            val species = state.plantSpecies[i]
            var tags = 0
            if (species.woody >= WorldRates.WOOD_VALUE) tags = tags or bit(ResourceTag.WOOD)
            if (species.fibre >= WorldRates.FIBRE_VALUE) tags = tags or bit(ResourceTag.FIBRE)
            if (species.edible >= WorldRates.EDIBLE_VALUE) tags = tags or bit(ResourceTag.EDIBLE)
            if (species.sap >= WorldRates.SAP_VALUE) tags = tags or bit(ResourceTag.SAP)
            tags
        }
        val materialTags = IntArray(world.materials.size) { groundTags(world.materials[it]) }
        val oreTags = IntArray(world.materials.size) { oreTags(world.materials[it], 1f) }
        val burns = world.air.oxygen >= Limits.FIRE_OXYGEN
        val across = (side + Limits.BLOCK - 1) / Limits.BLOCK

        for (t in 0 until world.tiles) {
            if (only != null && !only[t]) continue
            var tags = blockAnimals[t / side / Limits.BLOCK * across + t % side / Limits.BLOCK]
            val first = t * Limits.MAX_PLANT_SPECIES
            for (i in 0 until kinds) {
                if (plantTags[i] != 0 && state.plants[first + columns[i]] >= WorldRates.TAG_BIOMASS) tags = tags or plantTags[i]
            }
            val site = world.siteType[t].toInt()
            if (site == SiteType.POWER_WORKS.ordinal && world.powered[t] > 0) tags = tags or bit(ResourceTag.POWER)
            val water = world.water[t].toInt() and 0xFF
            if (water != 0) {
                tags = tags or bodyTags[water]
            } else {
                val id = world.material[t].toInt() and 0xFF
                val material = world.materials[id]
                tags = tags or materialTags[id]
                tags = tags or if (world.mined[t] == NONE) oreTags[id] else oreTags(material, 1 - world.mined[t] / 100f)
                if (material.fertility >= WorldRates.SOIL_FERTILITY && poisonAt(state, t) <= WorldRates.SOIL_POISON) {
                    tags = tags or bit(ResourceTag.SOIL)
                }
                if (isClay(material) && besideWater(state, t)) tags = tags or bit(ResourceTag.CLAY)
                if (site == SiteType.WELL.ordinal && world.moisture[t] >= WorldRates.WELL_MOISTURE) {
                    tags = tags or bit(ResourceTag.FRESH_WATER)
                }
                if (burns) {
                    val fuel = fuelAt(state, t)
                    if (fuel >= WorldRates.BURNING_FUEL) tags = tags or bit(ResourceTag.FIRE)
                    if (fuel >= WorldRates.HOT_FUEL) tags = tags or bit(ResourceTag.HOT_FIRE)
                }
            }
            state.supply[t] = tags
        }

        for (i in state.settlements.indices) {
            val settlement = state.settlements[i]
            if (only == null || only[settlement.home]) {
                state.supply[settlement.home] = state.supply[settlement.home] or storeTags(settlement.stock, burns)
            }
        }
    }

    private fun lookAtBodies(state: SimState) {
        fishBody.fill(false)
        val fish = BooleanArray(IDS)
        for (i in state.animalSpecies.indices) fish[state.animalSpecies[i].id] = state.animalSpecies[i].habitat == Habitat.WATER
        val animals = state.animals
        for (slot in 0 until animals.count) {
            if (animals.health[slot] > 0 && fish[animals.species[slot].toInt() and 0xFF]) {
                fishBody[state.world.water[animals.tile[slot]].toInt() and 0xFF] = true
            }
        }

        val rain = state.world.air.rain
        for (body in state.world.bodies) {
            var tags = bit(ResourceTag.WATER)
            if (body.salt <= WorldRates.FRESH_SALT && body.poison <= WorldRates.FRESH_POISON) tags = tags or bit(ResourceTag.FRESH_WATER)
            if (body.salt >= WorldRates.SALT_WATER) tags = tags or bit(ResourceTag.SALT_WATER)
            if (body.kind == WaterKind.RIVER && rain >= WorldRates.RIVER_RAIN) tags = tags or bit(ResourceTag.RIVER)
            if (body.nourishment >= WorldRates.FISH_NOURISHMENT && body.acid <= WorldRates.FISH_ACID && fishBody[body.id]) {
                tags = tags or bit(ResourceTag.FISH_WATER)
            }
            bodyTags[body.id] = tags
        }
    }

    /** A land animal supplies its whole block. */
    private fun lookAtAnimals(state: SimState) {
        blockAnimals.fill(0)
        val kinds = IntArray(IDS)
        for (species in state.animalSpecies) {
            if (species.habitat == Habitat.WATER) continue
            var tags = bit(ResourceTag.ANIMAL)
            if (species.size >= WorldRates.BIG_SIZE) tags = tags or bit(ResourceTag.BIG_ANIMAL)
            kinds[species.id] = tags
        }
        val animals = state.animals
        val across = (side + Limits.BLOCK - 1) / Limits.BLOCK
        for (slot in 0 until animals.count) {
            var tags = kinds[animals.species[slot].toInt() and 0xFF]
            if (tags == 0 || animals.health[slot] <= 0) continue
            if (animals.temper[slot] <= WorldRates.TAME_TEMPER) tags = tags or bit(ResourceTag.TAME_ANIMAL)
            val t = animals.tile[slot]
            val block = t / side / Limits.BLOCK * across + t % side / Limits.BLOCK
            blockAnimals[block] = blockAnimals[block] or tags
        }
    }

    private fun groundTags(material: Material): Int {
        var tags = 0
        if (material.hardness >= WorldRates.STONE_HARDNESS) tags = tags or bit(ResourceTag.STONE)
        if (material.hardness >= WorldRates.SHARP_HARDNESS && material.edge >= WorldRates.SHARP_EDGE) {
            tags = tags or bit(ResourceTag.SHARP_STONE)
        }
        if (material.hardness <= WorldRates.SAND_HARDNESS && material.fertility <= WorldRates.SAND_FERTILITY) {
            tags = tags or bit(ResourceTag.SAND)
        }
        return tags
    }

    /** The minerals of a tile of which the share [left] has not been taken. */
    private fun oreTags(material: Material, left: Float): Int {
        var tags = 0
        for (i in ORES.indices) {
            val least = if (i == Deposit.URANIUM.ordinal) WorldRates.URANIUM_RICHNESS else WorldRates.ORE_RICHNESS
            if (material.deposits[i] * left >= least) tags = tags or bit(ORES[i])
        }
        return tags
    }

    private fun isClay(material: Material): Boolean = material.hardness in WorldRates.CLAY_HARDNESS_LOW..WorldRates.CLAY_HARDNESS_HIGH &&
        material.fertility in WorldRates.CLAY_FERTILITY_LOW..WorldRates.CLAY_FERTILITY_HIGH

    private fun besideWater(state: SimState, t: TileIndex): Boolean {
        for (y in maxOf(0, t / side - 1)..minOf(side - 1, t / side + 1)) {
            for (x in maxOf(0, t % side - 1)..minOf(side - 1, t % side + 1)) {
                if (state.world.water[y * side + x] != NONE) return true
            }
        }
        return false
    }

    /** What a settlement's store brings within reach of its home tile. */
    private fun storeTags(stock: FloatArray, burns: Boolean): Int {
        var tags = 0
        for (i in STORABLE.indices) {
            val (good, tag) = STORABLE[i]
            if (stock[good.ordinal] >= WorldRates.STORED) tags = tags or bit(tag)
        }
        val coalOrOil = tags and (bit(ResourceTag.COAL) or bit(ResourceTag.OIL)) != 0
        if (burns && (coalOrOil || tags and bit(ResourceTag.WOOD) != 0)) tags = tags or bit(ResourceTag.FIRE)
        if (burns && coalOrOil) tags = tags or bit(ResourceTag.HOT_FIRE)
        return tags
    }

    /** Works out the distances of every tag whose supply differs from what was [built] on, or of all of them. */
    private fun spread(state: SimState, all: Boolean) {
        var changed = if (all) -1 else 0
        var found = 0
        for (t in built.indices) {
            changed = changed or (built[t] xor state.supply[t])
            found = found or state.supply[t]
        }
        if (changed == 0) return
        maskReach.fill(-1)
        state.supply.copyInto(built)
        present = found
        val tiles = side * side
        for (tag in 0 until TAGS) {
            if (changed and (1 shl tag) == 0) continue
            if (found and (1 shl tag) == 0) distances.fill(FAR.toByte(), tag * tiles, (tag + 1) * tiles) else transform(tag)
        }
    }

    /** The two passes of a Chebyshev distance transform: each tile is one more than its nearest neighbour already passed. */
    private fun transform(tag: Int) {
        val wide = side + 2
        grid.fill(FAR)
        for (y in 0 until side) {
            for (x in 0 until side) if (built[y * side + x] and (1 shl tag) != 0) grid[(y + 1) * wide + x + 1] = 0
        }
        for (y in 1..side) {
            var i = y * wide + 1
            var left = FAR
            for (x in 1..side) {
                val above = minOf(grid[i - wide - 1], grid[i - wide], grid[i - wide + 1])
                left = minOf(grid[i], minOf(above, left) + 1)
                grid[i++] = left
            }
        }
        val first = tag * side * side
        for (y in side downTo 1) {
            var i = y * wide + side
            var right = FAR
            for (x in side downTo 1) {
                val below = minOf(grid[i + wide - 1], grid[i + wide], grid[i + wide + 1])
                right = minOf(grid[i], minOf(below, right) + 1)
                grid[i--] = right
                distances[first + (y - 1) * side + x - 1] = right.toByte()
            }
        }
    }

    private companion object {
        const val TAGS = 32
        const val FAR = 255
        const val IDS = 256
        const val REACHES = 5

        /** As good as never the true answer, which would be all tags at once. If it is, it is looked up again each time. */
        const val UNKNOWN = -1

        fun bit(tag: ResourceTag): Int = 1 shl tag.ordinal

        /** The tag of each [Deposit], by its ordinal. */
        val ORES = arrayOf(
            ResourceTag.COPPER,
            ResourceTag.TIN,
            ResourceTag.LEAD,
            ResourceTag.IRON,
            ResourceTag.PRECIOUS_METAL,
            ResourceTag.LODESTONE,
            ResourceTag.SULFUR,
            ResourceTag.SALTPETRE,
            ResourceTag.COAL,
            ResourceTag.OIL,
            ResourceTag.BAUXITE,
            ResourceTag.URANIUM,
        )

        /** The goods that count as within reach when they are in store. */
        val STORABLE = listOf(
            Good.WOOD to ResourceTag.WOOD,
            Good.STONE to ResourceTag.STONE,
            Good.FIBRE to ResourceTag.FIBRE,
            Good.CLAY to ResourceTag.CLAY,
            Good.SAND to ResourceTag.SAND,
            Good.COPPER to ResourceTag.COPPER,
            Good.TIN to ResourceTag.TIN,
            Good.LEAD to ResourceTag.LEAD,
            Good.IRON to ResourceTag.IRON,
            Good.PRECIOUS_METAL to ResourceTag.PRECIOUS_METAL,
            Good.LODESTONE to ResourceTag.LODESTONE,
            Good.SULFUR to ResourceTag.SULFUR,
            Good.SALTPETRE to ResourceTag.SALTPETRE,
            Good.COAL to ResourceTag.COAL,
            Good.OIL to ResourceTag.OIL,
            Good.BAUXITE to ResourceTag.BAUXITE,
            Good.URANIUM to ResourceTag.URANIUM,
        )
    }
}
