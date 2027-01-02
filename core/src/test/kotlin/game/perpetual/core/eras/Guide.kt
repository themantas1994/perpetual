package game.perpetual.core.eras

import game.perpetual.core.behaviour.ModeRule
import game.perpetual.core.behaviour.bestAction
import game.perpetual.core.behaviour.canDo
import game.perpetual.core.behaviour.craftModes
import game.perpetual.core.behaviour.lifeModes
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.HumanPatch
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.Trait
import game.perpetual.core.knowledge.NodeRules
import game.perpetual.core.knowledge.lookAround
import game.perpetual.core.knowledge.meetsNeeds

/**
 * What the test does between the ticks of the real [Lab.simulation]. It looks at what each scholar could find next and supplies the
 * exposures that those nodes ask for (spec 5.2). It gives no node: the game's own systems do all finding out and teaching.
 *
 * Supplied through the player's commands: the people, their health and food, their place, the fires, the stores, and in one case
 * ([leaveTheBetterOnes]) the forgetting of a node. Written into the state, as no command does it:
 * - the signs of the phenomena that a next node asks for;
 * - the counters of experience that a next node asks for, whether or not the game ever counted them;
 * - the days of an action that a next node asks for, beyond the days that the game itself counted;
 * - the plan of a day (purpose, action, place), which `BehaviourSystem` then carries out, or replaces on a planning day.
 */
internal class Guide(private val lab: Lab) {
    private val s = lab.state
    private val tree = s.tree
    private val h = s.humans
    private val rules = NodeRules(tree)
    private val modes: Map<Mode, ModeRule> = lifeModes + craftModes
    private val counters = Counter.entries.size
    private val deeds = Instinct.entries.size + tree.actions.size

    /** What is kept of each scholar: what was last seen or written of their counters, and the work that they were sent to. */
    inner class Scholar(val id: Int) {
        val experience = IntArray(counters)
        val did = IntArray(deeds)
        var job = -1
        var days = 0
        var next = 0
        var toured = false
    }

    val scholars = ArrayList<Scholar>()

    /** The places in `Humans.did` that some node asks about. */
    private val asked: IntArray = tree.nodes.flatMap { node -> node.exposure.filterIsInstance<Exposure.Did>().map { it.index } }
        .distinct().sorted().toIntArray()

    /** By place in `Humans.did`: the days that the game itself counted, on all scholars. */
    val realDeeds = LongArray(deeds)

    /** By [Counter]: what the game itself counted, on all scholars. */
    val realCounts = LongArray(counters)

    /** By place in `Humans.did` and by [Counter]: what this guide wrote on top. */
    val suppliedDeeds = LongArray(deeds)
    val suppliedCounts = LongArray(counters)
    val suppliedPhenomena = BooleanArray(tree.phenomena.size)

    /** The actions that some node counts the days of and that the game never did. */
    fun neverDone(): List<String> = asked.filter { realDeeds[it] == 0L }.map { "${name(it)} (found nothing to do on ${idle[it]} days)" }

    /** How many actions some node counts the days of. */
    val askedDeeds: Int get() = asked.size

    /** By place in `Humans.did`: days on which someone who could do it found nothing to do. */
    val idle = IntArray(deeds)

    /** The nodes that a scholar was made to forget, to go an old way once. */
    val forgotten = ArrayList<String>()

    /** How often the land has been laid out. */
    var moves = 0
        private set

    /** The kinds of upkeep that someone has been sent to today. */
    private val running = HashSet<Mode>()

    private var town = -1
    private var patient = -1
    private val neighbours = IntArray(NEIGHBOURS) { -1 }
    private var placed = 0

    init {
        repeat(SCHOLARS) { enrol() }
        patient = place(lab.tile(Lab.HOME_X - 1, Lab.HOME_Y + 1))
    }

    private fun place(at: Int): Int {
        val sex = if (placed++ % 2 == 0) Sex.F else Sex.M
        val id = lab.ok(Command.PlaceHuman(at, sex, START_AGE, perpetual = false))
        // No children, so that the village stays as small as it began
        val traits = mapOf(Trait.CURIOSITY to 1f, Trait.MEMORY to 1f, Trait.FERTILITY to 0f)
        lab.ok(Command.EditHuman(id, HumanPatch(traits = traits)))
        return id
    }

    private fun enrol() {
        scholars += Scholar(place(lab.home))
    }

    fun name(deed: Int): String =
        if (deed < Instinct.entries.size) Instinct.entries[deed].name.lowercase() else tree.actions[deed - Instinct.entries.size].id

    /** What keeps [node] from being found: for the first scholar who knows what comes before it, what of it they lack. */
    fun why(node: TechNode): String {
        val scholar = scholars.firstOrNull { isNext(h.slotOf(it.id), node) }
            ?: return "no one scholar knows all that comes before it"
        val slot = h.slotOf(scholar.id)
        // Of land and deposits it is not told which one is lacking
        val lacks = node.exposure.filter {
            when (it) {
                is Exposure.PhenomenonSeen -> h.phenomena[slot] and (1L shl it.index) == 0L
                is Exposure.Experience -> false
                is Exposure.Did -> h.did[slot * deeds + it.index] < it.atLeast
                is Exposure.MaterialSeen, is Exposure.DepositSeen -> !rules.isExposed(h, slot, node.index)
            }
        }.map {
            when (it) {
                is Exposure.PhenomenonSeen -> tree.phenomena[it.index]
                is Exposure.Did -> "did:" + name(it.index)
                is Exposure.DepositSeen -> "deposit ${it.anyOf}"
                is Exposure.MaterialSeen -> "material ${it.min}"
                is Exposure.Experience -> Counter.entries[it.index].name
            }
        }
        val exposed = rules.isExposed(h, slot, node.index)
        val inReach = meetsNeeds(s, slot, node, lab.simulation.context)
        return "exposed=$exposed lacks=$lacks resourcesInReach=$inReach"
    }

    /** Before each tick. */
    fun beforeTick() {
        // Whoever died is replaced by someone who knows nothing
        if (scholars.removeAll { h.slotOf(it.id) < 0 }) while (scholars.size < SCHOLARS) enrol()
        town = scholars.firstNotNullOfOrNull { s.settlement(h.settlement[h.slotOf(it.id)])?.id } ?: -1
        // The land is laid out around their home once they have made one, and again if they move it
        val home = s.settlement(town)?.home
        if (home != null && (lab.quarry.isEmpty() || home != lab.home)) {
            lab.furnish(home)
            lab.tend(town)
            moves++
            for (scholar in scholars) scholar.toured = false
        }
        if (lab.quarry.isEmpty()) return
        lookAfterNeighbours()
        if (s.tick % TEND_EVERY == 0) {
            lab.tend(town)
            for (id in neighbours) s.settlement(h.settlement[h.slotOf(id)])?.let { if (it.id != town) lab.stock(it.id) }
            nursePatient()
        }
        running.clear()
        for (scholar in scholars) {
            lookAfter(scholar)
            count(scholar)
            supply(scholar)
            sendToWork(scholar)
        }
    }

    /** Someone wounded, for the healers to work on. */
    private fun nursePatient() {
        if (h.slotOf(patient) < 0) patient = place(lab.home)
        lab.ok(Command.Heal(patient))
        lab.ok(Command.EditHuman(patient, HumanPatch(wound = WOUND)))
    }

    /** A second, small village a few days' walk away: trade needs one. */
    private fun lookAfterNeighbours() {
        for (i in neighbours.indices) {
            if (h.slotOf(neighbours[i]) < 0) neighbours[i] = place(lab.home + NEIGHBOURS_AWAY * Lab.SIDE + i)
            lab.ok(Command.Heal(neighbours[i]))
        }
    }

    private fun lookAfter(scholar: Scholar) {
        val slot = h.slotOf(scholar.id)
        // A little hunger, so that they eat from the store each day as people do
        val needs = Need.entries.associateWith { if (it == Need.HUNGER) HUNGRY else 0f }
        // Healed of every hurt and sickness, so that no scholar is lost with what they know
        lab.ok(Command.Heal(scholar.id))
        lab.ok(Command.EditHuman(scholar.id, HumanPatch(needs = needs)))
        if (!scholar.toured) {
            tour(slot)
            scholar.toured = true
        }
    }

    /** They walk over one tile of every material, and see and handle it. */
    private fun tour(slot: Int) {
        val from = h.tile[slot]
        for (tile in lab.quarry) {
            lab.ok(Command.EditHuman(h.id[slot], HumanPatch(tile = tile)))
            lookAround(s, slot)
        }
        lab.ok(Command.EditHuman(h.id[slot], HumanPatch(tile = from)))
    }

    /** Notes what the game has added to their counters since yesterday. */
    private fun count(scholar: Scholar) {
        val slot = h.slotOf(scholar.id)
        for (c in 0 until counters) {
            val now = h.experience[slot * counters + c].toInt()
            realCounts[c] += (now - scholar.experience[c]).coerceAtLeast(0).toLong()
            scholar.experience[c] = now
        }
        for (d in 0 until deeds) {
            val now = h.did[slot * deeds + d].toInt()
            realDeeds[d] += (now - scholar.did[d]).coerceAtLeast(0).toLong()
            scholar.did[d] = now
        }
    }

    private fun isNext(slot: Int, node: TechNode): Boolean =
        rules.isNext(h, slot, node.index) && s.tick - h.bornTick[slot] >= rules.minAgeDays[node.index]

    private fun supply(scholar: Scholar) {
        val slot = h.slotOf(scholar.id)
        for (node in tree.nodes) {
            if (!isNext(slot, node)) continue
            for (exposure in node.exposure) {
                when (exposure) {
                    is Exposure.PhenomenonSeen -> if (h.phenomena[slot] and (1L shl exposure.index) == 0L) {
                        lab.simulation.context.signs.raise(h.tile[slot], exposure.index)
                        suppliedPhenomena[exposure.index] = true
                    }

                    is Exposure.Experience -> supplyCount(scholar, slot, exposure)

                    is Exposure.Did -> supplyDeed(scholar, slot, exposure)

                    // Seen and handled on the tour
                    is Exposure.MaterialSeen, is Exposure.DepositSeen -> Unit
                }
            }
        }
    }

    private fun supplyCount(scholar: Scholar, slot: Int, asked: Exposure.Experience) {
        val counter = Counter.entries[asked.index]
        val inDays = counter == Counter.GROUP_YEARS || counter == Counter.CROWDED_LIVING
        val least = if (inDays) asked.atLeast * Limits.DAYS_PER_YEAR else asked.atLeast
        val at = slot * counters + asked.index
        if (h.experience[at] >= least) return
        suppliedCounts[asked.index] += (least - h.experience[at]).toLong()
        h.experience[at] = least.toShort()
        scholar.experience[asked.index] = least
    }

    /** Days of work are added only to what the game has counted at least once by itself, for someone who can do it now. */
    private fun supplyDeed(scholar: Scholar, slot: Int, asked: Exposure.Did) {
        val at = slot * deeds + asked.index
        if (h.did[at] >= asked.atLeast || realDeeds[asked.index] == 0L || !isAble(slot, asked.index)) return
        suppliedDeeds[asked.index] += (asked.atLeast - h.did[at]).toLong()
        h.did[at] = asked.atLeast.toShort()
        scholar.did[asked.index] = asked.atLeast
    }

    private fun isAble(slot: Int, deed: Int): Boolean =
        deed < Instinct.entries.size || canDo(s, slot, tree.actions[deed - Instinct.entries.size], lab.simulation.context)

    /**
     * Sends them to work that nobody has done yet and that some node counts. The game does the work, if it can: only the choice of
     * work and the place to start from are made here.
     */
    private fun sendToWork(scholar: Scholar) {
        val slot = h.slotOf(scholar.id)
        if (scholar.job >= 0 && (realDeeds[scholar.job] > 0L || scholar.days >= JOB_DAYS || !isAble(slot, scholar.job))) {
            stopWork(scholar, slot)
        }
        // A boat or a cart is counted only while it is the best that they have, so it is tried as soon as they learn it
        val vehicle = asked.firstOrNull { realDeeds[it] == 0L && isVehicle(it) && isAble(slot, it) }
        if (vehicle != null && vehicle != scholar.job && (isBest(slot, vehicle) || leaveTheBetterOnes(slot, vehicle))) {
            scholar.job = vehicle
            scholar.days = 0
        }
        if (scholar.job < 0) {
            for (i in asked.indices) {
                val deed = asked[(scholar.next + i) % asked.size]
                if (realDeeds[deed] > 0L || isVehicle(deed) || !isAble(slot, deed)) continue
                scholar.job = deed
                scholar.days = 0
                scholar.next = (scholar.next + i + 1) % asked.size
                break
            }
        }
        if (scholar.job >= 0) {
            direct(slot, scholar.job, scholar.days)
            scholar.days++
        } else {
            helpOut(slot)
        }
    }

    /**
     * With no work left to try: the first who can keeps the machines running and another the power, as some work of others needs
     * both from the day before. The rest pass on what they know, with the best way of teaching that they have.
     */
    private fun helpOut(slot: Int) {
        for (mode in UPKEEP) {
            if (mode !in running && work(slot) { it.mode == mode }) {
                running += mode
                return
            }
        }
        work(slot) { it.serves == Purpose.TEACH }
    }

    /** Sends them to the best action that [fits] and that they can do. Of equals the later one: `talk` says more than `signal`. */
    private inline fun work(slot: Int, fits: (ActionDef) -> Boolean): Boolean {
        var best: ActionDef? = null
        var target = -1
        for (a in tree.actions) {
            if (!fits(a) || a.tier < (best?.tier ?: 0) || !canDo(s, slot, a, lab.simulation.context)) continue
            val at = checkNotNull(modes[a.mode]).target(s, slot, a, lab.simulation.context)
            if (at >= 0) {
                best = a
                target = at
            }
        }
        val a = best ?: return false
        plan(slot, a.serves, a.index, target)
        return true
    }

    /** A way of travel that makes it faster or goes over water. The game counts a day of it only on a journey. */
    private fun isVehicle(deed: Int): Boolean {
        if (deed < Instinct.entries.size) return false
        val a = tree.actions[deed - Instinct.entries.size]
        return a.serves == Purpose.TRAVEL && (a.mode == Mode.CROSS_WATER || a.mode == Mode.MOVE_FAST)
    }

    private fun isBest(slot: Int, deed: Int): Boolean {
        val a = tree.actions[deed - Instinct.entries.size]
        return bestAction(s, slot, a.mode, lab.simulation.context, afloat = false) == a.index
    }

    /**
     * If all who could go this way have a better one, the first of them to come forgets what gives the better ones, by the player's
     * command, and goes the old way. The others teach them again afterwards. True if they did.
     */
    private fun leaveTheBetterOnes(slot: Int, vehicle: Int): Boolean {
        if (scholars.any { isAble(h.slotOf(it.id), vehicle) && isBest(h.slotOf(it.id), vehicle) }) return false
        val mode = tree.actions[vehicle - Instinct.entries.size].mode
        while (!isBest(slot, vehicle)) {
            val better = bestAction(s, slot, mode, lab.simulation.context, afloat = false)
            if (better < 0) return false
            lab.ok(Command.ForgetNode(h.id[slot], tree.actions[better].givenBy))
            forgotten += tree.nodes[tree.actions[better].givenBy].id
        }
        return true
    }

    private fun stopWork(scholar: Scholar, slot: Int) {
        scholar.job = -1
        h.purpose[slot] = -1
        lab.ok(Command.EditHuman(scholar.id, HumanPatch(tile = lab.home)))
    }

    private fun direct(slot: Int, deed: Int, day: Int) {
        if (deed < Instinct.entries.size) {
            when (Instinct.entries[deed]) {
                // A fire under their feet, far from the village
                Instinct.FLEE -> if (day == 0) {
                    lab.scrub(lab.tile(WILD_X, WILD_Y))
                    lab.ok(Command.EditHuman(h.id[slot], HumanPatch(tile = lab.tile(WILD_X, WILD_Y))))
                    lab.simulation.apply(Command.Disaster(DisasterKind.FIRE, lab.tile(WILD_X, WILD_Y), 1))
                }

                Instinct.SHELTER_NATURAL -> plan(slot, Purpose.SHELTER, -1, h.tile[slot])

                // The others happen by themselves or are not asked for by this tree
                else -> Unit
            }
            return
        }
        val a = tree.actions[deed - Instinct.entries.size]
        if (isVehicle(deed)) {
            // A journey over the wide water, or a long way over land. The game takes their best boat or cart
            val from: Int
            val to: Int
            if (a.mode == Mode.CROSS_WATER) {
                from = lab.tile(Lab.WIDE_X + Lab.WIDE, lab.home / Lab.SIDE)
                to = lab.tile(Lab.WIDE_X - 3, lab.home / Lab.SIDE)
            } else {
                from = lab.home
                to = lab.home - FAR * Lab.SIDE
            }
            lab.ok(Command.EditHuman(h.id[slot], HumanPatch(tile = from)))
            plan(slot, Purpose.TRAVEL, -1, to)
            return
        }
        val target = checkNotNull(modes[a.mode]).target(s, slot, a, lab.simulation.context)
        if (target < 0) {
            idle[deed]++
        } else {
            plan(slot, a.serves, a.index, target)
        }
    }

    /** What `BehaviourSystem` would have planned itself. It still plans anew on every third day, and then the day is lost. */
    private fun plan(slot: Int, purpose: Purpose, action: Int, target: Int) {
        h.purpose[slot] = purpose.ordinal.toByte()
        h.action[slot] = action.toShort()
        h.target[slot] = target
        h.workLeft[slot] = 1f
    }

    private companion object {
        const val SCHOLARS = 12
        const val START_AGE = 20f
        const val NEIGHBOURS = 3
        const val NEIGHBOURS_AWAY = 12
        const val HUNGRY = 20f
        const val WOUND = 40f
        const val TEND_EVERY = 30
        const val JOB_DAYS = 6
        const val WILD_X = 100
        const val WILD_Y = 30
        const val FAR = 60
        val UPKEEP = listOf(Mode.MACHINE, Mode.ELECTRIC)
    }
}
