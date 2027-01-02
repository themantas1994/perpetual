package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.knowledge.NextNodes
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.WorldRates

/**
 * What the rules count and remember during one day, so that a question costs the same however many people there are. All of it is
 * read from the state or starts empty on a new day, so nothing has to be saved. A settlement is named by its position in
 * `settlements`.
 *
 * The arrays are made once and used again. With [keeps] false every answer that can be looked up anew is, which a test uses to show
 * that keeping it changes nothing.
 */
internal class CraftDay(val keeps: Boolean = true) {
    private var state: SimState? = null
    private var tick = -1
    private var towns = -1
    private var people = -1
    lateinit var facts: CraftFacts
        private set

    /** A bit per action that was done today, [ACTION_WORDS] longs for each settlement. */
    private val done = LongArray(TOWNS * ACTION_WORDS)

    // Where settlements stand, by the low bits of their ids
    private val idAt = IntArray(ID_PLACES)
    private val positionAt = IntArray(ID_PLACES)

    /** By settlement and kind of site, and by settlement and kind of building place: the tile, [NONE] or [UNKNOWN]. */
    val sites = IntArray(TOWNS * SITE_KINDS)
    val places = IntArray(TOWNS * PLACE_KINDS)

    private var jobs = arrayOfNulls<Job>(0)
    private var jobsKnown = false

    /** By settlement and kind the job that was finished there last, so that the next of the same shape needs no new one. */
    private var spare = arrayOfNulls<Job>(0)

    private var crew = IntArray(0)

    /** By tile the number of the day on which it was last seen to have unfinished work. */
    private var taken = IntArray(0)
    private var dayNumber = 0

    /** By tile the day after it last took up a works' dirt. */
    private var fouled = IntArray(0)

    // Members of the settlement at position g: `memberSlots` from `memberStart[g]` until `memberStart[g + 1]`
    private var membersKnown = false
    private val memberStart = IntArray(TOWNS + 1)
    private val memberFill = IntArray(TOWNS)
    private val memberOf = IntArray(Limits.MAX_HUMANS)
    private val memberSlots = IntArray(Limits.MAX_HUMANS)

    // People by cells of 4 x 4 tiles, in slot order. -1 ends a list
    private var gridKnown = false
    private var cellsAcross = 0
    private var head = IntArray(0)
    private val next = IntArray(Limits.MAX_HUMANS)
    private val cellOf = IntArray(Limits.MAX_HUMANS)

    // Who can still have a lesson today, cell by cell: `pupilSlots` from `pupilStart[c]`, `pupilCount[c]` of them
    private var pupilStart = IntArray(0)
    private var pupilCount = IntArray(0)
    val pupilSlots = IntArray(Limits.MAX_HUMANS)

    /** Of the nine cells round the teacher at hand: where their pupils begin in [pupilSlots], and how many there are. */
    val nearStart = IntArray(NEAR_CELLS)
    val nearCount = IntArray(NEAR_CELLS)

    /** By slot where they stand in `pupilSlots`, -1 if they are not there. */
    private val pupilPlace = IntArray(Limits.MAX_HUMANS)

    /** A bit by place in [pupilSlots]: whether anybody in the world has something to teach them, as far as what they know and their age go. */
    private val open = LongArray((Limits.MAX_HUMANS + Long.SIZE_BITS) / Long.SIZE_BITS)
    private var openKnown = false

    /** All that anybody knows, and how many had learned something when [open] was last brought up to date. */
    private val anyone = LongArray(KNOWN_WORDS)
    private var learned = 0

    /** Room to note who was looked at, before any lesson changes the lists. */
    val gathered = IntArray(Limits.MAX_HUMANS)

    /** By slot the day after their last lesson. */
    private val lessonDay = IntArray(Limits.MAX_HUMANS)

    private var mindsKnown = false
    private val minds = arrayOfNulls<Mind>(Limits.MAX_HUMANS)

    // Sources: a bit per good on each tile and in each block, and by settlement and good the nearest tile found
    private var blocksKnown = false
    private var tileGoods = IntArray(0)
    private var blockGoods = IntArray(0)
    private val materialGoods = IntArray(Limits.MAX_MATERIALS + 56)
    private val clayLike = BooleanArray(Limits.MAX_MATERIALS + 56)
    private val sources = IntArray(TOWNS * GOODS)

    /** By settlement the reach that its sources were looked up for, -1 for none yet. */
    private val searched = IntArray(TOWNS)
    private val nearest = IntArray(GOODS)

    /** How many tiles have been emptied today, and how many had been when a settlement's sources were last checked. */
    private var emptied = 0
    private val checked = IntArray(TOWNS)

    // By settlement the goods last said to be within reach, the reach that was asked for and the count of emptied tiles then
    private val within = IntArray(TOWNS)
    private val withinReach = IntArray(TOWNS)
    private val withinAfter = IntArray(TOWNS)

    val records = RecordBook(this)

    fun today(s: SimState) {
        if (s !== state || s.tick != tick || s.settlements.size != towns) newDay(s)
        if (s.humans.count != people) {
            people = s.humans.count
            membersKnown = false
            gridKnown = false
            mindsKnown = false
        }
    }

    private fun newDay(s: SimState) {
        dayNumber++
        if (taken.size != s.world.tiles) taken = IntArray(s.world.tiles)
        if (s !== state) {
            lessonDay.fill(0)
            if (fouled.size != s.world.tiles) fouled = IntArray(s.world.tiles) else fouled.fill(0)
        }
        state = s
        tick = s.tick
        towns = s.settlements.size
        people = -1
        facts = craftFacts(s.tree)
        done.fill(0L)
        idAt.fill(-1)
        sites.fill(UNKNOWN)
        places.fill(UNKNOWN)
        searched.fill(-1)
        withinReach.fill(-1)
        jobsKnown = false
        blocksKnown = false
        records.newDay()
        val room = TOWNS * facts.missions * CraftRates.CREW
        if (crew.size < room) crew = IntArray(room)
        crew.fill(-1)
    }

    /** Where the settlement [id] stands in `settlements`, which is in id order, or -1. */
    fun position(s: SimState, id: Int): Int {
        today(s)
        if (id < 0) return -1
        val place = id and (ID_PLACES - 1)
        if (idAt[place] == id) return positionAt[place]
        var low = 0
        var high = s.settlements.size - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = s.settlements[middle].id
            if (found == id) {
                idAt[place] = id
                positionAt[place] = middle
                return middle
            }
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    fun isDone(town: Int, action: Int): Boolean = done[town * ACTION_WORDS + action / Long.SIZE_BITS] and (1L shl action) != 0L

    fun setDone(town: Int, action: Int) {
        val at = town * ACTION_WORDS + action / Long.SIZE_BITS
        done[at] = done[at] or (1L shl action)
    }

    // ---- Jobs

    /** The unfinished work of this kind in a settlement, or null. */
    fun job(s: SimState, town: Int, kind: Int): Job? {
        if (!jobsKnown) readJobs(s)
        return jobs[town * facts.jobKinds + kind]
    }

    fun addJob(s: SimState, town: Int, kind: Int, tile: TileIndex, action: Int, work: Float): Job {
        if (!jobsKnown) readJobs(s)
        val at = town * facts.jobKinds + kind
        val old = spare[at]
        val id = s.settlements[town].id
        val job = if (old != null && old.tile == tile && old.action == action && old.settlement == id) {
            spare[at] = null
            old.also { it.workLeft = work }
        } else {
            Job(tile, action, id, work)
        }
        s.jobs += job
        jobs[at] = job
        taken[tile] = dayNumber
        return job
    }

    fun removeJob(s: SimState, town: Int, kind: Int) {
        val at = town * facts.jobKinds + kind
        val job = jobs[at] ?: return
        s.jobs.remove(job)
        jobs[at] = null
        spare[at] = job
    }

    /** As `hasJob`, from what there was when first asked today. Who begins a job asks `hasJob` itself. */
    fun isTaken(s: SimState, t: TileIndex): Boolean {
        if (!jobsKnown) readJobs(s)
        return taken[t] == dayNumber
    }

    /** For work that somebody else began after the day's reading. */
    fun take(t: TileIndex) {
        taken[t] = dayNumber
    }

    private fun readJobs(s: SimState) {
        jobsKnown = true
        val kinds = facts.jobKinds
        if (jobs.size < TOWNS * kinds) {
            jobs = arrayOfNulls(TOWNS * kinds)
            spare = arrayOfNulls(TOWNS * kinds)
        } else {
            jobs.fill(null)
        }
        for (i in s.jobs.indices) {
            val job = s.jobs[i]
            taken[job.tile] = dayNumber
            val kind = if (job.action in facts.jobKind.indices) facts.jobKind[job.action] else -1
            if (kind < 0 || job.workLeft <= 0f) continue
            val town = position(s, job.settlement)
            if (town >= 0 && jobs[town * kinds + kind] == null) jobs[town * kinds + kind] = job
        }
    }

    // ---- A mission's crew: the last three who worked at it today

    fun joinCrew(town: Int, mission: Int, id: Int) {
        val first = (town * facts.missions + mission) * CraftRates.CREW
        // The latest stands last, so the one who finishes is always among them
        var at = first + CraftRates.CREW - 1
        while (at > first && crew[at] != id) at--
        crew.copyInto(crew, at, at + 1, first + CraftRates.CREW)
        crew[first + CraftRates.CREW - 1] = id
    }

    fun clearCrew(town: Int, mission: Int) {
        val first = (town * facts.missions + mission) * CraftRates.CREW
        crew.fill(-1, first, first + CraftRates.CREW)
    }

    /** The id of one of the crew, -1 for an empty place. */
    fun crewAt(town: Int, mission: Int, place: Int): Int = crew[(town * facts.missions + mission) * CraftRates.CREW + place]

    /** True only the first time that [t] is asked on a day. */
    fun foul(t: TileIndex): Boolean {
        if (fouled[t] == tick + 1) return false
        fouled[t] = tick + 1
        return true
    }

    // ---- People

    fun members(s: SimState, town: Int): Int {
        if (!membersKnown) readMembers(s)
        return memberStart[town + 1] - memberStart[town]
    }

    fun member(s: SimState, town: Int, i: Int): Int {
        if (!membersKnown) readMembers(s)
        return memberSlots[memberStart[town] + i]
    }

    private fun readMembers(s: SimState) {
        membersKnown = true
        val h = s.humans
        memberStart.fill(0)
        for (slot in 0 until h.count) {
            val town = if (h.health[slot] > 0f) position(s, h.settlement[slot]) else -1
            memberOf[slot] = town
            if (town >= 0) memberStart[town + 1]++
        }
        for (g in 0 until towns) {
            memberStart[g + 1] += memberStart[g]
            memberFill[g] = memberStart[g]
        }
        for (slot in 0 until h.count) {
            val town = memberOf[slot]
            if (town >= 0) memberSlots[memberFill[town]++] = slot
        }
    }

    private fun readGrid(s: SimState) {
        gridKnown = true
        openKnown = false
        val h = s.humans
        val side = s.world.side
        cellsAcross = (side + CELL - 1) / CELL
        if (head.size != cellsAcross * cellsAcross) {
            head = IntArray(cellsAcross * cellsAcross)
            pupilStart = IntArray(cellsAcross * cellsAcross)
            pupilCount = IntArray(cellsAcross * cellsAcross)
        }
        head.fill(-1)
        pupilCount.fill(0)
        for (slot in h.count - 1 downTo 0) {
            cellOf[slot] = -1
            pupilPlace[slot] = -1
            if (h.health[slot] <= 0f || h.awayUntil[slot] > s.tick) continue
            val cell = h.tile[slot] / side / CELL * cellsAcross + h.tile[slot] % side / CELL
            cellOf[slot] = cell
            next[slot] = head[cell]
            head[cell] = slot
            if (canBeTaught(s, slot)) pupilCount[cell]++
        }
        var start = 0
        for (cell in head.indices) {
            pupilStart[cell] = start
            start += pupilCount[cell]
            pupilCount[cell] = 0
        }
        for (slot in 0 until h.count) {
            val cell = cellOf[slot]
            if (cell < 0 || !canBeTaught(s, slot)) continue
            pupilPlace[slot] = pupilStart[cell] + pupilCount[cell]++
            pupilSlots[pupilPlace[slot]] = slot
        }
    }

    /** Old enough for any node at all, and without a lesson today. */
    private fun canBeTaught(s: SimState, slot: Int): Boolean =
        !hadLesson(slot) && s.tick - s.humans.bornTick[slot] >= CraftRates.PUPIL_AGE * Limits.DAYS_PER_YEAR

    /**
     * Calls [with] for up to [most] others near the person in [slot], until it returns false. They begin with those who come after
     * the person, so that the people of a crowd do not all look at the same few. Some may be further off than a lesson carries.
     */
    inline fun forPeopleNear(s: SimState, slot: Int, most: Int, with: (Int) -> Boolean) {
        grid(s)
        val side = s.world.side
        val tile = s.humans.tile[slot]
        val x = tile % side / CELL
        val y = tile / side / CELL
        var looks = most
        for (i in 0 until NEAR_CELLS) {
            val cell = nearCell(x, y, i)
            if (cell < 0) continue
            val first = firstIn(cell)
            val own = i == 0 && cellOfSlot(slot) == cell
            var other = if (own) nextAfter(slot) else first
            var wrapped = !own
            while (looks > 0) {
                if (other < 0) {
                    if (wrapped) break
                    wrapped = true
                    other = first
                    continue
                }
                if (other == slot) break
                looks--
                if (!with(other)) return
                other = nextAfter(other)
            }
            if (looks <= 0) return
        }
    }

    /**
     * As [forPeopleNear], but only those who can have a lesson today, so that a crowd of pupils is not searched in vain. All who
     * are near stand in one row, the own cell first, and the looks begin at the place [turn] of it and go round, so that a teacher
     * who moves [turn] on each day comes to everyone. [with] must not give a lesson: that changes the row.
     */
    inline fun forPupilsNear(s: SimState, slot: Int, most: Int, turn: Long, with: (Int) -> Boolean) {
        val size = gatherCells(s, slot)
        if (size == 0 || most <= 0) return
        var part = 0
        var place = (turn % size).toInt()
        var looks = most
        repeat(size) {
            while (place >= nearCount[part]) {
                place -= nearCount[part]
                part = (part + 1) % NEAR_CELLS
            }
            val other = pupilSlots[nearStart[part] + place++]
            if (other != slot) {
                if (!with(other)) return
                if (--looks == 0) return
            }
        }
    }

    /**
     * As [forPupilsNear], without those to whom nobody has anything to teach: in an old town that is nearly everyone. The looks are
     * counted as if they had been looked at.
     */
    inline fun forOpenPupilsNear(s: SimState, slot: Int, most: Int, turn: Long, next: NextNodes, with: (Int) -> Unit) {
        val size = gatherCells(s, slot)
        if (size == 0 || most <= 0) return
        refreshOpen(s, next)
        var place = (turn % size).toInt()
        var left = looksFrom(slot, place, size, most)
        var part = 0
        while (left > 0) {
            while (place >= nearCount[part]) {
                place -= nearCount[part]
                part = (part + 1) % NEAR_CELLS
            }
            val end = minOf(nearCount[part], place + left)
            left -= end - place
            var at = nextOpen(nearStart[part] + place, nearStart[part] + end)
            while (at >= 0) {
                if (pupilSlots[at] != slot) with(pupilSlots[at])
                at = nextOpen(at + 1, nearStart[part] + end)
            }
            place = end
        }
    }

    /** How many places of the row of [size] are passed from [place] on to look at [most] others: the person's own is no look. */
    fun looksFrom(slot: Int, place: Int, size: Int, most: Int): Int {
        var before = 0
        if (pupilPlace[slot] >= 0) {
            for (i in 0 until NEAR_CELLS) {
                val inCell = pupilPlace[slot] - nearStart[i]
                if (inCell in 0 until nearCount[i]) {
                    val away = (before + inCell - place).let { if (it < 0) it + size else it }
                    return minOf(size, if (away < most) most + 1 else most)
                }
                before += nearCount[i]
            }
        }
        return minOf(size, most)
    }

    /** The first place from [from] until [end] whose bit in [open] is set, -1 for none. */
    fun nextOpen(from: Int, end: Int): Int {
        if (from >= end) return -1
        var word = from / Long.SIZE_BITS
        var bits = open[word] and (-1L shl from)
        while (bits == 0L) {
            if (++word * Long.SIZE_BITS >= end) return -1
            bits = open[word]
        }
        val at = word * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(bits)
        return if (at < end) at else -1
    }

    /** Looks at every pupil the first time on a day, and then again at those who have learned something since. */
    fun refreshOpen(s: SimState, next: NextNodes) {
        if (openKnown && next.learned - learned <= NextNodes.LEARNERS) {
            while (learned != next.learned) {
                val slot = next.learner(learned++)
                if (slot < people && pupilPlace[slot] >= 0) setOpen(pupilPlace[slot], isOpen(s, slot, next))
            }
            return
        }
        openKnown = true
        learned = next.learned
        val known = s.humans.known
        anyone.fill(0L)
        for (slot in 0 until s.humans.count) {
            for (w in 0 until KNOWN_WORDS) anyone[w] = anyone[w] or known[slot * KNOWN_WORDS + w]
        }
        for (cell in pupilCount.indices) {
            for (at in pupilStart[cell] until pupilStart[cell] + pupilCount[cell]) setOpen(at, isOpen(s, pupilSlots[at], next))
        }
    }

    private fun isOpen(s: SimState, slot: Int, next: NextNodes): Boolean {
        val at = next.of(s, slot)
        for (w in 0 until KNOWN_WORDS) if (next.nodes[at + w] and anyone[w] != 0L) return true
        return false
    }

    private fun setOpen(place: Int, value: Boolean) {
        val word = place / Long.SIZE_BITS
        open[word] = if (value) open[word] or (1L shl place) else open[word] and (1L shl place).inv()
    }

    /** Notes where the pupils of the nine cells round this person stand in [pupilSlots]. Returns how many there are. */
    fun gatherCells(s: SimState, slot: Int): Int {
        grid(s)
        val side = s.world.side
        val tile = s.humans.tile[slot]
        val x = tile % side / CELL
        val y = tile / side / CELL
        var size = 0
        for (i in 0 until NEAR_CELLS) {
            val cell = nearCell(x, y, i)
            nearCount[i] = if (cell < 0) 0 else pupilCount[cell]
            nearStart[i] = if (cell < 0) 0 else pupilStart[cell]
            size += nearCount[i]
        }
        return size
    }

    fun grid(s: SimState) {
        if (!gridKnown) readGrid(s)
    }

    /** The cell [i] of the nine around the one at [ownX], [ownY], the own one first, or -1 off the map. */
    fun nearCell(ownX: Int, ownY: Int, i: Int): Int {
        // 0 is the middle, then the others in rows
        val k = if (i == 0) {
            4
        } else if (i <= 4) {
            i - 1
        } else {
            i
        }
        val x = ownX + k % 3 - 1
        val y = ownY + k / 3 - 1
        return if (x < 0 || y < 0 || x >= cellsAcross || y >= cellsAcross) -1 else y * cellsAcross + x
    }

    fun firstIn(cell: Int): Int = head[cell]

    fun nextAfter(slot: Int): Int = next[slot]

    fun cellOfSlot(slot: Int): Int = cellOf[slot]

    /** Whether the person in [slot] can have a lesson today. */
    fun isPupil(s: SimState, slot: Int): Boolean {
        grid(s)
        return pupilPlace[slot] >= 0
    }

    fun hadLesson(slot: Int): Boolean = lessonDay[slot] == tick + 1

    fun setLesson(slot: Int) {
        if (hadLesson(slot)) return
        lessonDay[slot] = tick + 1
        if (!gridKnown || pupilPlace[slot] < 0) return
        // The last of the cell takes their place
        val cell = cellOf[slot]
        val end = pupilStart[cell] + --pupilCount[cell]
        val last = pupilSlots[end]
        pupilSlots[pupilPlace[slot]] = last
        setOpen(pupilPlace[slot], open[end / Long.SIZE_BITS] and (1L shl end) != 0L)
        pupilPlace[last] = pupilPlace[slot]
        pupilPlace[slot] = -1
    }

    fun mind(s: SimState, slot: Int): Mind? {
        if (!mindsKnown) readMinds(s)
        return minds[slot]
    }

    private fun readMinds(s: SimState) {
        mindsKnown = true
        minds.fill(null)
        for (entry in s.minds.entries) { // order-free: each mind goes to the slot of its own owner
            val slot = s.humans.slotOf(entry.key)
            if (slot >= 0) minds[slot] = entry.value
        }
    }

    // ---- What lies in the ground

    /** A bit per [Good] that a settlement can dig or mine within [reach] of its home. */
    fun goodsWithin(s: SimState, town: Int, reach: Int): Int {
        if (keeps && withinReach[town] == reach && withinAfter[town] == emptied) return within[town]
        lookFor(s, town, reach)
        val home = s.settlements[town].home
        var goods = 0
        for (good in 0 until GOODS) {
            val t = sources[town * GOODS + good]
            if (t >= 0 && tilesBetween(s.world.side, home, t) <= reach) goods = goods or (1 shl good)
        }
        within[town] = goods
        withinReach[town] = reach
        withinAfter[town] = emptied
        return goods
    }

    /**
     * The nearest tile within [reach] of the home of a settlement where [good] can be taken from, -1 for none. A deposit is taken
     * until the tile is empty, although it supplies its tag only while it is rich.
     */
    fun source(s: SimState, town: Int, good: Int, reach: Int): TileIndex {
        lookFor(s, town, reach)
        var t = sources[town * GOODS + good]
        if (t >= 0 && !gives(s, t, good)) {
            // The land was changed since it was looked at
            tileGoods[t] = tileGoods[t] and (1 shl good).inv()
            search(s, town, searched[town])
            t = sources[town * GOODS + good]
        }
        return if (t >= 0 && tilesBetween(s.world.side, s.settlements[town].home, t) <= reach) t else -1
    }

    /** Nothing more can be taken from [t]: whoever was going there looks again. */
    fun emptied(t: TileIndex) {
        if (blocksKnown) tileGoods[t] = tileGoods[t] and CraftFacts.MINERALS.inv()
        emptied++
    }

    private fun lookFor(s: SimState, town: Int, reach: Int) {
        if (!keeps || searched[town] < reach) {
            search(s, town, reach)
        } else if (checked[town] != emptied) {
            checked[town] = emptied
            for (good in 0 until GOODS) {
                val t = sources[town * GOODS + good]
                if (t >= 0 && !gives(s, t, good)) {
                    search(s, town, searched[town])
                    return
                }
            }
        }
    }

    /** One walk from a home, ring by ring of blocks, finds the nearest of every good: the first in rows of the equally near. */
    private fun search(s: SimState, town: Int, reach: Int) {
        if (!blocksKnown) readBlocks(s)
        searched[town] = reach
        checked[town] = emptied
        val side = s.world.side
        val home = s.settlements[town].home
        val across = blocksAcross(side)
        val x = home % side / Limits.BLOCK
        val y = home / side / Limits.BLOCK
        val most = minOf(reach, side)
        nearest.fill(most + 1)
        sources.fill(NONE, town * GOODS, (town + 1) * GOODS)
        var sought = 0
        for (i in blockGoods.indices) sought = sought or blockGoods[i]
        var ring = 0
        while (ring < across && sought != 0) {
            // No tile of this ring or beyond is nearer than this
            val least = maxOf(0, (ring - 1) * Limits.BLOCK + 1)
            var left = sought
            while (left != 0) {
                val good = left.countTrailingZeroBits()
                left = left and (left - 1)
                if (nearest[good] < least || least > most) sought = sought and (1 shl good).inv()
            }
            if (sought == 0) break
            for (by in maxOf(0, y - ring)..minOf(across - 1, y + ring)) {
                val step = if (by == y - ring || by == y + ring) 1 else 2 * ring
                var bx = x - ring
                while (bx <= x + ring) {
                    if (bx >= 0 && bx < across && blockGoods[by * across + bx] and sought != 0) {
                        lookIn(s, town, home, bx, by, blockGoods[by * across + bx] and sought)
                    }
                    bx += step
                }
            }
            ring++
        }
    }

    private fun lookIn(s: SimState, town: Int, home: TileIndex, bx: Int, by: Int, inBlock: Int) {
        val side = s.world.side
        // No tile of the block is nearer than this: goods found nearer already are not looked for in it
        val x = home % side
        val y = home / side
        val least = maxOf(0, bx * Limits.BLOCK - x, x - (bx + 1) * Limits.BLOCK + 1, by * Limits.BLOCK - y)
            .coerceAtLeast(y - (by + 1) * Limits.BLOCK + 1)
        var sought = inBlock
        var left = inBlock
        while (left != 0) {
            val good = left.countTrailingZeroBits()
            left = left and (left - 1)
            if (nearest[good] < least) sought = sought and (1 shl good).inv()
        }
        if (sought == 0) return
        for (ty in by * Limits.BLOCK until minOf(side, (by + 1) * Limits.BLOCK)) {
            for (tx in bx * Limits.BLOCK until minOf(side, (bx + 1) * Limits.BLOCK)) {
                val t = ty * side + tx
                var here = tileGoods[t] and sought
                if (here == 0) continue
                val away = tilesBetween(side, home, t)
                while (here != 0) {
                    val good = here.countTrailingZeroBits()
                    here = here and (here - 1)
                    val best = town * GOODS + good
                    if (away < nearest[good] || (away == nearest[good] && sources[best] >= 0 && t < sources[best])) {
                        nearest[good] = away
                        sources[best] = t
                    }
                }
            }
        }
    }

    /** Whether [good] can be taken from [t] today. */
    private fun gives(s: SimState, t: TileIndex, good: Int): Boolean {
        if (!blocksKnown) readBlocks(s)
        if (!isLand(s, t)) return false
        val material = s.world.material[t].toInt() and 0xFF
        if (good == Good.CLAY.ordinal) return clayLike[material] && besideWater(s, t)
        if (materialGoods[material] and (1 shl good) == 0) return false
        return good < Good.COPPER.ordinal || s.world.mined[t] < FULL
    }

    private fun readBlocks(s: SimState) {
        blocksKnown = true
        val world = s.world
        for (i in world.materials.indices) {
            val m = world.materials[i]
            var goods = 0
            for (d in 0 until Deposit.entries.size) {
                val least = if (d == Deposit.URANIUM.ordinal) WorldRates.URANIUM_RICHNESS else WorldRates.ORE_RICHNESS
                if (m.deposits[d] >= least) goods = goods or (1 shl (Good.COPPER.ordinal + d))
            }
            // Stone, sand and clay as the tags of spec 2.13 define them, without what a store holds
            if (m.hardness >= WorldRates.STONE_HARDNESS) goods = goods or (1 shl Good.STONE.ordinal)
            if (m.hardness <= WorldRates.SAND_HARDNESS && m.fertility <= WorldRates.SAND_FERTILITY) {
                goods = goods or (1 shl Good.SAND.ordinal)
            }
            materialGoods[i] = goods
            clayLike[i] = m.hardness >= WorldRates.CLAY_HARDNESS_LOW && m.hardness <= WorldRates.CLAY_HARDNESS_HIGH &&
                m.fertility >= WorldRates.CLAY_FERTILITY_LOW && m.fertility <= WorldRates.CLAY_FERTILITY_HIGH
        }
        val side = world.side
        val across = blocksAcross(side)
        if (blockGoods.size != across * across) blockGoods = IntArray(across * across) else blockGoods.fill(0)
        if (tileGoods.size != world.tiles) tileGoods = IntArray(world.tiles)
        for (t in 0 until world.tiles) {
            var goods = 0
            if (isLand(s, t)) {
                val material = world.material[t].toInt() and 0xFF
                goods = materialGoods[material]
                if (world.mined[t] >= FULL) goods = goods and CraftFacts.MINERALS.inv()
                if (clayLike[material] && besideWater(s, t)) goods = goods or CLAY_BIT
            }
            tileGoods[t] = goods
            val block = t / side / Limits.BLOCK * across + t % side / Limits.BLOCK
            blockGoods[block] = blockGoods[block] or goods
        }
    }

    private fun besideWater(s: SimState, t: TileIndex): Boolean {
        val side = s.world.side
        for (y in maxOf(0, t / side - 1)..minOf(side - 1, t / side + 1)) {
            for (x in maxOf(0, t % side - 1)..minOf(side - 1, t % side + 1)) if (!isLand(s, y * side + x)) return true
        }
        return false
    }

    // ---- Sites of a settlement

    /** The nearest site of [type] in a settlement, -1 for none. [kind] is its place in [sites]. */
    fun site(s: SimState, town: Int, kind: Int, type: SiteType): TileIndex {
        val at = town * SITE_KINDS + kind
        val kept = sites[at]
        if (keeps && (kept == NONE || (kept >= 0 && isSite(s, kept, type)))) return kept
        val home = s.settlements[town].home
        val found = if (isSite(s, home, type)) {
            home
        } else {
            nearestTile(s.world.side, home, CraftRates.TOWN_RANGE) { isSite(s, it, type) }
        }
        sites[at] = found
        return found
    }

    companion object {
        const val UNKNOWN = -2
        const val NONE = -1
        const val TOWNS = Limits.MAX_SETTLEMENTS
        const val ACTION_WORDS = 6
        const val SITE_KINDS = 3
        const val WORKSHOP = 0
        const val SCHOOL = 1
        const val WORKS = 2
        const val PLACE_KINDS = 4
        const val ROAD = 0
        const val BRIDGE = 1
        const val TUNNEL = 2
        const val SPOT = 3
        const val CELL = 4
        const val NEAR_CELLS = 9
        private const val GOODS = 20
        private const val ID_PLACES = 1024
        private const val FULL = 100
        private val CLAY_BIT = 1 shl Good.CLAY.ordinal
    }
}

/**
 * The records of the day: which of each settlement is the most worn, and which in all the world goes when there is no room (spec
 * 5.10). Each is read once a day and then walked along, so that a day of writing costs the same however many records there are.
 */
internal class RecordBook(private val day: CraftDay) {
    // By settlement, its worn records from the most worn: `near` from `start[g]` until `start[g + 1]`
    private var nearKnown = false
    private val start = IntArray(CraftDay.TOWNS + 1)
    private val cursor = IntArray(CraftDay.TOWNS)
    private var near = arrayOfNulls<Record>(0)
    private var found = arrayOfNulls<Record>(0)
    private var keys = LongArray(0)
    private var count = 0

    // All records from the most worn, and how many there are of each node
    private var allKnown = false
    private var all = arrayOfNulls<Record>(0)
    private var order = LongArray(0)
    private var allCount = 0
    private var allCursor = 0
    private var copies = IntArray(0)

    private var cellsAcross = 0
    private var firstTown = IntArray(0)
    private val nextTown = IntArray(CraftDay.TOWNS)

    fun newDay() {
        nearKnown = false
        allKnown = false
    }

    /** The record nearest to ruin within reach of a settlement's library, or null if all are whole. */
    fun mostWorn(s: SimState, town: Int): Record? {
        if (!nearKnown || !day.keeps) readNear(s)
        while (cursor[town] < start[town + 1]) {
            val record = checkNotNull(near[cursor[town]])
            if (record.condition < WHOLE) return record
            cursor[town]++
        }
        return null
    }

    private fun readNear(s: SimState) {
        nearKnown = true
        count = 0
        placeTowns(s)
        val side = s.world.side
        for (i in s.records.indices) {
            val record = s.records[i]
            if (record.condition >= WHOLE) continue
            val x = record.tile % side / CELL
            val y = record.tile / side / CELL
            for (cy in maxOf(0, y - 1)..minOf(cellsAcross - 1, y + 1)) {
                for (cx in maxOf(0, x - 1)..minOf(cellsAcross - 1, x + 1)) {
                    var g = firstTown[cy * cellsAcross + cx]
                    while (g >= 0) {
                        if (tilesBetween(side, s.settlements[g].home, record.tile) <= CraftRates.TOWN_RANGE) add(record, g)
                        g = nextTown[g]
                    }
                }
            }
        }
        keys.sort(0, count)
        start.fill(0)
        for (i in 0 until count) {
            val town = (keys[i] ushr TOWN_SHIFT).toInt()
            near[i] = found[(keys[i] and ENTRY).toInt()]
            start[town + 1]++
        }
        for (g in 0 until CraftDay.TOWNS) {
            start[g + 1] += start[g]
            cursor[g] = start[g]
        }
    }

    /** Settlements by cells that are wider than a town, so that a record near one lies in its cell or beside it. */
    private fun placeTowns(s: SimState) {
        val side = s.world.side
        cellsAcross = (side + CELL - 1) / CELL
        if (firstTown.size != cellsAcross * cellsAcross) firstTown = IntArray(cellsAcross * cellsAcross)
        firstTown.fill(-1)
        for (g in s.settlements.indices) {
            val home = s.settlements[g].home
            val cell = home / side / CELL * cellsAcross + home % side / CELL
            nextTown[g] = firstTown[cell]
            firstTown[cell] = g
        }
    }

    private fun add(record: Record, town: Int) {
        if (count == keys.size) {
            val room = maxOf(1024, 2 * count)
            keys = keys.copyOf(room)
            found = found.copyOf(room)
            near = arrayOfNulls(room)
        }
        found[count] = record
        keys[count] = (town.toLong() shl TOWN_SHIFT) or (wear(record) shl ENTRY_BITS) or count.toLong()
        count++
    }

    /**
     * Makes room for one record when there are as many as may be: the most worn of those whose node has another. It raises no event,
     * as it is never the last of its node.
     */
    fun makeRoom(s: SimState) {
        if (s.records.size < Limits.MAX_RECORDS) return
        if (!allKnown) readAll(s)
        while (allCursor < allCount) {
            val record = checkNotNull(all[(order[allCursor++] and ENTRY).toInt()])
            if (copies[record.node] < 2) continue
            copies[record.node]--
            s.records.remove(record)
            // Whoever still holds it in a list passes over it
            record.condition = WHOLE
            return
        }
        // All that were there this morning are gone or alone of their kind: look at those made since
        allKnown = false
        readAll(s)
        if (allCount > 0 && (0 until allCount).any { copies[checkNotNull(all[it]).node] > 1 }) makeRoom(s)
    }

    /** A record written after the day's reading. */
    fun added(record: Record) {
        if (allKnown) copies[record.node]++
    }

    private fun readAll(s: SimState) {
        allKnown = true
        allCount = s.records.size
        if (all.size < allCount) {
            all = arrayOfNulls(allCount + 64)
            order = LongArray(allCount + 64)
        }
        if (copies.size < s.tree.nodes.size) copies = IntArray(s.tree.nodes.size)
        copies.fill(0)
        for (i in 0 until allCount) {
            val record = s.records[i]
            all[i] = record
            order[i] = (wear(record) shl ENTRY_BITS) or i.toLong()
            copies[record.node]++
        }
        order.sort(0, allCount)
        allCursor = 0
    }

    /** The condition as a number that sorts in the same way: its bits, as it is never below 0. */
    private fun wear(record: Record): Long = record.condition.toRawBits().toLong()

    private companion object {
        const val WHOLE = 100f
        const val CELL = 8
        const val ENTRY_BITS = 20
        const val ENTRY = (1L shl ENTRY_BITS) - 1
        const val TOWN_SHIFT = 52
    }
}
