package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.effectiveWarmth
import java.lang.ref.WeakReference

/**
 * What a person's choice asks about everyone else: who lives where, who is near, what each settlement knows and lacks, and where
 * danger is. It is read from the state once a day, because asking for each person anew would cost far too much.
 *
 * `BehaviourSystem` reads it at the start of its day. Whoever asks [needFor] later that day gets the same view, and on a day that
 * has none yet the first question makes one. Nothing in it is needed on the next day, so nothing is saved.
 */
internal class Day {
    private var state = WeakReference<SimState>(null)
    private var tick = -1

    /** The settlements of this morning, in the order of their ids. A group is a position in this list. */
    var groups = 0
        private set
    private var towns = arrayOfNulls<Settlement>(0)
    private var lastGroup = -1

    /** By slot: the group, -1 for none. */
    var groupOf = IntArray(0)
        private set

    /** The members of group `g` are [members] from `memberStart[g]` until `memberStart[g + 1]`, in slot order. */
    var memberStart = IntArray(1)
        private set
    var members = IntArray(0)
        private set
    var adults = IntArray(0)
        private set

    /** Food that all of a group eat in a day. */
    var appetite = FloatArray(0)
        private set
    private var hunger = FloatArray(0)
    private var scribes = IntArray(0)

    /** Adults who can talk. */
    var talkers = IntArray(0)
        private set
    private var lowestHealth = FloatArray(0)

    /** By group: the nodes that at least one member knows. */
    var known = LongArray(0)
        private set
    private var toolFactors = FloatArray(0)
    private var machineFactors = FloatArray(0)

    /** By group and kind of reach: what is within reach of home. Worked out when it is first asked for. */
    private var homeTags = IntArray(0)
    private var homeTagsKnown = BooleanArray(0)

    /** By slot of the mother: her first child under 18. By slot of the child: her next. */
    var firstChild = IntArray(0)
        private set
    var nextChild = IntArray(0)
        private set

    /** By slot: whether a pregnancy or a small child keeps her near home. */
    var tied = BooleanArray(0)
        private set

    /** By slot: the health missing to the worst off of those they have a bond with, in the same settlement. */
    private var care = FloatArray(0)

    private var side = 0
    private var blocks = 0

    /** By block: the slot of the first person there. By slot: the next in the same block. */
    private var firstHere = IntArray(0)
    private var nextHere = IntArray(0)

    /** The danger of the day: hungry animals, and people who fought ([dangerSlot], -1 for an animal). The lists go by block. */
    private var firstDanger = IntArray(0)
    private var isNearDanger = BooleanArray(0)
    private var nextDanger = IntArray(0)
    private var dangerTile = IntArray(0)
    private var dangerSlot = IntArray(0)
    private var dangers = 0
    private val dangerous = BooleanArray(IDS)

    /** The answer to the last question about danger: whom it was about, where they stood, and the tile. */
    private var askedSlot = -1
    private var askedTile = -1
    private var askedDanger = -1

    /** What is within reach of the person asked about last, from their home and from where they stand (when that was looked at). */
    private var tagsSlot = -1
    private var tagsTile = -1
    private var tagsHome = 0
    private var tagsHere = 0
    private var tagsHereKnown = false

    /** By row of the map. */
    private var warmth = FloatArray(0)

    /** The tiles of channels, which are not in the tag for fresh water. */
    private var channels = IntArray(0)
    private var channelCount = 0

    fun isOf(s: SimState): Boolean = tick == s.tick && state.get() === s

    fun town(group: Int): Settlement = checkNotNull(towns[group])

    fun size(group: Int): Int = memberStart[group + 1] - memberStart[group]

    fun hungerOf(group: Int): Float = if (size(group) == 0) 0f else hunger[group] / size(group)

    fun knows(group: Int, node: Int): Boolean = node >= 0 && known[group * KNOWN_WORDS + (node ushr 6)] and (1L shl (node and 63)) != 0L

    fun toolFactor(slot: Int): Float = groupOf[slot].let { if (it < 0) 1f else toolFactors[it] }

    fun machineFactor(slot: Int): Float = groupOf[slot].let { if (it < 0) 1f else machineFactors[it] }

    fun read(s: SimState) {
        state = WeakReference(s)
        tick = s.tick
        tagsSlot = -1
        askedSlot = -1
        lastGroup = -1
        makeRoom(s)
        readTowns(s)
        readPeople(s)
        sortMembers(s)
        readDanger(s)
        readPatients(s)
        for (y in 0 until side) warmth[y] = effectiveWarmth(s, y * side)
        channelCount = 0
        val channel = SiteType.CHANNEL.ordinal.toByte()
        for (t in 0 until s.world.tiles) {
            if (s.world.siteType[t] != channel) continue
            if (channelCount == channels.size) channels = channels.copyOf(maxOf(64, 2 * channelCount))
            channels[channelCount++] = t
        }
    }

    private fun makeRoom(s: SimState) {
        val people = s.humans.count
        if (groupOf.size < people) {
            val room = minOf(Limits.MAX_HUMANS, maxOf(64, people * 2)).coerceAtLeast(people)
            groupOf = IntArray(room)
            members = IntArray(room)
            firstChild = IntArray(room)
            nextChild = IntArray(room)
            nextHere = IntArray(room)
            tied = BooleanArray(room)
            care = FloatArray(room)
        }
        if (side != s.world.side) {
            side = s.world.side
            blocks = (side + Limits.BLOCK - 1) / Limits.BLOCK
            firstHere = IntArray(blocks * blocks)
            firstDanger = IntArray(blocks * blocks)
            isNearDanger = BooleanArray(blocks * blocks)
            warmth = FloatArray(side)
        }
        if (towns.size < s.settlements.size) {
            val room = s.settlements.size * 2
            towns = arrayOfNulls(room)
            memberStart = IntArray(room + 1)
            adults = IntArray(room)
            appetite = FloatArray(room)
            hunger = FloatArray(room)
            scribes = IntArray(room)
            talkers = IntArray(room)
            lowestHealth = FloatArray(room)
            known = LongArray(room * KNOWN_WORDS)
            toolFactors = FloatArray(room)
            machineFactors = FloatArray(room)
            homeTags = IntArray(room * REACHES)
            homeTagsKnown = BooleanArray(room * REACHES)
        }
    }

    private fun readTowns(s: SimState) {
        towns.fill(null)
        groups = s.settlements.size
        for (g in 0 until groups) {
            val town = s.settlements[g]
            towns[g] = town
            toolFactors[g] = toolFactor(town.toolLevel)
            machineFactors[g] = machineFactor(town.aid[Aid.MACHINES.ordinal])
        }
        memberStart.fill(0)
        adults.fill(0, 0, groups)
        appetite.fill(0f, 0, groups)
        hunger.fill(0f, 0, groups)
        scribes.fill(0, 0, groups)
        talkers.fill(0, 0, groups)
        lowestHealth.fill(FULL, 0, groups)
        known.fill(0L, 0, groups * KNOWN_WORDS)
        homeTagsKnown.fill(false, 0, groups * REACHES)
    }

    /** Everyone alive goes into the lists of their block, their mother and their settlement. */
    private fun readPeople(s: SimState) {
        val h = s.humans
        val facts = factsOf(s.tree)
        firstHere.fill(-1)
        firstChild.fill(-1, 0, h.count)
        tied.fill(false, 0, h.count)
        for (slot in h.count - 1 downTo 0) {
            groupOf[slot] = -1
            if (h.health[slot] <= 0) continue
            val days = ageDays(s, slot)
            val adult = days >= BehaviourRates.ADULT_AGE * Limits.DAYS_PER_YEAR
            if (h.dueTick[slot] >= 0) tied[slot] = true
            if (!adult) {
                val mother = h.slotOf(h.mother[slot])
                if (mother >= 0) {
                    nextChild[slot] = firstChild[mother]
                    firstChild[mother] = slot
                    if (days < BehaviourRates.CHILD_YEARS * Limits.DAYS_PER_YEAR) tied[mother] = true
                }
            }
            if (h.awayUntil[slot] <= s.tick) {
                val block = blockOf(h.tile[slot])
                nextHere[slot] = firstHere[block]
                firstHere[block] = slot
            }
            val group = groupOfTown(h.settlement[slot])
            if (group < 0) continue
            groupOf[slot] = group
            memberStart[group + 1]++
            appetite[group] += portion(days)
            hunger[group] += h.needs[slot * NEEDS + Need.HUNGER.ordinal]
            lowestHealth[group] = minOf(lowestHealth[group], h.health[slot])
            val at = slot * KNOWN_WORDS
            for (w in 0 until KNOWN_WORDS) known[group * KNOWN_WORDS + w] = known[group * KNOWN_WORDS + w] or h.known[at + w]
            if (adult) {
                adults[group]++
                if (knows(h, slot, facts.talk)) talkers[group]++
                if (anyKnown(h.known, at, facts.modeNodes, Mode.RECORD.ordinal * KNOWN_WORDS)) scribes[group]++
            }
        }
    }

    private fun sortMembers(s: SimState) {
        for (g in 0 until groups) memberStart[g + 1] += memberStart[g]
        val all = memberStart[groups]
        // Each group is filled from its end, which leaves its start one place too far on
        for (slot in s.humans.count - 1 downTo 0) {
            val g = groupOf[slot]
            if (g >= 0) members[--memberStart[g + 1]] = slot
        }
        for (g in 0 until groups) memberStart[g] = memberStart[g + 1]
        memberStart[groups] = all
    }

    private fun readDanger(s: SimState) {
        firstDanger.fill(-1)
        isNearDanger.fill(false)
        dangers = 0
        for (i in s.animalSpecies.indices) {
            val species = s.animalSpecies[i]
            dangerous[species.id] = species.eatsAnimals.isNotEmpty() &&
                species.size >= BehaviourRates.DANGEROUS_SIZE &&
                species.habitat != Habitat.WATER
        }
        val a = s.animals
        for (slot in 0 until a.count) {
            if (a.energy[slot] >= BehaviourRates.HUNGRY_ANIMAL || !dangerous[a.species[slot].toInt() and 0xFF]) continue
            if (a.owner[slot] < 0 && a.health[slot] > 0) addDanger(a.tile[slot], -1)
        }
        val fighting = Instinct.FIGHT_BODY.ordinal.toShort()
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.doing[slot] == fighting && h.health[slot] > 0 && h.awayUntil[slot] <= s.tick) addDanger(h.tile[slot], slot)
        }
    }

    private fun addDanger(tile: TileIndex, slot: Int) {
        if (dangers == dangerTile.size) {
            val room = maxOf(64, 2 * dangers)
            dangerTile = dangerTile.copyOf(room)
            dangerSlot = dangerSlot.copyOf(room)
            nextDanger = nextDanger.copyOf(room)
        }
        dangerTile[dangers] = tile
        dangerSlot[dangers] = slot
        val block = blockOf(tile)
        nextDanger[dangers] = firstDanger[block]
        firstDanger[block] = dangers++
        forBlocksNear(tile, BehaviourRates.DANGER_RANGE) { isNearDanger[it] = true }
    }

    /** Those who are badly off tell the people they have a bond with. There are few, so few bonds are looked up. */
    private fun readPatients(s: SimState) {
        val h = s.humans
        care.fill(0f, 0, h.count)
        for (slot in 0 until h.count) {
            if (groupOf[slot] < 0 || h.health[slot] >= BehaviourRates.PATIENT_HEALTH) continue
            val bonds = s.minds[h.id[slot]]?.bonds ?: continue
            for (i in bonds.indices) {
                val friend = if (bonds[i].strength > 0) h.slotOf(bonds[i].other) else -1
                if (friend >= 0 && groupOf[friend] == groupOf[slot]) care[friend] = maxOf(care[friend], FULL - h.health[slot])
            }
        }
    }

    // ---- Questions

    fun warmthAt(tile: TileIndex): Float = warmth[tile / side]

    /** The health missing to the worst off whom this person cares about, or can heal. */
    fun careOf(s: SimState, slot: Int): Float {
        val g = groupOf[slot]
        val heals = g >= 0 && anyKnown(s.humans.known, slot * KNOWN_WORDS, factsOf(s.tree).modeNodes, Mode.TREAT.ordinal * KNOWN_WORDS)
        return if (heals) maxOf(care[slot], FULL - lowestHealth[g]) else care[slot]
    }

    fun shareOfScribes(group: Int): Float = if (adults[group] == 0) 0f else scribes[group].toFloat() / adults[group]

    fun hasChannelNear(tile: TileIndex, range: Int): Boolean {
        for (i in 0 until channelCount) if (distance(side, tile, channels[i]) <= range) return true
        return false
    }

    /** The tile of the nearest danger to this person within 3 tiles, -1 for none. */
    fun dangerNear(s: SimState, slot: Int): TileIndex {
        val here = s.humans.tile[slot]
        if (!isNearDanger[blockOf(here)]) return -1
        if (slot != askedSlot || here != askedTile) {
            askedSlot = slot
            askedTile = here
            askedDanger = lookForDanger(s, slot, here)
        }
        return askedDanger
    }

    private fun lookForDanger(s: SimState, slot: Int, here: TileIndex): TileIndex {
        var nearest = -1
        var least = BehaviourRates.DANGER_RANGE + 1
        forBlocksNear(here, BehaviourRates.DANGER_RANGE) { block ->
            var i = firstDanger[block]
            while (i >= 0) {
                val away = distance(side, here, dangerTile[i])
                if (away < least && isFeared(s, slot, dangerSlot[i])) {
                    least = away
                    nearest = dangerTile[i]
                }
                i = nextDanger[i]
            }
        }
        return nearest
    }

    /** An animal, or a fighter who does not live with them. */
    private fun isFeared(s: SimState, slot: Int, other: Int): Boolean {
        if (other < 0) return true
        val town = s.humans.settlement[slot]
        return other != slot && (town < 0 || s.humans.settlement[other] != town)
    }

    /** The home tile of this person's settlement if they are within 5 tiles of it, which counts as being there (spec 5.5), else -1. */
    fun homeNear(s: SimState, slot: Int): TileIndex {
        val g = groupOf[slot]
        if (g < 0) return -1
        val home = town(g).home
        return if (distance(side, s.humans.tile[slot], home) <= BehaviourRates.HOME_RANGE) home else -1
    }

    /** What is within reach of the home of a person who is near it, 0 for anyone else. */
    fun tagsAtHome(s: SimState, slot: Int, ctx: SimContext): Int {
        val g = groupOf[slot]
        val home = homeNear(s, slot)
        if (home < 0) return 0
        val reach = reachOf(s, slot)
        val at = g * REACHES + reachKind(reach)
        if (!homeTagsKnown[at]) {
            homeTags[at] = ctx.resources.mask(home, reach)
            homeTagsKnown[at] = true
        }
        return homeTags[at]
    }

    /** As `meetsNeeds` of spec 5.5. The look from the person's own tile is costly and seldom needed, so it comes last. */
    fun hasInReach(needs: IntArray, s: SimState, slot: Int, ctx: SimContext): Boolean {
        if (needs.isEmpty()) return true
        val here = s.humans.tile[slot]
        if (slot != tagsSlot || here != tagsTile) {
            tagsSlot = slot
            tagsTile = here
            tagsHome = tagsAtHome(s, slot, ctx)
            tagsHereKnown = false
        }
        if (meets(needs, tagsHome)) return true
        if (!tagsHereKnown) {
            tagsHere = tagsHome or ctx.resources.mask(here, reachOf(s, slot))
            tagsHereKnown = true
        }
        return meets(needs, tagsHere)
    }

    /** Whether someone else is in the same block. */
    fun hasCompany(tile: TileIndex, slot: Int): Boolean {
        val first = firstHere[blockOf(tile)]
        return first >= 0 && (first != slot || nextHere[slot] >= 0)
    }

    /** How many people near this one could learn something from them now, up to [BehaviourRates.MOST_PUPILS] (spec 4.5, 5.7). */
    fun pupilsOf(s: SimState, slot: Int, ctx: SimContext): Int {
        val h = s.humans
        val facts = factsOf(s.tree)
        // Without signs or speech nobody can be taught
        if (!anyKnown(h.known, slot * KNOWN_WORDS, facts.purposeNodes, Purpose.TEACH.ordinal * KNOWN_WORDS)) return 0
        val here = h.tile[slot]
        val own = blockOf(here)
        var tags = 0
        var tagsKnown = false
        var pupils = 0
        var looks = BehaviourRates.PUPILS_LOOKED_AT
        forBlocksNear(here, BehaviourRates.PUPIL_RANGE) { block ->
            // In their own block people begin with whoever comes after them, so that a crowd does not all look at the same few
            var other = if (block == own) nextHere[slot] else firstHere[block]
            var wrapped = block != own
            while (looks > 0 && pupils < BehaviourRates.MOST_PUPILS) {
                if (other < 0) {
                    if (wrapped) break
                    wrapped = true
                    other = firstHere[block]
                }
                if (other == slot || other < 0) break
                if (distance(side, here, h.tile[other]) <= BehaviourRates.PUPIL_RANGE && h.health[other] > 0) {
                    looks--
                    if (!tagsKnown) tags = tagsAtHome(s, slot, ctx) or ctx.resources.mask(here, reachOf(s, slot))
                    tagsKnown = true
                    if (couldLearn(s, facts, slot, other, tags)) pupils++
                }
                other = nextHere[other]
            }
        }
        return pupils
    }

    private fun couldLearn(s: SimState, facts: TreeFacts, teacher: Int, pupil: Int, tags: Int): Boolean {
        val known = s.humans.known
        val at = pupil * KNOWN_WORDS
        val speech = knows(s.humans, teacher, facts.talk) && knows(s.humans, pupil, facts.talk)
        val years = ageDays(s, pupil) / Limits.DAYS_PER_YEAR
        for (w in 0 until KNOWN_WORDS) {
            var news = known[teacher * KNOWN_WORDS + w] and known[at + w].inv()
            while (news != 0L) {
                val node = s.tree.nodes[w * 64 + news.countTrailingZeroBits()]
                news = news and (news - 1)
                if ((node.visible || speech) && years >= node.minAge && facts.isReadyFor(known, at, node.index) &&
                    meets(node.needs, tags)
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun blockOf(tile: TileIndex): Int = tile / side / Limits.BLOCK * blocks + tile % side / Limits.BLOCK

    /** The blocks that have a tile within [range] of [tile]. */
    private inline fun forBlocksNear(tile: TileIndex, range: Int, action: (Int) -> Unit) {
        val x = tile % side
        val y = tile / side
        for (by in maxOf(0, y - range) / Limits.BLOCK..minOf(side - 1, y + range) / Limits.BLOCK) {
            for (bx in maxOf(0, x - range) / Limits.BLOCK..minOf(side - 1, x + range) / Limits.BLOCK) action(by * blocks + bx)
        }
    }

    private fun groupOfTown(id: Int): Int {
        if (id < 0) return -1
        // Neighbours in the arrays often live together
        if (lastGroup >= 0 && town(lastGroup).id == id) return lastGroup
        return searchTown(id).also { lastGroup = it }
    }

    private fun searchTown(id: Int): Int {
        var low = 0
        var high = groups - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = town(middle).id
            if (found == id) return middle
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    private companion object {
        const val FULL = 100f
        const val IDS = 256
        const val REACHES = 5

        fun reachKind(reach: Int): Int = when (reach) {
            BehaviourRates.REACH_ON_FOOT -> 0
            BehaviourRates.REACH_WHEEL -> 1
            BehaviourRates.REACH_SHIP -> 2
            BehaviourRates.REACH_RAILWAY -> 3
            else -> 4
        }
    }
}

internal const val NEEDS = 5

/** The food that one person of this age eats in a day (spec 4.3). */
internal fun portion(ageDays: Int): Float {
    val years = ageDays / Limits.DAYS_PER_YEAR
    return if (years >= BehaviourRates.CHILD_EATS_UNTIL) 1f else BehaviourRates.CHILD_FOOD + BehaviourRates.CHILD_FOOD_PER_YEAR * years
}

/** One for each thread, so that two worlds that run at once never see each other's day. */
private val daysByThread = ThreadLocal<Day>()

internal fun ownDay(): Day = daysByThread.get() ?: Day().also { daysByThread.set(it) }

/** The view of today, made now if there is none. */
internal fun dayOf(s: SimState): Day = ownDay().also { if (!it.isOf(s)) it.read(s) }
