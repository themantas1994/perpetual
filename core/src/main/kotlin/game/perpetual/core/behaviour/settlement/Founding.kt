package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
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

    /** Returns whether anyone changed settlement, or a settlement began or ended. */
    fun update(s: SimState, day: Day, ctx: SimContext, rng: Rng): Boolean {
        walker.beginDay(s)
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

    // ---- People alone

    /** Loners near each other found a settlement if 3 of them are adults. The others join the nearest one within 15 tiles. */
    private fun gatherLoners(s: SimState, ctx: SimContext): Boolean {
        val h = s.humans
        if (loners.size < h.count) {
            loners = IntArray(h.count * 2)
            group = IntArray(h.count * 2)
        }
        var alone = 0
        for (slot in 0 until h.count) {
            if (isHere(s, slot) && (h.settlement[slot] < 0 || s.settlement(h.settlement[slot]) == null)) loners[alone++] = slot
        }
        if (alone == 0) return false
        var changed = false
        for (i in 0 until alone) {
            val slot = loners[i]
            if (h.settlement[slot] >= 0 && s.settlement(h.settlement[slot]) != null) continue
            if (isAdult(s, slot) && found(s, slot, alone, ctx)) {
                changed = true
                continue
            }
        }
        for (i in 0 until alone) {
            val slot = loners[i]
            if (h.settlement[slot] >= 0 && s.settlement(h.settlement[slot]) != null) continue
            h.settlement[slot] = -1
            val town = nearestTown(s, h.tile[slot], SettlementRates.JOIN_RANGE) ?: continue
            settle(s, slot, town.id)
            changed = true
        }
        return changed
    }

    /** Founds a settlement of the loners within 5 tiles of [first], if there are 3 adults among them with that one. */
    private fun found(s: SimState, first: Int, alone: Int, ctx: SimContext): Boolean {
        if (s.settlements.size >= Limits.MAX_SETTLEMENTS) return false
        val h = s.humans
        var size = 0
        var adults = 0
        for (i in 0 until alone) {
            val slot = loners[i]
            if (h.settlement[slot] >= 0 && s.settlement(h.settlement[slot]) != null) continue
            if (distance(s.world.side, h.tile[slot], h.tile[first]) > SettlementRates.FOUND_RANGE) continue
            group[size++] = slot
            if (isAdult(s, slot)) adults++
        }
        if (adults < SettlementRates.FOUNDERS) return false
        val home = search.near(s, ctx, h.tile[first], SettlementRates.FOUND_RANGE)
        // People who spoke a language before keep it as the root of the new one
        val spoken = s.minds[h.id[first]]?.languages?.firstOrNull() ?: -1
        begin(s, home, spoken, FloatArray(Good.entries.size), order = 0f, size, ctx)
        return true
    }

    private fun nearestTown(s: SimState, tile: TileIndex, range: Int): Settlement? {
        var best: Settlement? = null
        var least = range + 1
        for (i in s.settlements.indices) {
            val away = distance(s.world.side, tile, s.settlements[i].home)
            if (away < least) {
                least = away
                best = s.settlements[i]
            }
        }
        return best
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
     * Measures the plants nearby. Nomads whose plants fail or who go hungry, and anyone without water, look for a better place. True
     * if one was looked for, which costs time.
     */
    private fun lookAround(s: SimState, day: Day, g: Int, ctx: SimContext, maySearch: Boolean): Boolean {
        val town = day.town(g)
        val now = search.edibleNear(s, town.home)
        val before = town.edibleAverage
        town.edibleAverage = if (before < 0) now else before + (now - before) * SettlementRates.LOOK_EVERY / Limits.DAYS_PER_YEAR
        if (!maySearch || !hasArrived(s, day, g)) return false
        val dry = isDry(s, day, g, ctx)
        if (!dry && (!isFoodFailing(day, g, now) || hasSites(s, town.home))) return false
        val desperate = dry || town.hungryDays >= SettlementRates.DESPERATE_DAYS
        val home = search.beyond(
            s,
            ctx,
            town.home,
            least = if (desperate) 0f else search.livelihood(s, ctx, town.home),
            mostDry = if (desperate) SettlementRates.MOST_DRY_TILES else SettlementRates.DRY_TILES,
        )
        if (home >= 0) move(s, day, g, home, ctx)
        return true
    }

    /** The plants nearby are at 30 in 100 of their average, or the store runs out while they dwindle or people go hungry. */
    private fun isFoodFailing(day: Day, g: Int, plants: Float): Boolean {
        val town = day.town(g)
        if (plants < SettlementRates.NOMADS_LEAVE * town.edibleAverage) return true
        if (town.stock[Good.FOOD.ordinal] >= SettlementRates.NOMADS_FOOD_DAYS * day.appetite[g]) return false
        return plants < SettlementRates.NOMADS_LEAVE_EMPTY * town.edibleAverage || day.hungerOf(g) > SettlementRates.NOMADS_HUNGER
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
        val land = search.nearestLand(s, town.home, SettlementRates.RETREAT)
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
