package game.perpetual.core.knowledge

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.materialAt

/** What people, their work, their hearths and their stores show (spec 5.3). */
internal class PeopleSigns(private val signs: DaySigns, private val company: Company, private val parts: DiscoveryParts) {
    private var deeds: Deeds? = null

    /** By position in `settlements`: whether members brought in animal food today, and the commonest strain or [UNASKED]. */
    private var animalFood = BooleanArray(0)
    private var commonest = IntArray(0)
    private val sick = IntArray(STRAINS)

    fun look(s: SimState, ctx: SimContext, rng: Rng) {
        val known = deeds?.takeIf { it.tree === s.tree } ?: Deeds(s.tree).also { deeds = it }
        prepare(s, known)
        for (i in s.settlements.indices) settlement(s, s.settlements[i], ctx, rng)
        for (slot in 0 until s.humans.count) if (company.isHere(s, slot)) person(s, slot, known, ctx, rng)
    }

    private fun prepare(s: SimState, deeds: Deeds) {
        val towns = s.settlements.size
        if (animalFood.size < towns) {
            animalFood = BooleanArray(towns + ROOM)
            commonest = IntArray(towns + ROOM)
        }
        for (i in 0 until towns) {
            animalFood[i] = s.settlements[i].stock[Good.HIDE.ordinal] > 0f
            commonest[i] = UNASKED
        }
        for (slot in 0 until s.humans.count) {
            val town = company.townOf(slot)
            if (town >= 0 && deeds.of(s.humans.doing[slot].toInt()) and Deeds.ANIMAL_FOOD != 0) animalFood[town] = true
        }
    }

    private fun settlement(s: SimState, town: Settlement, ctx: SimContext, rng: Rng) {
        val home = town.home
        val block = signs.blockOf(home)
        if (town.epidemicSince >= 0) signs.raise(ctx, block, home, Phenomenon.EPIDEMIC)
        if (!town.hearthLit) return
        if (s.world.windy) signs.raise(ctx, block, home, Phenomenon.WIND_FIRE)
        if (ctx.resources.distance(ResourceTag.CLAY, home) <= 1) signs.raise(ctx, block, home, Phenomenon.CLAY_HARDENED)
        if (town.stock[Good.FOOD.ordinal] > 0f && rolls(block, Phenomenon.COOKED_BY_FIRE, PhenomenaRates.HEARTH_COOKS_CHANCE, rng)) {
            signs.raise(ctx, block, home, Phenomenon.COOKED_BY_FIRE)
        }
        if (rolls(block, Phenomenon.ORE_CHANGED, PhenomenaRates.ORE_CHANGED_CHANCE, rng) &&
            ctx.resources.distance(ResourceTag.HOT_FIRE, home) <= PhenomenaRates.HEARTH_REACH &&
            hasOre(s, home, town)
        ) {
            signs.raise(ctx, block, home, Phenomenon.ORE_CHANGED)
        }
        if (rolls(block, Phenomenon.FLASH_BURN, PhenomenaRates.FLASH_CHANCE, rng) &&
            (isStored(town, Good.SALTPETRE) || isStored(town, Good.OIL) || isRichNear(s, home, Deposit.SALTPETRE))
        ) {
            signs.raise(ctx, block, home, Phenomenon.FLASH_BURN)
        }
        powder(s, block, home, ctx, rng)
    }

    private fun person(s: SimState, slot: Int, deeds: Deeds, ctx: SimContext, rng: Rng) {
        val h = s.humans
        val t = h.tile[slot]
        val block = company.blockOf(slot)
        if (h.infection[slot] >= 0) signs.raise(ctx, block, t, Phenomenon.ILLNESS_SEEN)
        if (h.wound[slot] > 0f) signs.raise(ctx, block, t, Phenomenon.WOUND_SEEN)
        if (rolls(block, Phenomenon.LIGHT_BENT, PhenomenaRates.LIGHT_WATER_CHANCE, rng) &&
            ctx.resources.distance(ResourceTag.FRESH_WATER, t) <= 1
        ) {
            signs.raise(ctx, block, t, Phenomenon.LIGHT_BENT)
        }
        if (rolls(block, Phenomenon.LODESTONE_PULL, PhenomenaRates.LODESTONE_CHANCE, rng) && isRichNear(s, t, Deposit.LODESTONE)) {
            signs.raise(ctx, block, t, Phenomenon.LODESTONE_PULL)
        }
        // The chance comes first: the smoke costs health each time, whether the sign is new or not
        if (h.home[slot] >= 0 && rng.chance(PhenomenaRates.SMOKE_CHANCE)) smoke(s, slot, deeds, ctx)
        val work = deeds.of(h.doing[slot].toInt())
        if (work != 0) work(s, slot, work, block, t, deeds, ctx, rng)
    }

    /** Smoke makes someone ill in a home whose hearth has no chimney. */
    private fun smoke(s: SimState, slot: Int, deeds: Deeds, ctx: SimContext) {
        val h = s.humans
        val home = h.home[slot]
        val town = company.townOf(slot)
        if (town < 0 || !s.settlements[town].hearthLit || s.world.siteType[home].toInt() !in HOMES) return
        if (tilesApart(s.world.side, h.tile[slot], home) > DiscoveryRates.HOME_RANGE) return
        for (other in 0 until h.count) if (h.home[other] == home && h.health[other] > 0f && knowsNode(h, other, deeds.chimney)) return
        h.hurt(slot, DeathCause.POISON, PhenomenaRates.SMOKE_HARM)
        signs.raise(ctx, signs.blockOf(home), home, Phenomenon.SMOKE_ILLNESS)
    }

    private fun work(s: SimState, slot: Int, work: Int, block: Int, t: TileIndex, deeds: Deeds, ctx: SimContext, rng: Rng) {
        val resources = ctx.resources
        fun shows(kind: Int, p: Phenomenon, chance: Float) = work and kind != 0 && rolls(block, p, chance, rng)
        fun raise(p: Phenomenon) = signs.raise(ctx, block, t, p)
        val sparks = PhenomenaRates.SPARKS_CHANCE
        if (shows(Deeds.STONE_SPARKS, Phenomenon.SPARKS, sparks) && canFetch(s, slot, ResourceTag.STONE, ctx)) raise(Phenomenon.SPARKS)
        if (shows(Deeds.WOOD_SPARKS, Phenomenon.SPARKS, sparks) && canFetch(s, slot, ResourceTag.WOOD, ctx)) raise(Phenomenon.SPARKS)
        if (shows(Deeds.HEAVY, Phenomenon.HEAVY_LOAD, PhenomenaRates.HEAVY_CHANCE)) raise(Phenomenon.HEAVY_LOAD)
        if (shows(Deeds.ROLLING, Phenomenon.ROLLING_LOG, PhenomenaRates.ROLLING_WORK_CHANCE)) raise(Phenomenon.ROLLING_LOG)
        if (shows(Deeds.TANNING, Phenomenon.TANNED_HIDE, PhenomenaRates.TANNED_CHANCE) &&
            resources.distance(ResourceTag.WATER, t) <= PhenomenaRates.TANNED_RANGE &&
            resources.distance(ResourceTag.WOOD, t) <= PhenomenaRates.TANNED_RANGE
        ) {
            raise(Phenomenon.TANNED_HIDE)
        }
        if (shows(Deeds.PULP, Phenomenon.PULP_DRIED, PhenomenaRates.PULP_CHANCE) &&
            resources.distance(ResourceTag.FRESH_WATER, t) <= PhenomenaRates.PULP_RANGE
        ) {
            raise(Phenomenon.PULP_DRIED)
        }
        if (work and Deeds.WEAVING != 0 && s.world.windy) raise(Phenomenon.WIND_PUSH)
        if (work and Deeds.FIRING != 0) {
            if (rolls(block, Phenomenon.ORE_CHANGED, PhenomenaRates.ORE_CHANGED_CHANCE, rng) &&
                hasOre(s, t, storeOf(s, slot)) &&
                canFetch(s, slot, ResourceTag.HOT_FIRE, ctx)
            ) {
                raise(Phenomenon.ORE_CHANGED)
            }
            powder(s, block, t, ctx, rng)
        }
        if (shows(Deeds.HOT, Phenomenon.HOT_FURNACE, PhenomenaRates.HOT_FURNACE_CHANCE) && knowsNode(s.humans, slot, deeds.bellows)) {
            raise(Phenomenon.HOT_FURNACE)
        }
        if (shows(Deeds.GLASS, Phenomenon.LIGHT_BENT, PhenomenaRates.LIGHT_GLASS_CHANCE)) raise(Phenomenon.LIGHT_BENT)
        if (shows(Deeds.COOKING, Phenomenon.ASH_AND_FAT, PhenomenaRates.ASH_CHANCE) && hasAnimalFood(s, slot)) raise(Phenomenon.ASH_AND_FAT)
        if (shows(Deeds.BOILING, Phenomenon.STEAM, PhenomenaRates.STEAM_CHANCE) &&
            resources.distance(ResourceTag.WATER, t) <= PhenomenaRates.STEAM_RANGE
        ) {
            raise(Phenomenon.STEAM)
        }
        if (shows(Deeds.MINING, Phenomenon.FLOODED_SHAFT, PhenomenaRates.SHAFT_CHANCE)) {
            val wet = s.world.moisture[t] >= PhenomenaRates.SHAFT_MOISTURE
            if (wet || resources.distance(ResourceTag.WATER, t) <= PhenomenaRates.SHAFT_RANGE) raise(Phenomenon.FLOODED_SHAFT)
        }
        if (work and Deeds.MILKING != 0 && signs.isNew(block, Phenomenon.MILKER_IMMUNITY) && isSparedMilker(s, slot)) {
            raise(Phenomenon.MILKER_IMMUNITY)
        }
        if (shows(Deeds.TAPPING, Phenomenon.ELASTIC_SAP, PhenomenaRates.SAP_CHANCE) &&
            resources.distance(ResourceTag.SAP, t) <= PhenomenaRates.SAP_RANGE
        ) {
            raise(Phenomenon.ELASTIC_SAP)
        }
        if (shows(Deeds.DARKENING, Phenomenon.LIGHT_DARKENS, PhenomenaRates.DARKENS_CHANCE) &&
            canFetch(s, slot, ResourceTag.PRECIOUS_METAL, ctx)
        ) {
            raise(Phenomenon.LIGHT_DARKENS)
        }
        if (shows(Deeds.MOULD, Phenomenon.MOULD_KILLS, PhenomenaRates.MOULD_CHANCE)) {
            val store = storeOf(s, slot)
            if (store != null && store.spoiledFood >= PhenomenaRates.SPOILED_FOOD) raise(Phenomenon.MOULD_KILLS)
        }
    }

    /** Burnt land in the rain sets hard beside a hearth or a kiln. */
    private fun powder(s: SimState, block: Int, t: TileIndex, ctx: SimContext, rng: Rng) {
        val world = s.world
        if (world.air.rain < PhenomenaRates.POWDER_RAIN) return
        if (!rolls(block, Phenomenon.HARDENED_POWDER, PhenomenaRates.POWDER_CHANCE, rng)) return
        val soft = anyNear(world.side, t, 1) {
            val hardness = materialAt(s, it).hardness
            world.water[it].toInt() == 0 && hardness in PhenomenaRates.POWDER_HARDNESS_LOW..PhenomenaRates.POWDER_HARDNESS_HIGH
        }
        if (soft) signs.raise(ctx, block, t, Phenomenon.HARDENED_POWDER)
    }

    /** Whether the sign falls on this day, if it is not there already. */
    private fun rolls(block: Int, p: Phenomenon, chance: Float, rng: Rng): Boolean = signs.isNew(block, p) && rng.chance(chance)

    private fun canFetch(s: SimState, slot: Int, tag: ResourceTag, ctx: SimContext): Boolean =
        tagsInReach(s, slot, parts.reachOf(s, slot), ctx) and (1 shl tag.ordinal) != 0

    /** The settlement whose store is at hand: their own, while they are near it. */
    private fun storeOf(s: SimState, slot: Int): Settlement? {
        val town = company.townOf(slot)
        if (town < 0) return null
        val settlement = s.settlements[town]
        return if (tilesApart(s.world.side, s.humans.tile[slot], settlement.home) <= DiscoveryRates.HOME_RANGE) settlement else null
    }

    /** The store does not tell kinds of food apart: hides, or a day of hunting or herding, show that some of it is animal food. */
    private fun hasAnimalFood(s: SimState, slot: Int): Boolean {
        val store = storeOf(s, slot) ?: return false
        return store.stock[Good.FOOD.ordinal] > 0f && animalFood[company.townOf(slot)]
    }

    private fun hasOre(s: SimState, t: TileIndex, store: Settlement?): Boolean = isRichNear(s, t, Deposit.COPPER) ||
        isRichNear(s, t, Deposit.TIN) ||
        isRichNear(s, t, Deposit.LEAD) ||
        (store != null && (isStored(store, Good.COPPER) || isStored(store, Good.TIN) || isStored(store, Good.LEAD)))

    private fun isStored(town: Settlement, good: Good): Boolean = town.stock[good.ordinal] >= PhenomenaRates.STORED

    /** Whether the epidemic of their settlement comes from animals and has passed this healthy person by without a cause. */
    private fun isSparedMilker(s: SimState, slot: Int): Boolean {
        val town = company.townOf(slot)
        if (town < 0 || s.humans.infection[slot] >= 0) return false
        val since = s.settlements[town].epidemicSince
        if (since < 0 || s.tick - since < PhenomenaRates.MILKERS_DAYS) return false
        if (commonest[town] == UNASKED) commonest[town] = commonestStrain(s, town)
        val strain = commonest[town]
        return strain >= 0 && s.strains[strain]?.route == Route.ANIMAL && s.humans.immuneUntil[slot * STRAINS + strain] <= s.tick
    }

    /** The strain that most of the settlement's sick have, the lowest of equals. -1 if nobody is sick. */
    private fun commonestStrain(s: SimState, town: Int): Int {
        sick.fill(0)
        for (i in company.membersFrom(town) until company.membersFrom(town + 1)) {
            val strain = s.humans.infection[company.member(i)].toInt()
            if (strain >= 0) sick[strain]++
        }
        var most = 0
        for (strain in sick.indices) if (sick[strain] > sick[most]) most = strain
        return if (sick[most] == 0) -1 else most
    }

    private companion object {
        const val STRAINS = 8
        const val UNASKED = -2

        /** Settlements to come that the arrays have room for. */
        const val ROOM = 32
        val HOMES = SiteType.HUT.ordinal..SiteType.TOWER.ordinal
    }
}
