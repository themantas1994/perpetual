package game.perpetual.core.behaviour

import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.humans.mindAt

/** Who leaves when a settlement splits (spec 4.4): partners stay together, and so do parents and their children under 18. */
internal class Families {
    /** By slot: another member of the same family, or itself. Following it leads to the head of the family. */
    private var parent = IntArray(0)

    /** The slots of 20 to 40 in 100 of the members of [group], whole families at random and the lonely first. Null if none can go. */
    fun choose(s: SimState, day: Day, group: Int, rng: Rng): IntArray? {
        if (parent.size < s.humans.count) parent = IntArray(s.humans.count * 2)
        val members = List(day.size(group)) { day.members[day.memberStart[group] + it] }
        for (slot in members) parent[slot] = slot
        for (slot in members) joinFamily(s, day, slot, group)

        val byHead = LinkedHashMap<Int, ArrayList<Int>>()
        for (slot in members) byHead.getOrPut(headOf(slot)) { ArrayList() } += slot
        // A person who has gone without company for long is more likely to leave (spec 4.3)
        val order = byHead.values.map { family ->
            val lonely = family.any { needOf(s, it, Need.SOCIAL) >= BehaviourRates.LONELY }
            family to rng.float() + if (lonely) 0f else 1f
        }.sortedBy { it.second }

        val share = SettlementRates.LEAST_LEAVE + (SettlementRates.MOST_LEAVE - SettlementRates.LEAST_LEAVE) * rng.float()
        val wanted =
            maxOf(1, StrictMath.ceil((SettlementRates.LEAST_LEAVE * members.size).toDouble()).toInt(), (share * members.size).toInt())
        val most = (SettlementRates.MOST_LEAVE * members.size).toInt()
        val leaving = ArrayList<Int>()
        for ((family, _) in order) {
            if (leaving.size >= wanted) break
            if (leaving.size + family.size <= most) leaving += family
        }
        return if (leaving.isEmpty()) null else leaving.toIntArray()
    }

    private fun joinFamily(s: SimState, day: Day, slot: Int, group: Int) {
        val h = s.humans
        val bonds = mindAt(s, slot)?.bonds
        if (bonds != null) {
            for (i in bonds.indices) if (bonds[i].kind == BondKind.PARTNER) join(day, slot, h.slotOf(bonds[i].other), group)
        }
        if (!isAdult(s, slot)) {
            join(day, slot, h.slotOf(h.mother[slot]), group)
            join(day, slot, h.slotOf(h.father[slot]), group)
        }
    }

    private fun join(day: Day, a: Int, b: Int, group: Int) {
        if (b >= 0 && day.groupOf[b] == group) parent[headOf(a)] = headOf(b)
    }

    private fun headOf(slot: Int): Int {
        var head = slot
        while (parent[head] != head) head = parent[head]
        return head
    }
}
