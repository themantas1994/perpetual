package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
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
    private var blocks = Blocks(0)
    val dangers = Dangers()
    val neighbours = Neighbours()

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
    private var byChannel = BooleanArray(0)

    private var grounds = BooleanArray(0)
    private var groundKnown = BooleanArray(0)

    /** By group: the home that its ground was looked at for, and the water of the map then. */
    private var groundHome = IntArray(0)
    private var water = ByteArray(0)
    private var bridges = 0
    private val groundQueue = IntArray(ACROSS * ACROSS)

    /** Whether [tile] is within 5 tiles of the home of [group] and joined to it by a way on foot that stays within 5. */
    fun isOnHomeGround(s: SimState, group: Int, tile: TileIndex): Boolean {
        val home = town(group).home
        if (distance(side, tile, home) > BehaviourRates.HOME_RANGE) return false
        if (!groundKnown[group]) walkHome(s, group, home)
        return grounds[group * ACROSS * ACROSS + placeOf(home, tile)]
    }

    private fun placeOf(home: TileIndex, t: TileIndex): Int =
        (t / side - home / side + BehaviourRates.HOME_RANGE) * ACROSS + t % side - home % side + BehaviourRates.HOME_RANGE

    private fun walkHome(s: SimState, group: Int, home: TileIndex) {
        groundKnown[group] = true
        groundHome[group] = home
        val first = group * ACROSS * ACROSS
        grounds.fill(false, first, first + ACROSS * ACROSS)
        grounds[first + placeOf(home, home)] = true
        groundQueue[0] = home
        var next = 0
        var met = 1
        while (next < met) {
            val here = groundQueue[next++]
            forTilesNear(side, here, 1) { t ->
                if (distance(side, t, home) <= BehaviourRates.HOME_RANGE && !grounds[first + placeOf(home, t)] &&
                    isStepOnFoot(s, here, t)
                ) {
                    grounds[first + placeOf(home, t)] = true
                    groundQueue[met++] = t
                }
            }
        }
    }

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
        makeRoom(s)
        readTowns(s)
        readPeople(s)
        sortMembers(s)
        neighbours.read(s, blocks)
        dangers.read(s, blocks)
        readPatients(s)
        for (y in 0 until side) warmth[y] = effectiveWarmth(s, y * side)
        val hadChannels = channelCount > 0
        channelCount = 0
        val channel = SiteType.CHANNEL.ordinal.toByte()
        val bridge = SiteType.BRIDGE.ordinal.toByte()
        var sameLand = water.size == s.world.tiles
        if (!sameLand) water = ByteArray(s.world.tiles)
        for (t in 0 until s.world.tiles) {
            val dry: Byte = if (s.world.water[t].toInt() == 0 || s.world.siteType[t] == bridge) 1 else 0
            if (water[t] != dry) {
                water[t] = dry
                sameLand = false
            }
            if (s.world.siteType[t] != channel) continue
            if (channelCount == channels.size) channels = channels.copyOf(maxOf(64, 2 * channelCount))
            channels[channelCount++] = t
        }
        if (!sameLand) groundKnown.fill(false)
        if (byChannel.size != s.world.tiles) {
            byChannel = BooleanArray(s.world.tiles)
        } else if (hadChannels) {
            byChannel.fill(false)
        }
        for (i in 0 until channelCount) {
            val x = channels[i] % side
            val y = channels[i] / side
            val range = BehaviourRates.WATER_RANGE
            val left = maxOf(0, x - range)
            val right = minOf(side - 1, x + range)
            for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) byChannel.fill(true, ny * side + left, ny * side + right + 1)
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
            tied = BooleanArray(room)
            care = FloatArray(room)
        }
        if (side != s.world.side) {
            side = s.world.side
            blocks = Blocks(side)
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
            grounds = BooleanArray(room * ACROSS * ACROSS)
            groundKnown = BooleanArray(room)
            groundHome = IntArray(room) { -1 }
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
        listIds()
        memberStart.fill(0)
        adults.fill(0, 0, groups)
        appetite.fill(0f, 0, groups)
        hunger.fill(0f, 0, groups)
        scribes.fill(0, 0, groups)
        talkers.fill(0, 0, groups)
        lowestHealth.fill(FULL, 0, groups)
        known.fill(0L, 0, groups * KNOWN_WORDS)
        homeTagsKnown.fill(false, 0, groups * REACHES)
        for (g in 0 until groups) if (groundHome[g] != town(g).home) groundKnown[g] = false
    }

    /** Everyone alive goes into the lists of their mother and their settlement. */
    private fun readPeople(s: SimState) {
        val h = s.humans
        val facts = factsOf(s.tree)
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

    /** Whether a channel is within 5 tiles. */
    fun hasChannelNear(tile: TileIndex): Boolean = channelCount > 0 && byChannel[tile]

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

    /** All that is within reach of a person: of their home while they are near it, and of where they stand. */
    fun tagsOf(s: SimState, slot: Int, ctx: SimContext): Int {
        lookFrom(s, slot, ctx)
        if (!tagsHereKnown) {
            tagsHere = tagsHome or ctx.resources.mask(tagsTile, reachOf(s, slot))
            tagsHereKnown = true
        }
        return tagsHere
    }

    private fun lookFrom(s: SimState, slot: Int, ctx: SimContext) {
        val here = s.humans.tile[slot]
        if (slot == tagsSlot && here == tagsTile) return
        tagsSlot = slot
        tagsTile = here
        tagsHome = tagsAtHome(s, slot, ctx)
        tagsHereKnown = false
    }

    /** As `meetsNeeds` of spec 5.5. The look from the person's own tile is costly and seldom needed, so it comes last. */
    fun hasInReach(needs: IntArray, s: SimState, slot: Int, ctx: SimContext): Boolean {
        if (needs.isEmpty()) return true
        lookFrom(s, slot, ctx)
        return meets(needs, tagsHome) || meets(needs, tagsOf(s, slot, ctx))
    }

    /** The ids and the groups of today's settlements, each at the first free place from where its id leads. */
    private var idAt = IntArray(0)
    private var groupAt = IntArray(0)

    private fun listIds() {
        var size = 64
        while (size < groups * 4) size *= 2
        if (idAt.size != size) {
            idAt = IntArray(size)
            groupAt = IntArray(size)
        }
        idAt.fill(-1)
        for (g in 0 until groups) {
            var i = town(g).id * SPREAD ushr 7 and size - 1
            while (idAt[i] >= 0) i = i + 1 and size - 1
            idAt[i] = town(g).id
            groupAt[i] = g
        }
    }

    private fun groupOfTown(id: Int): Int {
        if (id < 0) return -1
        val last = idAt.size - 1
        var i = id * SPREAD ushr 7 and last
        while (idAt[i] != id) {
            if (idAt[i] < 0) return -1
            i = i + 1 and last
        }
        return groupAt[i]
    }

    private companion object {
        const val FULL = 100f
        const val REACHES = 5
        const val SPREAD = -0x61c88647
        const val ACROSS = 2 * BehaviourRates.HOME_RANGE + 1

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
