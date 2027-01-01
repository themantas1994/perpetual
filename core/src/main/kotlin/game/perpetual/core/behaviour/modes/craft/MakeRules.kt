package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/**
 * Work that uses up materials. Wood, stone, fibre, hide and clay that the store lacks can be gathered by hand where they are within
 * reach, as wood for a hearth is: nothing else would bring a young village its first materials. Metals, coal and oil come from the
 * store alone.
 */
internal abstract class MakingRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    /** Where the fuel for half a day's firing comes from: the store's coal, its wood, or the woods around. -1 for nowhere. */
    protected fun fuelFor(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Int = when {
        has(town, Good.COAL, CraftRates.FUEL) -> Good.COAL.ordinal
        has(town, Good.WOOD, CraftRates.FUEL) -> Good.WOOD.ordinal
        isInReach(s, slot, town.home, ResourceTag.WOOD, ctx) -> GATHERED
        else -> -1
    }

    protected fun burn(town: Settlement, fuel: Int) {
        if (fuel >= 0 && fuel != GATHERED) town.stock[fuel] = maxOf(0f, town.stock[fuel] - CraftRates.FUEL)
    }

    /** The dirt of a smelter, factory or power works that burns fuel, taken up once a day however many work there (spec 2.10). */
    protected fun pollute(s: SimState, t: TileIndex, ctx: SimContext) {
        if (!day.foul(t)) return
        val rng = ctx.rng(Stream.BEHAVIOUR)
        val world = s.world
        val side = world.side
        for (y in maxOf(0, t / side - 1)..minOf(side - 1, t / side + 1)) {
            for (x in maxOf(0, t % side - 1)..minOf(side - 1, t % side + 1)) {
                val near = y * side + x
                if (!isLand(s, near)) continue
                val dirt = if (near == t) CraftRates.TAINT else CraftRates.TAINT_BESIDE
                world.taint[near] = minOf(FULL, world.taint[near] + byChance(rng, dirt)).toByte()
            }
        }
        val air = world.air
        world.air = air.copy(
            carbonDioxide = air.carbonDioxide + CraftRates.CARBON,
            poison = minOf(MOST_POISON, air.poison + CraftRates.AIR_POISON),
        )
    }

    protected companion object {
        const val GATHERED = 1000
        const val FULL = 100
        const val MOST_POISON = 10f
    }
}

/** CRAFT: tools from a little wood, stone, fibre, hide or clay. */
internal class ToolRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    private val materials = intArrayOf(Good.WOOD.ordinal, Good.STONE.ordinal, Good.FIBRE.ordinal, Good.HIDE.ordinal, Good.CLAY.ordinal)

    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean {
        val home = s.settlements[town]
        for (i in materials.indices) if (home.stock[materials[i]] >= CraftRates.MATERIAL) return true
        return canGather(s, slot, home, ctx)
    }

    /** The material that the store has most of, -1 if none is enough. */
    private fun stored(town: Settlement): Int {
        var best = -1
        for (i in materials.indices) {
            val good = materials[i]
            if (town.stock[good] >= CraftRates.MATERIAL && (best < 0 || town.stock[good] > town.stock[best])) best = good
        }
        return best
    }

    private fun canGather(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean {
        val reach = parts.reachOf(s, slot)
        return ctx.resources.distance(ResourceTag.WOOD, town.home) <= reach ||
            ctx.resources.distance(ResourceTag.STONE, town.home) <= reach ||
            ctx.resources.distance(ResourceTag.FIBRE, town.home) <= reach ||
            ctx.resources.distance(ResourceTag.CLAY, town.home) <= reach ||
            ctx.resources.distance(ResourceTag.ANIMAL, town.home) <= reach
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val material = stored(home)
        if (material < 0 && !canGather(s, slot, home, ctx)) return
        if (material >= 0) home.stock[material] -= CraftRates.MATERIAL
        // A potter's kiln is a workshop (spec 4.9)
        val kiln = a.id == "fireClay"
        val gain = if (kiln) bonus(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP) else 1f
        give(home, Good.TOOLS, CraftRates.CRAFT_TOOLS * e * gain)
        if (kiln) found(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP, e)
    }
}

/** SMELT: tools from metal and fuel. */
internal class SmeltRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean {
        val home = s.settlements[town]
        return metalFor(home, a) >= 0 && fuelFor(s, slot, home, ctx) >= 0
    }

    private fun metalFor(town: Settlement, a: ActionDef): Int {
        var metals = day.facts.metals[a.index]
        var best = -1
        while (metals != 0) {
            val good = metals.countTrailingZeroBits()
            metals = metals and (metals - 1)
            if (town.stock[good] >= CraftRates.MATERIAL && (best < 0 || town.stock[good] > town.stock[best])) best = good
        }
        return best
    }

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val workshop = day.site(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP)
        return if (workshop >= 0) workshop else s.settlements[town].home
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val metal = metalFor(home, a)
        val fuel = fuelFor(s, slot, home, ctx)
        if (metal < 0 || fuel < 0) return
        home.stock[metal] -= CraftRates.MATERIAL
        burn(home, fuel)
        give(home, Good.TOOLS, CraftRates.SMELT_TOOLS * e * bonus(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP))
        if (a.id == "smelt") found(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP, e)
        pollute(s, placeIn(s, slot, town, a, ctx), ctx)
    }
}

/** FACTORY: tools from iron, where there is power or machinery. */
internal class FactoryRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean {
        val home = s.settlements[town]
        return has(home, Good.IRON, CraftRates.MATERIAL) &&
            (home.aid[Aid.MACHINES.ordinal] > 0f || isInReach(s, slot, home.home, ResourceTag.POWER, ctx))
    }

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val workshop = day.site(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP)
        return if (workshop >= 0) workshop else s.settlements[town].home
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (!isUseful(s, slot, town, a, ctx)) return
        take(home, Good.IRON, CraftRates.MATERIAL)
        give(home, Good.TOOLS, CraftRates.FACTORY_TOOLS * e * bonus(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP))
        if (a.id == "runFactory") found(s, town, CraftDay.WORKSHOP, SiteType.WORKSHOP, e)
        pollute(s, placeIn(s, slot, town, a, ctx), ctx)
    }
}

/** FUEL_MAKE: wood or coal becomes more coal, and oil becomes fuel. With fuel enough in store, one a day goes on with each. */
internal class FuelRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean {
        val home = s.settlements[town]
        val wanted = !day.isDone(town, a.index) || home.stock[Good.COAL.ordinal] < CraftRates.KEEP * day.members(s, town)
        return wanted && inputFor(s, slot, home, a, ctx) >= 0
    }

    private fun inputFor(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Int {
        val from = day.facts.fuelFrom[a.index]
        return when {
            from != Good.WOOD && has(town, from, 1f) -> from.ordinal
            from == Good.OIL -> -1
            has(town, Good.WOOD, 1f) -> Good.WOOD.ordinal
            isInReach(s, slot, town.home, ResourceTag.WOOD, ctx) -> GATHERED
            else -> -1
        }
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val input = inputFor(s, slot, home, a, ctx)
        if (input < 0) return
        if (input != GATHERED) home.stock[input] -= 1f
        val perUnit = if (input == Good.OIL.ordinal) 1f else CraftRates.FUEL_PER_WOOD
        give(home, Good.COAL, perUnit * e)
        day.setDone(town, a.index)
    }
}

/** MACHINE: machine power for as long as what drives it is there. */
internal class MachineRule(parts: CraftParts, day: CraftDay) : MakingRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean =
        driverFor(s, slot, s.settlements[town], a, ctx) >= 0

    /** [FREE] for a driver that costs nothing, else the fuel to burn. -1 if nothing drives it. */
    private fun driverFor(s: SimState, slot: Int, town: Settlement, a: ActionDef, ctx: SimContext): Int =
        when (day.facts.variant[a.index]) {
            CraftFacts.YOKE -> if (hasAnimals(s, slot, town, ctx)) FREE else -1

            CraftFacts.WATER_MILL -> if (isInReach(s, slot, town.home, ResourceTag.RIVER, ctx)) FREE else -1

            CraftFacts.WIND_MILL -> if (s.world.windy) FREE else -1

            CraftFacts.CRANK -> {
                val driven = s.world.windy || isInReach(s, slot, town.home, ResourceTag.RIVER, ctx) || hasAnimals(s, slot, town, ctx)
                if (driven) FREE else -1
            }

            CraftFacts.ENGINE -> if (has(town, Good.OIL, CraftRates.FUEL)) Good.OIL.ordinal else fuelFor(s, slot, town, ctx)

            else -> fuelFor(s, slot, town, ctx)
        }

    private fun hasAnimals(s: SimState, slot: Int, town: Settlement, ctx: SimContext): Boolean =
        isInReach(s, slot, town.home, ResourceTag.TAME_ANIMAL, ctx) && isInReach(s, slot, town.home, ResourceTag.BIG_ANIMAL, ctx)

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val driver = driverFor(s, slot, home, a, ctx)
        if (driver < 0) return
        if (driver != FREE) burn(home, driver)
        home.raise(Aid.MACHINES, e)
    }

    private companion object {
        const val FREE = 2000
    }
}
