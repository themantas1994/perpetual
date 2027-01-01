package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import java.lang.ref.WeakReference

/**
 * What the rules count and find out during one day: who lives in each settlement, what was done already, and the answers that are
 * kept so that a question costs the same however large a settlement is. All of it is read from the state or starts empty on each new
 * day, so nothing has to be saved. The arrays are reused: a day that is like the one before allocates nothing.
 *
 * With [keeps] false everything is read and worked out anew at each question, which tests use to check that keeping changes nothing.
 */
internal class Tally(private val keeps: Boolean = true) {
    private var state = WeakReference<SimState>(null)
    private var tick = -1
    private var people = -1
    private var towns = -1

    /** What was found out under another number is old. */
    var stamp = 0
        private set

    /** What was done on another day is over. */
    var day = 0
        private set

    /** The lists of members and animals made under another number are old. */
    var index = 0
        private set

    lateinit var tree: TreeFacts
        private set

    val jobs = JobMap()
    val animals = AnimalMap(this)
    val places = Places(this)
    val plants = PlantLists(this)

    /** What is kept that depends on who of a settlement is here. */
    private val ofThoseHere = ArrayList<Forgettable>()

    fun <T : Forgettable> whoIsHere(kept: T): T = kept.also { ofThoseHere += it }

    /** Someone of the settlement at [g] left the world or died today. */
    fun gone(g: Int) {
        for (i in 0 until ofThoseHere.size) ofThoseHere[i].forget(g)
    }

    /** Called at the start of every question and of every day of work. */
    fun begin(s: SimState) {
        val same = state.get() === s
        if (!same || tick != s.tick) {
            if (!same) {
                state = WeakReference(s)
                tree = TreeFacts(s.tree)
            }
            tick = s.tick
            day++
            renew(s)
            animals.notice(s, anew = true)
        } else if (people != s.humans.count || towns != s.settlements.size || animals.notice(s, anew = false)) {
            renew(s)
        } else if (!keeps) {
            forget()
        }
        jobs.sync(s, this)
    }

    /** Forgets all that was found out and read, for a world that was changed otherwise than by a rule. */
    fun forget() {
        stamp++
        index++
    }

    private fun renew(s: SimState) {
        people = s.humans.count
        towns = s.settlements.size
        stamp++
        index++
    }

    // ---- Settlements and their members: those of the settlement at position g are `slots` from `start[g]` until `start[g + 1]`

    private var membersAt = -1
    private var start = IntArray(1)
    private var next = IntArray(1)
    private var slots = IntArray(0)
    private var townOfSlot = IntArray(0)

    /** The settlement id of each slot, and of each settlement position, when the members were read. */
    private var idOfSlot = IntArray(0)
    private var townIds = IntArray(0)

    /** The position in `SimState.settlements` of the settlement [id], -1 for none. */
    fun position(s: SimState, id: Int): Int {
        var low = 0
        var high = s.settlements.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val found = s.settlements[middle].id
            if (found == id) return middle
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    /** The position of the settlement of the person, -1 for none. */
    fun townOf(s: SimState, slot: Int): Int {
        val id = s.humans.settlement[slot]
        if (id < 0) return -1
        // Most are where they were when the members were read, which saves the search
        readMembers(s)
        return if (idOfSlot[slot] == id) townOfSlot[slot] else position(s, id)
    }

    /** The id of the settlement at [g]. */
    fun townId(s: SimState, g: Int): Int {
        readMembers(s)
        return townIds[g]
    }

    /** How many live in the settlement at [g]. */
    fun members(s: SimState, g: Int): Int {
        readMembers(s)
        return start[g + 1] - start[g]
    }

    fun startOf(s: SimState, g: Int): Int {
        readMembers(s)
        return start[g]
    }

    fun slotAt(i: Int): Int = slots[i]

    /** Calls [with] for the slot of each member of the settlement at [g]. */
    inline fun forMembers(s: SimState, g: Int, with: (Int) -> Unit) {
        val from = startOf(s, g)
        for (i in from until from + members(s, g)) with(slotAt(i))
    }

    private fun readMembers(s: SimState) {
        if (membersAt == index) return
        membersAt = index
        val h = s.humans
        val count = s.settlements.size
        if (start.size < count + 1) {
            start = IntArray(count * 2 + 1)
            next = IntArray(count * 2 + 1)
            townIds = IntArray(count * 2 + 1)
        }
        for (g in 0 until count) townIds[g] = s.settlements[g].id
        if (slots.size < h.count) {
            val room = maxOf(h.count, minOf(Limits.MAX_HUMANS, h.count * 2))
            slots = IntArray(room)
            townOfSlot = IntArray(room)
            idOfSlot = IntArray(room)
        }
        start.fill(0, 0, count + 1)
        for (slot in 0 until h.count) {
            val id = h.settlement[slot]
            val g = if (id < 0) -1 else position(s, id)
            townOfSlot[slot] = g
            idOfSlot[slot] = id
            if (g >= 0) start[g + 1]++
        }
        for (g in 0 until count) start[g + 1] += start[g]
        start.copyInto(next, 0, 0, count)
        for (slot in 0 until h.count) if (townOfSlot[slot] >= 0) slots[next[townOfSlot[slot]]++] = slot
    }

    // ---- What was done today, by settlement and action, and by person

    private var doneDay = IntArray(0)
    private var doneBy = IntArray(0)

    fun isDone(s: SimState, g: Int, action: Int): Boolean {
        val i = g * tree.actionCount + action
        return i < doneDay.size && doneDay[i] == day && doneBy[i] == townId(s, g)
    }

    fun setDone(s: SimState, g: Int, action: Int) {
        val i = g * tree.actionCount + action
        if (i >= doneDay.size) {
            val room = s.settlements.size * tree.actionCount * 2
            doneDay = doneDay.copyOf(room)
            doneBy = doneBy.copyOf(room)
        }
        doneDay[i] = day
        doneBy[i] = townId(s, g)
    }

    // ---- Distances that people fetch from, of which there are only a few, numbered to index what is kept by them

    private val ranges = IntArray(RANGE_SLOTS)

    var rangeCount = 0
        private set

    private var lastSlot = 0

    fun rangeSlot(range: Int): Int {
        if (lastSlot < rangeCount && ranges[lastSlot] == range) return lastSlot
        for (i in 0 until rangeCount) {
            if (ranges[i] == range) {
                lastSlot = i
                return i
            }
        }
        if (rangeCount == RANGE_SLOTS) {
            rangeCount = 0
            stamp++
        }
        ranges[rangeCount] = range
        return rangeCount++
    }

    fun rangeAt(slot: Int): Int = ranges[slot]

    companion object {
        const val RANGE_SLOTS = 16
    }
}

/** Where in the tree the nodes and actions are that the rules ask about, found once for a tree. */
internal class TreeFacts(tree: TechTree) {
    val butcher = nodeOf(tree, "butcher")
    val sow = nodeOf(tree, "sowField")
    val sterilise = nodeOf(tree, "sterilise")

    /** By action index, what sets an action apart from the others of its mode. 0 for most. */
    val variant = IntArray(tree.actions.size) { Variant.of(tree.actions[it].id) }

    val actionCount = tree.actions.size

    private fun nodeOf(tree: TechTree, action: String): Int = tree.actions.firstOrNull { it.id == action }?.givenBy ?: -1
}

/** The numbers that [TreeFacts.variant] gives. Each is for one mode, so they may repeat. */
internal object Variant {
    const val FISH = 1
    const val GATHER = 1
    const val FERTILISE = 2
    const val COOK = 1
    const val PASTEURISE = 2
    const val STORE_FOOD = 1
    const val CARRY_WATER = 1
    const val TEND = 1
    const val CARRY_FIRE = 2
    const val LIGHT = 3
    const val WELL = 1
    const val CHANNEL = 2
    const val DESALT = 3
    const val OPERATE = 1
    const val WARD = 2
    const val VACCINATE = 1
    const val FORTIFY = 1
    const val KEEP_SEASONS = 1
    const val STEER = 2

    /** The five homes, from 1 the hut to 5 the tower. */
    private val homes = listOf("buildHut", "buildHouse", "buildStone", "pourConcrete", "buildTower")

    fun of(action: String): Int = when (action) {
        "fish" -> FISH
        "gatherSeed" -> GATHER
        "fertilise" -> FERTILISE
        "cook" -> COOK
        "pasteurise" -> PASTEURISE
        "storeFood" -> STORE_FOOD
        "carryWater" -> CARRY_WATER
        "tendFire" -> TEND
        "carryFire" -> CARRY_FIRE
        "light" -> LIGHT
        "digWell", "pump" -> WELL
        "channelWater" -> CHANNEL
        "desalt" -> DESALT
        "operate" -> OPERATE
        "ward" -> WARD
        "vaccinate" -> VACCINATE
        "fortify" -> FORTIFY
        "keepSeasons" -> KEEP_SEASONS
        "steerWeather" -> STEER
        else -> homes.indexOf(action) + 1
    }
}
