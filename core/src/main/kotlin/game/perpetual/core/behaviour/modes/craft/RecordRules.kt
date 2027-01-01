package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex

/**
 * RECORD: the writers of a settlement work at one record after another for each action, and whoever finishes it writes down the
 * node that they are most skilled in. Archives and compilers renew the most worn one instead, and one a day of each goes on with that
 * work even when all are whole.
 */
internal class RecordRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean =
        !renews(a) || !day.isDone(town, a.index) || day.records.mostWorn(s, town) != null

    private fun renews(a: ActionDef): Boolean = day.facts.renews[a.index]

    override fun placeIn(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): TileIndex {
        val library = day.site(s, town, CraftDay.SCHOOL, SiteType.SCHOOL)
        return if (library >= 0) library else s.settlements[town].home
    }

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        val kind = day.facts.jobKind[a.index]
        val job = day.job(s, town, kind) ?: day.addJob(s, town, kind, home.home, a.index, CraftRates.RECORD_DAYS)
        job.workLeft -= e * bonus(s, town, CraftDay.SCHOOL, SiteType.SCHOOL)
        if (a.id == "archive") found(s, town, CraftDay.SCHOOL, SiteType.SCHOOL, e)
        if (renews(a)) day.setDone(town, a.index)
        if (job.workLeft > DONE) return
        day.removeJob(s, town, kind)
        if (renews(a)) {
            day.records.mostWorn(s, town)?.condition = WHOLE
        } else {
            write(s, slot, home, placeIn(s, slot, town, a, ctx), a, ctx)
        }
    }

    private fun write(s: SimState, slot: Int, home: Settlement, t: TileIndex, a: ActionDef, ctx: SimContext) {
        val node = bestNode(s, slot, a.id == "draw")
        if (node < 0) return
        val material = materialFor(s, slot, home.home, a, ctx)
        repeat(if (a.id == "print") CraftRates.COPIES else 1) {
            day.records.makeRoom(s)
            val record = Record(s.nextId++, node, t, home.language, material, s.humans.id[slot], s.tick, WHOLE)
            s.records += record
            day.records.added(record)
        }
    }

    /** The node that they know and are most skilled in, the first of equals. A drawing holds only what can be seen. */
    private fun bestNode(s: SimState, slot: Int, visibleOnly: Boolean): Int {
        val nodes = s.tree.nodes
        val first = slot * nodes.size
        var best = -1
        var most = -1
        for (w in 0 until KNOWN_WORDS) {
            var known = s.humans.known[slot * KNOWN_WORDS + w]
            while (known != 0L) {
                val node = w * Long.SIZE_BITS + known.countTrailingZeroBits()
                known = known and (known - 1)
                val skill = s.humans.skill[first + node].toInt()
                if (skill > most && (!visibleOnly || nodes[node].visible)) {
                    most = skill
                    best = node
                }
            }
        }
        return best
    }

    /**
     * Spec 5.10 names the materials but not who uses which. Only what is written goes into a computer, and only where there is
     * power: a digital record wears fast and cannot be read without it.
     */
    private fun materialFor(s: SimState, slot: Int, home: TileIndex, a: ActionDef, ctx: SimContext): RecordMaterial = when (a.id) {
        "draw" -> RecordMaterial.STONE

        "makePaper" -> RecordMaterial.PAPER

        "stamp", "typeset", "print", "photograph" -> RecordMaterial.PRINT

        else -> if (computes(s, slot) && isInReach(s, slot, home, ResourceTag.POWER, ctx)) {
            RecordMaterial.DIGITAL
        } else if (knows(s, slot, day.facts.paper)) {
            RecordMaterial.PAPER
        } else {
            RecordMaterial.CLAY
        }
    }

    private fun computes(s: SimState, slot: Int): Boolean {
        val computing = day.facts.computing
        for (i in computing.indices) if (knows(s, slot, computing[i])) return true
        return false
    }

    private companion object {
        const val WHOLE = 100f
    }
}

/** LEDGER: fairer sharing and trade, and for lenders quicker building. One a day of each settlement does each action. */
internal class LedgerRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean = !day.isDone(town, a.index)

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (day.isDone(town, a.index)) return
        day.setDone(town, a.index)
        home.raise(Aid.LEDGER, minOf(CraftRates.LEDGER_MOST, CraftRates.LEDGER_PER_E * e))
        if (a.id == "lend" || a.id == "invest") home.raise(Aid.CREDIT, CraftRates.CREDIT)
    }
}

/** LINK: settlements within reach of the signal act as neighbours for a month. One a day of each settlement sends each kind. */
internal class LinkRule(parts: CraftParts, day: CraftDay) : TownRule(parts, day) {
    override fun isUseful(s: SimState, slot: Int, town: Int, a: ActionDef, ctx: SimContext): Boolean = !day.isDone(town, a.index)

    override fun work(s: SimState, slot: Int, town: Int, home: Settlement, a: ActionDef, e: Float, ctx: SimContext) {
        if (day.isDone(town, a.index)) return
        day.setDone(town, a.index)
        home.raise(Aid.LINK, CraftRates.LINK_PER_E * e)
    }
}
