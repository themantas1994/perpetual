package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex

/** Where settlements begin, grow apart, move and end (spec 4.4). */
internal class Founding(private val parts: OtherParts) {
    private val walker = Walker(parts)
    private val search = SiteSearch(walker)
    private val families = Families()

    /** Those who belong nowhere, in slot order. */
    private var loners = IntArray(0)
    private var group = IntArray(0)

    /** The loners by block: the first of each as a place in [loners], and the next of each in the same block. -1 ends both. */
    private var blocks = Blocks(0)
    private var firstLoner = IntArray(0)
    private var nextLoner = IntArray(0)

    /** Whether the [walker] knows the ground of today. Most days nobody asks it. */
    private var isReady = false

    /** Returns whether anyone changed settlement, or a settlement began or ended. */
    fun update(s: SimState, day: Day, ctx: SimContext, rng: Rng): Boolean {
        isReady = false
        var changed = gatherLoners(s, ctx)
        var searches = SettlementRates.SEARCHES_A_DAY
        for (g in 0 until day.groups) {
            val town = day.town(g)
            if (day.size(g) == 0) {
                if (hasMembers(s, town)) continue
                end(s, town, ctx)
                changed = true
                continue
            }
            if (isInWater(s, town.home)) searches -= retreat(s, day, g, ctx)
            if (searches > 0 && wantsToSplit(s, day, g)) {
                searches--
                changed = split(s, day, g, ctx, rng) || changed
            }
            if ((s.tick + town.id) % SettlementRates.LOOK_EVERY == 0 && lookAround(s, day, g, ctx, searches > 0)) searches--
        }
        return changed
    }

    private fun prepareWalker(s: SimState) {
        if (!isReady) walker.beginDay(s)
        isReady = true
    }

    // ---- People alone

    /** Loners near each other found a settlement if 3 of them are adults. The others join the nearest one within 15 tiles. */
    private fun gatherLoners(s: SimState, ctx: SimContext): Boolean {
        val h = s.humans
        if (loners.size < h.count) {
            loners = IntArray(h.count * 2)
            group = IntArray(h.count * 2)
            nextLoner = IntArray(h.count * 2)
        }
        var alone = 0
        for (slot in 0 until h.count) if (isHere(s, slot) && isLoner(s, slot)) loners[alone++] = slot
        if (alone == 0) return false
        listByBlock(s, alone)
        var changed = false
        for (i in 0 until alone) if (isLoner(s, loners[i]) && isAdult(s, loners[i]) && found(s, loners[i], ctx)) changed = true
        for (i in 0 until alone) {
            val slot = loners[i]
            if (!isLoner(s, slot)) continue
            h.settlement[slot] = -1
            val town = nearestTown(s, ctx, h.tile[slot]) ?: continue
            settle(s, slot, town.id)
            changed = true
        }
        return changed
    }

    private fun isLoner(s: SimState, slot: Int): Boolean = s.humans.settlement[slot] < 0 || s.settlement(s.humans.settlement[slot]) == null

    private fun listByBlock(s: SimState, alone: Int) {
        if (blocks.side != s.world.side) {
            blocks = Blocks(s.world.side)
            firstLoner = IntArray(blocks.count)
        }
        firstLoner.fill(-1)
        for (i in 0 until alone) {
            val block = blocks.of(s.humans.tile[loners[i]])
            nextLoner[i] = firstLoner[block]
            firstLoner[block] = i
        }
    }

    /** Founds a settlement of the loners within 5 tiles of [first] who can walk to it, if there are 3 adults among them. */
    private fun found(s: SimState, first: Int, ctx: SimContext): Boolean {
        if (s.settlements.size >= Limits.MAX_SETTLEMENTS) return false
        val h = s.humans
        var near = 0
        blocks.forNear(h.tile[first], SettlementRates.FOUND_RANGE) { block ->
            var i = firstLoner[block]
            while (i >= 0) {
                val slot = loners[i]
                val isNear = distance(s.world.side, h.tile[slot], h.tile[first]) <= SettlementRates.FOUND_RANGE
                if (isNear && isLoner(s, slot)) group[near++] = slot
                i = nextLoner[i]
            }
        }
        if (adultsOf(s, near) < SettlementRates.FOUNDERS) return false
        prepareWalker(s)
        val home = search.near(s, ctx, h.tile[first], SettlementRates.FOUND_RANGE)
        group.sort(0, near)
        var size = 0
        for (i in 0 until near) if (walker.leadsOnFoot(s, h.tile[group[i]], home, ctx, Int.MAX_VALUE)) group[size++] = group[i]
        if (adultsOf(s, size) < SettlementRates.FOUNDERS) return false
        // People who spoke a language before keep it as the root of the new one
        val spoken = s.minds[h.id[first]]?.languages?.firstOrNull() ?: -1
        begin(s, home, spoken, FloatArray(Good.entries.size), order = 0f, size, ctx)
        return true
    }

    /** How many of the first [size] people in [group] are grown. */
    private fun adultsOf(s: SimState, size: Int): Int {
        var adults = 0
        for (i in 0 until size) if (isAdult(s, group[i])) adults++
        return adults
    }

    /** The nearest settlement within 15 tiles that they can walk to, the oldest among equals. */
    private fun nearestTown(s: SimState, ctx: SimContext, tile: TileIndex): Settlement? {
        prepareWalker(s)
        var tried = -1
        while (true) {
            // Towns in the order of their distance, then of their age, after the ones that were tried
            var next = Int.MAX_VALUE
            for (i in s.settlements.indices) {
                val away = distance(s.world.side, tile, s.settlements[i].home)
                val order = away * Limits.MAX_SETTLEMENTS + i
                if (away <= SettlementRates.JOIN_RANGE && order > tried && order < next) next = order
            }
            if (next == Int.MAX_VALUE) return null
            val town = s.settlements[next % Limits.MAX_SETTLEMENTS]
            if (walker.leadsOnFoot(s, tile, town.home, ctx, Int.MAX_VALUE)) return town
            tried = next
        }
    }

    /** Makes the settlement of the first [size] people in [group], with a language that parts from [parentLanguage] today. */
    private fun begin(
        s: SimState,
        home: TileIndex,
        parentLanguage: Int,
        stock: FloatArray,
        order: Float,
        size: Int,
        ctx: SimContext,
    ): Settlement {
        val h = s.humans
        val name = parts.makeName(ctx.rng(Stream.NAMES)) { name -> s.settlements.any { it.name == name } }
        val language = s.nextId++
        s.languages += Language(language, parentLanguage, s.tick)
        val founders = (0 until size).map { group[it] }.filter { isAdult(s, it) }.map { h.id[it] }.toIntArray()
        val town = Settlement(
            s.nextId++,
            name,
            home,
            language,
            parentLanguage,
            splitTick = s.tick,
            foundedTick = s.tick,
            stock,
            hearthLit = false,
            toolLevel = 0f,
            order,
            founders,
        )
        s.settlements += town
        for (i in 0 until size) {
            settle(s, group[i], town.id)
            val mind = s.minds[h.id[group[i]]] ?: continue
            mind.languages = mind.languages + language
        }
        ctx.events += SimEvent(
            s.tick,
            EventKind.SETTLEMENT_FOUNDED,
            actor = founders[0],
            other = town.id,
            tile = home,
            actorName = h.name[h.slotOf(founders[0])],
            otherName = name,
            keep = true,
        )
        return town
    }

    private fun settle(s: SimState, slot: Int, town: Int) {
        val h = s.humans
        h.settlement[slot] = town
        h.settledTick[slot] = s.tick
        h.home[slot] = -1
        h.purpose[slot] = -1
    }

    // ---- Splitting

    /** Asked of each settlement once a month, because one that finds nowhere to go would look for a place every day. */
    private fun wantsToSplit(s: SimState, day: Day, g: Int): Boolean {
        val town = day.town(g)
        if ((s.tick + town.id) % SettlementRates.SPLIT_EVERY != 0 || s.settlements.size >= Limits.MAX_SETTLEMENTS) return false
        return town.hungryDays >= SettlementRates.HUNGRY_DAYS || day.size(g) > sizeLimit(s, day, g)
    }

    private fun sizeLimit(s: SimState, day: Day, g: Int): Int {
        val facts = factsOf(s.tree)
        return when {
            day.knows(g, facts.drain) -> SettlementRates.SIZE_DRAINS
            day.knows(g, facts.keepLaw) -> SettlementRates.SIZE_LAW
            day.knows(g, facts.planVillage) -> SettlementRates.SIZE_VILLAGE
            day.talkers[g] > 0 && day.talkers[g] * SettlementRates.TALKERS >= day.adults[g] -> SettlementRates.SIZE_TALK
            else -> SettlementRates.SIZE
        }
    }

    /** 20 to 40 in 100 leave, by families, with their share of the store. */
    private fun split(s: SimState, day: Day, g: Int, ctx: SimContext, rng: Rng): Boolean {
        val town = day.town(g)
        val leaving = families.choose(s, day, g, rng) ?: return false
        if (leaving.count { isAdult(s, it) } < SettlementRates.FOUNDERS) return false
        prepareWalker(s)
        val home = search.beyond(s, ctx, town.home)
        if (home < 0) return false
        val share = leaving.size.toFloat() / day.size(g)
        val stock = FloatArray(town.stock.size) { town.stock[it] * share }
        for (i in stock.indices) town.stock[i] -= stock[i]
        val kept = town.keptFood * share
        town.keptFood -= kept
        leaving.copyInto(group)
        val new = begin(s, home, town.language, stock, town.order, leaving.size, ctx)
        new.keptFood = kept
        new.keptRate = town.keptRate
        town.hungryDays = 0
        if (distance(s.world.side, town.home, home) > BehaviourRates.JOURNEY) for (slot in leaving) tellJourney(s, slot, home, ctx)
        return true
    }

    // ---- Moving

    /**
     * Measures the plants nearby. Nomads whose plants are below 30 in 100 of their average, and anyone without water or in a heat that
     * harms them, look for a better place. So do those who have neither stored nor sown and around whom little grows, whatever they have
     * built, if it is much better. True if one was looked for, which costs time.
     */
    private fun lookAround(s: SimState, day: Day, g: Int, ctx: SimContext, maySearch: Boolean): Boolean {
        val town = day.town(g)
        val now = search.edibleNear(s, town.home)
        val before = town.edibleAverage
        town.edibleAverage = if (before < 0) now else before + (now - before) * SettlementRates.LOOK_EVERY / Limits.DAYS_PER_YEAR
        if (!maySearch || !hasArrived(s, day, g)) return false
        val dry = isDry(s, day, g, ctx)
        val bare = now < SettlementRates.NOMADS_LEAVE * town.edibleAverage && !hasSites(s, town.home)
        val hot = suffersFromHeat(s, day, g)
        val lasts = now / BehaviourRates.BIOMASS_PER_FOOD / SettlementRates.LEAN_DAYS
        val poor = maxOf(town.stock[Good.FOOD.ordinal], lasts) < day.appetite[g] && !hasFields(s, town.home)
        if (!dry && !bare && !hot && !poor) return false
        prepareWalker(s)
        // Those without water go anywhere. The others want better than they have, and cross much dry land only if they must
        val here = if (dry) 0f else search.livelihood(s, ctx, town.home)
        val better = here * SettlementRates.WORTH_LEAVING_FOR
        var home = search.beyond(s, ctx, town.home, if (bare || hot) here else better, SettlementRates.DRY_TILES)
        // The weak do not come through so much dry land, so what is behind it has to be worth it
        if (home < 0 && !dry) home = search.beyond(s, ctx, town.home, better, SettlementRates.MOST_DRY_TILES)
        if (home >= 0) move(s, day, g, home, ctx)
        return true
    }

    /** Whether most of them live there by now. People on their way to a new home do not turn to another. */
    private fun hasArrived(s: SimState, day: Day, g: Int): Boolean {
        val home = day.town(g).home
        var there = 0
        for (i in day.memberStart[g] until day.memberStart[g + 1]) {
            if (distance(s.world.side, s.humans.tile[day.members[i]], home) <= BehaviourRates.TOWN_RANGE) there++
        }
        return 2 * there >= day.size(g)
    }

    private fun suffersFromHeat(s: SimState, day: Day, g: Int): Boolean {
        var harm = 0f
        for (i in day.memberStart[g] until day.memberStart[g + 1]) {
            harm += s.humans.harm[day.members[i] * DeathCause.entries.size + DeathCause.HEAT.ordinal]
        }
        return harm > SettlementRates.HEAT_HARM * day.size(g)
    }

    /** Whether they have sown near home: there is a harvest to come. */
    private fun hasFields(s: SimState, home: TileIndex): Boolean {
        forTilesNear(s.world.side, home, BehaviourRates.HOME_RANGE) {
            if (s.world.siteType[it].toInt() == SiteType.FIELD.ordinal) return true
        }
        return false
    }

    private fun hasSites(s: SimState, home: TileIndex): Boolean {
        forTilesNear(s.world.side, home, BehaviourRates.HOME_RANGE) {
            if (s.world.siteType[it].toInt() !=
                SiteType.NONE.ordinal
            ) {
                return true
            }
        }
        return false
    }

    /** Whether water is further off than people fetch or carry it (spec 4.8 `CARRY`). */
    private fun isDry(s: SimState, day: Day, g: Int, ctx: SimContext): Boolean {
        val town = day.town(g)
        val carried = town.aid[Aid.WATER_RANGE.ordinal].toInt()
        return !hasWaterAt(day, town.home, ctx) &&
            ctx.resources.distance(ResourceTag.FRESH_WATER, town.home) > carried &&
            town.stock[Good.WATER.ordinal] < day.size(g)
    }

    private fun move(s: SimState, day: Day, g: Int, home: TileIndex, ctx: SimContext) {
        val town = day.town(g)
        val away = distance(s.world.side, town.home, home)
        town.home = home
        town.edibleAverage = search.edibleNear(s, home)
        // A fire comes along only if somebody knows how to carry it that far (spec 4.8 `carryFire`)
        if (away > BehaviourRates.JOURNEY || !day.knows(g, factsOf(s.tree).carryFire)) town.hearthLit = false
        for (i in s.jobs.indices.reversed()) if (s.jobs[i].settlement == town.id) s.jobs.removeAt(i)
        for (i in day.memberStart[g] until day.memberStart[g + 1]) {
            val slot = day.members[i]
            s.humans.home[slot] = -1
            s.humans.purpose[slot] = -1
            if (away > BehaviourRates.JOURNEY && isHere(s, slot)) tellJourney(s, slot, home, ctx)
        }
    }

    /** A home that is under water goes to the nearest land, or else to a new place. Returns the searches it took. */
    private fun retreat(s: SimState, day: Day, g: Int, ctx: SimContext): Int {
        val town = day.town(g)
        prepareWalker(s)
        val land = nearestLand(s, town.home, SettlementRates.RETREAT)
        val home = if (land >= 0) land else search.beyond(s, ctx, town.home)
        if (home >= 0) move(s, day, g, home, ctx)
        return if (land >= 0) 0 else 1
    }

    private fun tellJourney(s: SimState, slot: Int, to: TileIndex, ctx: SimContext) {
        ctx.events += SimEvent(s.tick, EventKind.JOURNEY, actor = s.humans.id[slot], tile = to, actorName = s.humans.name[slot])
    }

    // ---- The end

    private fun hasMembers(s: SimState, town: Settlement): Boolean {
        for (slot in 0 until s.humans.count) if (s.humans.settlement[slot] == town.id && s.humans.health[slot] > 0) return true
        return false
    }

    /** Its sites and records stay where they are. */
    private fun end(s: SimState, town: Settlement, ctx: SimContext) {
        s.settlements.remove(town)
        for (i in s.settlements.indices) s.settlements[i].trust.remove(town.id)
        ctx.events += SimEvent(s.tick, EventKind.SETTLEMENT_ENDED, other = town.id, tile = town.home, otherName = town.name, keep = true)
    }
}

internal fun isAdult(s: SimState, slot: Int): Boolean = ageDays(s, slot) >= BehaviourRates.ADULT_AGE * Limits.DAYS_PER_YEAR
