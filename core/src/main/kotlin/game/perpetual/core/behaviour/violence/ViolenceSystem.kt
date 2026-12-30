package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait

/**
 * Disputes and raids (spec 4.14). It never kills: the hurt are left to `LifecycleSystem`, and `MemorySystem` makes the memories
 * from the INJURY events. The arrays are only room to work in and are filled anew each day, so that a day allocates next to nothing
 * beyond its events (spec 9.8). That is why the loops run over positions.
 */
class ViolenceSystem internal constructor(private val parts: ViolenceParts) : SimSystem {
    constructor() : this(BuiltViolenceParts)

    override val name: String get() = "violence"

    /** The people of settlement `g` (its position in the list) are [members] from `first[g]` until `first[g + 1]`. */
    private val first = IntArray(Limits.MAX_SETTLEMENTS + 1)
    private val members = IntArray(Limits.MAX_HUMANS)
    private val townOf = IntArray(Limits.MAX_HUMANS)
    private val next = IntArray(Limits.MAX_SETTLEMENTS)

    /** The adults who are here, by block: those of block `b` are [neighbours] from `blockFirst[b]` until `blockFirst[b + 1]`. */
    private var blockFirst = IntArray(0)
    private val neighbours = IntArray(Limits.MAX_HUMANS)
    private var blockNext = IntArray(0)
    private var blocksDone = false

    /** Where each of those is in [neighbours], by slot. */
    private val place = IntArray(Limits.MAX_HUMANS)

    /** Those of one settlement who may start a dispute. */
    private val starters = IntArray(Limits.MAX_HUMANS)

    /** The two sides of a raid, the strongest first. */
    private val attackers = IntArray(ViolenceRates.FIGHTERS)
    private val attackPower = FloatArray(ViolenceRates.FIGHTERS)
    private val defenders = IntArray(ViolenceRates.FIGHTERS)
    private val defencePower = FloatArray(ViolenceRates.FIGHTERS)

    /** The nodes of [tree] that give an ARM action. */
    private var tree: TechTree? = null
    private var armNodes = IntArray(0)

    override fun update(state: SimState, ctx: SimContext) {
        val towns = state.settlements
        for (g in towns.indices) towns[g].violenceRate -= towns[g].violenceRate * ViolenceRates.FADE
        if (towns.isEmpty()) return
        if (tree !== state.tree) readTree(state.tree)
        val rng = ctx.rng(Stream.BEHAVIOUR)
        groupPeople(state)
        blocksDone = false
        for (g in towns.indices) {
            if ((state.tick + towns[g].id) % ViolenceRates.CHECK_EVERY == 0) disputes(state, ctx, rng, g)
        }
        for (g in towns.indices) raid(state, ctx, rng, g)
    }

    private fun readTree(of: TechTree) {
        tree = of
        armNodes = of.actions.filter { it.mode == Mode.ARM }.map { it.givenBy }.toIntArray()
    }

    private fun disputes(s: SimState, ctx: SimContext, rng: Rng, g: Int) {
        val count = first[g + 1] - first[g]
        var pairs = count / ViolenceRates.MEMBERS_PER_PAIR
        val rest = count % ViolenceRates.MEMBERS_PER_PAIR
        if (rest > 0 && rng.chance(rest.toFloat() / ViolenceRates.MEMBERS_PER_PAIR)) pairs++
        if (pairs == 0) return
        var able = 0
        for (i in first[g] until first[g + 1]) if (canFight(s, members[i])) starters[able++] = members[i]
        if (able == 0) return
        if (!blocksDone) countBlocks(s)
        repeat(pairs) {
            val a = starters[rng.int(able)]
            val b = neighbourOf(s, rng, a)
            if (b >= 0 && canFight(s, a)) dispute(s, ctx, rng, g, a, b)
        }
    }

    /** Someone else in the block of [a], -1 for nobody, or if the one drawn has fallen in a fight today. */
    private fun neighbourOf(s: SimState, rng: Rng, a: Int): Int {
        val block = blockOf(s, s.humans.tile[a])
        val others = blockFirst[block + 1] - blockFirst[block] - 1
        if (others <= 0) return -1
        var pick = blockFirst[block] + rng.int(others)
        if (pick >= place[a]) pick++
        val other = neighbours[pick]
        return if (canFight(s, other)) other else -1
    }

    /** [a], of settlement [g], starts it: their temper and hunger count, and the order of [g]. */
    private fun dispute(s: SimState, ctx: SimContext, rng: Rng, g: Int, a: Int, b: Int) {
        val h = s.humans
        val town = s.settlements[g]
        val temper = h.traits[a * TRAITS + Trait.TEMPER.ordinal]
        val hunger = h.needs[a * NEEDS + Need.HUNGER.ordinal]
        var p = ViolenceRates.DISPUTE * temper * (1 + hunger / ViolenceRates.HUNGER) *
            (1 - parts.bondBetween(s, h.id[a], h.id[b]) / ViolenceRates.BOND) *
            (1 - town.order / ViolenceRates.ORDER)
        val other = townOf[b]
        if (other >= 0 && other != g && (lacksFood(s, g) || lacksFood(s, other))) p *= ViolenceRates.STRANGERS
        if (!rng.chance(p)) return

        parts.changeBond(s, h.id[a], h.id[b], ViolenceRates.SOUR)
        seen(s, h.tile[a])
        if (worksField(s, a) || worksField(s, b)) {
            count(s, a, Counter.LAND_DISPUTES)
            count(s, b, Counter.LAND_DISPUTES)
        }
        if (rng.chance(temper * ViolenceRates.FIGHT)) fight(s, ctx, rng, a, b, h.tile[a])
    }

    private fun raid(s: SimState, ctx: SimContext, rng: Rng, g: Int) {
        if (!lacksFood(s, g)) return
        val town = s.settlements[g]
        val target = targetOf(s, g)
        if (target < 0) return
        val count = first[g + 1] - first[g]
        var temper = 0f
        for (i in first[g] until first[g + 1]) temper += s.humans.traits[members[i] * TRAITS + Trait.TEMPER.ordinal]
        val guard = 1 / (1 + ViolenceRates.GUARDING * guardOf(s, s.settlements[target]))
        if (!rng.chance(ViolenceRates.RAID * temper / count * guard)) return

        val ours = fighters(s, ctx, g, attackers, attackPower)
        if (ours == 0) return
        val theirs = fighters(s, ctx, target, defenders, defencePower)
        var attack = 0.0
        for (i in 0 until ours) attack += attackPower[i]
        var defence = 0.0
        for (i in 0 until theirs) defence += defencePower[i]
        val home = s.settlements[target].home
        for (i in 0 until minOf(ours, theirs)) fight(s, ctx, rng, attackers[i], defenders[i], home)
        if (attack > defence) loot(s.settlements[target], town)
    }

    /** The nearest settlement in range that has food and is not trusted, -1 for none. */
    private fun targetOf(s: SimState, g: Int): Int {
        val town = s.settlements[g]
        var best = -1
        var nearest = ViolenceRates.RAID_RANGE + 1
        for (i in s.settlements.indices) {
            val other = s.settlements[i]
            if (i == g || other.stock[Good.FOOD.ordinal] < ViolenceRates.WORTH_RAIDING) continue
            val away = distance(s, town.home, other.home)
            // Trust is looked up last: a look-up by id allocates
            if (away >= nearest || (town.trust[other.id] ?: 0f) >= ViolenceRates.FRIENDS) continue
            best = i
            nearest = away
        }
        return best
    }

    /**
     * Writes the strongest adults of settlement [g] and their power into [slots] and [powers], the strongest first and in slot order
     * where they are equal, and returns how many there are.
     */
    private fun fighters(s: SimState, ctx: SimContext, g: Int, slots: IntArray, powers: FloatArray): Int {
        var count = 0
        for (i in first[g] until first[g + 1]) {
            val slot = members[i]
            if (!canFight(s, slot)) continue
            val power = powerOf(s, ctx, slot)
            var at = count
            while (at > 0 && powers[at - 1] < power) at--
            if (at == slots.size) continue
            if (count < slots.size) count++
            slots.copyInto(slots, at + 1, at, count - 1)
            powers.copyInto(powers, at + 1, at, count - 1)
            slots[at] = slot
            powers[at] = power
        }
        return count
    }

    private fun loot(from: Settlement, to: Settlement) {
        val food = Good.FOOD.ordinal
        val taken = from.stock[food] * ViolenceRates.LOOT
        from.stock[food] -= taken
        from.keptFood *= 1 - ViolenceRates.LOOT
        to.stock[food] += taken
    }

    /** `G` as for animals (spec 3.4): the day's best GUARD, or the highest wall near home. */
    private fun guardOf(s: SimState, town: Settlement): Float {
        val side = s.world.side
        val x = town.home % side
        val y = town.home / side
        val range = ViolenceRates.WALL_RANGE
        var guard = town.aid[Aid.GUARD.ordinal]
        for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
            for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) {
                val t = ny * side + nx
                if (s.world.siteType[t].toInt() == SiteType.WALL.ordinal) guard = maxOf(guard, s.world.siteLevel[t].toFloat())
            }
        }
        return guard
    }

    private fun fight(s: SimState, ctx: SimContext, rng: Rng, a: Int, b: Int, tile: Int) {
        val h = s.humans
        if (h.health[a] <= 0f || h.health[b] <= 0f) return
        val powerA = powerOf(s, ctx, a)
        val powerB = powerOf(s, ctx, b)
        val aWins = if (powerA == powerB) rng.chance(0.5f) else powerA > powerB
        val winner = if (aWins) a else b
        val loser = if (aWins) b else a
        val loss = minOf(ViolenceRates.MOST_LOSS, ViolenceRates.LOSS * maxOf(powerA, powerB) / minOf(powerA, powerB))
        hurt(s, ctx, loser, winner, loss, tile)
        hurt(s, ctx, winner, loser, loss / ViolenceRates.WINNER_SHARE, tile)
        ctx.signs.raise(tile, Phenomenon.VIOLENCE_SEEN.ordinal)
        moreViolence(s, townOf[a])
        if (townOf[b] != townOf[a]) moreViolence(s, townOf[b])
    }

    private fun hurt(s: SimState, ctx: SimContext, victim: Int, by: Int, loss: Float, tile: Int) {
        val h = s.humans
        h.hurt(victim, DeathCause.VIOLENCE, loss)
        ctx.events += SimEvent(
            s.tick,
            EventKind.INJURY,
            actor = h.id[victim],
            other = h.id[by],
            tile = tile,
            tag = DeathCause.VIOLENCE.name,
            actorName = h.name[victim],
            otherName = h.name[by],
        )
    }

    private fun moreViolence(s: SimState, g: Int) {
        if (g < 0) return
        val town = s.settlements[g]
        town.violenceRate = minOf(1f, town.violenceRate + ViolenceRates.PER_FIGHT / (first[g + 1] - first[g]))
    }

    /** `strength x body factor x (1 + ARM E)`. */
    private fun powerOf(s: SimState, ctx: SimContext, slot: Int): Float {
        val arms = if (knowsArms(s, slot)) parts.armsEffect(s, slot, ctx) else 0f
        val strength = s.humans.traits[slot * TRAITS + Trait.STRENGTH.ordinal]
        return maxOf(ViolenceRates.LEAST_POWER, strength * bodyFactor(s, slot) * (1 + arms))
    }

    private fun knowsArms(s: SimState, slot: Int): Boolean {
        for (node in armNodes) {
            if (s.humans.known[slot * KNOWN_WORDS + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L) return true
        }
        return false
    }

    private fun bodyFactor(s: SimState, slot: Int): Float {
        var years = (s.tick - s.humans.bornTick[slot]).toFloat() / Limits.DAYS_PER_YEAR
        if (s.humans.soul[slot] >= 0) years = minOf(years, ViolenceRates.PERPETUAL_YEARS)
        return with(ViolenceRates) {
            when {
                years < GROWN -> maxOf(0f, years / GROWN)
                years <= PRIME_END -> 1f
                years <= OLD -> 1 - (1 - OLD_STRENGTH) * (years - PRIME_END) / (OLD - PRIME_END)
                years <= OLDEST -> OLD_STRENGTH - (OLD_STRENGTH - OLDEST_STRENGTH) * (years - OLD) / (OLDEST - OLD)
                else -> OLDEST_STRENGTH
            }
        }
    }

    /** Grown, alive and not off the world. */
    private fun canFight(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0f &&
        s.humans.awayUntil[slot] <= s.tick &&
        s.tick - s.humans.bornTick[slot] >= ViolenceRates.ADULT_YEARS * Limits.DAYS_PER_YEAR

    /** Whether the settlement's people are, on average, hungrier than [ViolenceRates.HUNGRY]. */
    private fun lacksFood(s: SimState, g: Int): Boolean {
        val count = first[g + 1] - first[g]
        if (count == 0) return false
        var hunger = 0f
        for (i in first[g] until first[g + 1]) hunger += s.humans.needs[members[i] * NEEDS + Need.HUNGER.ordinal]
        return hunger / count > ViolenceRates.HUNGRY
    }

    private fun worksField(s: SimState, slot: Int): Boolean {
        val action = s.humans.doing[slot] - Instinct.entries.size
        return action >= 0 && s.tree.actions[action].mode == Mode.FARM
    }

    /** Everyone in the block of [tile] saw it, the two who quarrelled too. */
    private fun seen(s: SimState, tile: Int) {
        val block = blockOf(s, tile)
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.health[slot] > 0f && h.awayUntil[slot] <= s.tick && blockOf(s, h.tile[slot]) == block) {
                count(s, slot, Counter.DISPUTES_SEEN)
            }
        }
    }

    private fun count(s: SimState, slot: Int, counter: Counter) {
        val i = slot * Counter.entries.size + counter.ordinal
        if (s.humans.experience[i] < Short.MAX_VALUE) s.humans.experience[i]++
    }

    private fun groupPeople(s: SimState) {
        val h = s.humans
        first.fill(0)
        for (slot in 0 until h.count) {
            val town = if (h.settlement[slot] < 0 || h.health[slot] <= 0f) -1 else position(s.settlements, h.settlement[slot])
            townOf[slot] = town
            if (town >= 0) first[town + 1]++
        }
        for (g in 1..Limits.MAX_SETTLEMENTS) first[g] += first[g - 1]
        first.copyInto(next, endIndex = Limits.MAX_SETTLEMENTS)
        for (slot in 0 until h.count) if (townOf[slot] >= 0) members[next[townOf[slot]]++] = slot
    }

    /** The position of the settlement [id] in the list, which is in id order, or -1. */
    private fun position(towns: List<Settlement>, id: Int): Int {
        var low = 0
        var high = towns.size - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = towns[middle].id
            if (found == id) return middle
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    private fun countBlocks(s: SimState) {
        val h = s.humans
        val blocks = blocksAcross(s) * blocksAcross(s)
        if (blockNext.size != blocks) {
            blockFirst = IntArray(blocks + 1)
            blockNext = IntArray(blocks)
        }
        blockFirst.fill(0)
        for (slot in 0 until h.count) if (canFight(s, slot)) blockFirst[blockOf(s, h.tile[slot]) + 1]++
        for (b in 1..blocks) blockFirst[b] += blockFirst[b - 1]
        blockFirst.copyInto(blockNext, endIndex = blocks)
        for (slot in 0 until h.count) {
            if (!canFight(s, slot)) continue
            val at = blockNext[blockOf(s, h.tile[slot])]++
            neighbours[at] = slot
            place[slot] = at
        }
        blocksDone = true
    }

    private fun blocksAcross(s: SimState): Int = (s.world.side + Limits.BLOCK - 1) / Limits.BLOCK

    private fun blockOf(s: SimState, tile: Int): Int =
        tile / s.world.side / Limits.BLOCK * blocksAcross(s) + tile % s.world.side / Limits.BLOCK

    private fun distance(s: SimState, a: Int, b: Int): Int {
        val side = s.world.side
        return maxOf(kotlin.math.abs(a % side - b % side), kotlin.math.abs(a / side - b / side))
    }

    private companion object {
        const val TRAITS = 8
        const val NEEDS = 5
        const val KNOWN_WORDS = 6
    }
}
