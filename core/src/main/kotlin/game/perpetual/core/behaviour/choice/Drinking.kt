package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.world.waterHarm

/** Drinking and what it does to people (spec 2.3, 4.3, 4.12). It takes no working time where water is near. */
internal class Drinking {
    /** Whether any water that people would drink does harm. Without that nobody has to look whose water it is. */
    private var anyHarm = false

    fun beginDay(s: SimState) {
        anyHarm = false
        for (i in s.world.bodies.indices) {
            val body = s.world.bodies[i]
            anyHarm = anyHarm || (body.salt <= BehaviourRates.DRINKABLE_SALT && waterHarm(body) > 0f)
        }
    }

    /** They drink if they can: near water, from what was carried to the settlement, from its store, or in need whatever there is. */
    fun drink(s: SimState, slot: Int, day: Day, ctx: SimContext) {
        val at = slot * NEEDS + Need.THIRST.ordinal
        val needs = s.humans.needs
        if (needs[at] <= 0f) return
        val here = s.humans.tile[slot]
        val home = day.homeNear(s, slot)
        val place = when {
            hasWaterAt(day, here, ctx) -> here
            home >= 0 && hasWaterAt(day, home, ctx) -> home
            else -> -1
        }
        if (place >= 0) {
            needs[at] = 0f
            // From a channel or a well it is ground water, which does no harm
            swallow(s, slot, day, if (anyHarm) sourceOf(s, ctx, place, BehaviourRates.WATER_RANGE) else null)
            return
        }
        drinkAtHome(s, slot, day, ctx)
        if (needs[at] >= BehaviourRates.PRESSING) drinkAnything(s, slot, day)
    }

    private fun drinkAtHome(s: SimState, slot: Int, day: Day, ctx: SimContext) {
        val g = day.groupOf[slot]
        if (g < 0) return
        val town = day.town(g)
        if (distance(s.world.side, s.humans.tile[slot], town.home) > reachOf(s, slot)) return
        val at = slot * NEEDS + Need.THIRST.ordinal
        val needs = s.humans.needs
        val range = town.aid[Aid.WATER_RANGE.ordinal].toInt()
        val share = covered(town.aid[Aid.WATER_CARRIED.ordinal], day.size(g))
        if (share > 0f && ctx.resources.distance(ResourceTag.FRESH_WATER, town.home) <= range) {
            needs[at] *= 1 - share
            swallow(s, slot, day, if (anyHarm) sourceOf(s, ctx, town.home, range) else null)
        }
        if (needs[at] > 0f && town.stock[WATER] >= 1f) {
            town.stock[WATER] -= 1f
            needs[at] = 0f
            swallow(s, slot, day, null)
        }
    }

    /** What someone parched does beside bad water. Salt above 3 leaves them thirstier than before. */
    private fun drinkAnything(s: SimState, slot: Int, day: Day) {
        val side = s.world.side
        val here = s.humans.tile[slot]
        var best: WaterBody? = null
        for (y in maxOf(0, here / side - 1)..minOf(side - 1, here / side + 1)) {
            for (x in maxOf(0, here % side - 1)..minOf(side - 1, here % side + 1)) {
                val body = bodyAt(s, y * side + x) ?: continue
                if (best == null || isBetter(body, best)) best = body
            }
        }
        if (best == null) return
        val at = slot * NEEDS + Need.THIRST.ordinal
        val needs = s.humans.needs
        needs[at] = if (best.salt <= BehaviourRates.DRINKABLE_SALT) 0f else minOf(FULL, needs[at] + BehaviourRates.SALT_THIRST)
        swallow(s, slot, day, best)
    }

    private fun isBetter(a: WaterBody, b: WaterBody): Boolean {
        val quenches = a.salt <= BehaviourRates.DRINKABLE_SALT
        if (quenches != b.salt <= BehaviourRates.DRINKABLE_SALT) return quenches
        return waterHarm(a) < waterHarm(b)
    }

    /** One drink from [body], null for ground water: it counts, and it takes the health that the water costs. */
    private fun swallow(s: SimState, slot: Int, day: Day, body: WaterBody?) {
        count(s, slot, Instinct.DRINK.ordinal)
        val harm = if (body == null) 0f else waterHarm(body)
        if (harm > 0f) s.humans.hurt(slot, DeathCause.POISON, BehaviourRates.WATER_HARM * harm * uncleaned(day, slot))
    }

    /** What CLEAN_WATER leaves of the harm (spec 4.8), over all who live there. */
    private fun uncleaned(day: Day, slot: Int): Float {
        val g = day.groupOf[slot]
        if (g < 0) return 1f
        val aid = day.town(g).aid
        val e = aid[Aid.CLEANING.ordinal]
        return 1 - (1 - 1 / (1 + e)) * covered(aid[Aid.CLEANED.ordinal], day.size(g))
    }

    private fun sourceOf(s: SimState, ctx: SimContext, from: TileIndex, range: Int): WaterBody? =
        nearestSupply(s, ctx, ResourceTag.FRESH_WATER, from, range).let { if (it < 0) null else bodyAt(s, it) }

    private fun bodyAt(s: SimState, tile: TileIndex): WaterBody? = s.world.water[tile].toInt().and(0xFF).let {
        if (it ==
            0
        ) {
            null
        } else {
            s.world.body(it)
        }
    }

    private companion object {
        val WATER = Good.WATER.ordinal
        const val FULL = 100f
    }
}

/**
 * The nearest tile that supplies [tag], -1 if there is none within [range]. The distances fall by one with each step towards it, so
 * following them down finds it without a search.
 */
internal fun nearestSupply(s: SimState, ctx: SimContext, tag: ResourceTag, from: TileIndex, range: Int): TileIndex {
    val side = s.world.side
    var here = from
    var left = ctx.resources.distance(tag, here)
    if (left > range || left >= NOWHERE) return -1
    while (left > 0) {
        var next = -1
        for (y in maxOf(0, here / side - 1)..minOf(side - 1, here / side + 1)) {
            for (x in maxOf(0, here % side - 1)..minOf(side - 1, here % side + 1)) {
                if (next < 0 && ctx.resources.distance(tag, y * side + x) < left) next = y * side + x
            }
        }
        if (next < 0) return -1
        here = next
        left--
    }
    return here
}

/** The distance that also stands for "nowhere". */
private const val NOWHERE = 255
