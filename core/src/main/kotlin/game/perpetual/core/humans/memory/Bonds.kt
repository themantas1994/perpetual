package game.perpetual.core.humans

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState

/**
 * Changes the bond between two living people in both directions. Makes a FRIEND bond if there is none, which needs room (4.10).
 * Nothing happens if either is not alive.
 */
fun changeBond(s: SimState, a: Int, b: Int, by: Float) {
    if (a == b || s.humans.slotOf(a) < 0 || s.humans.slotOf(b) < 0) return
    meet(mindOf(s, a), mindOf(s, b), a, b, by)
}

/** [changeBond] between two minds already looked up: [ma] is the mind of [a], [mb] of [b]. Both people must be alive. */
internal fun meet(ma: Mind, mb: Mind, a: Int, b: Int, by: Float) {
    val onA = bondIn(ma.bonds, b)
    val onB = bondIn(mb.bonds, a)
    val next = clampBond((onA?.strength ?: onB?.strength ?: 0f) + by)
    if ((onA == null && !canTake(ma.bonds, next, family = false)) || (onB == null && !canTake(mb.bonds, next, family = false))) return
    if (onA == null) take(ma.bonds, b, BondKind.FRIEND, next) else onA.strength = next
    if (onB == null) take(mb.bonds, a, BondKind.FRIEND, next) else onB.strength = next
}

/** The strength of the bond from [a] to [b], 0 if there is none. */
fun bondBetween(s: SimState, a: Int, b: Int): Float {
    val mind = s.minds[a] ?: return 0f
    return bondIn(mind.bonds, b)?.strength ?: 0f
}

/**
 * Makes or keeps a family bond between a parent and a child (4.10): kinds [parentSide] on the parent's side and [childSide] on the
 * child's, strength at least [MemoryRates.FAMILY_BOND]. A family bond takes room, dropping the weakest friend if it must. Nothing
 * happens if either is not alive.
 */
internal fun linkFamily(s: SimState, parent: Int, child: Int, parentSide: BondKind, childSide: BondKind) {
    if (s.humans.slotOf(parent) < 0 || s.humans.slotOf(child) < 0) return
    val mp = mindOf(s, parent)
    val mc = mindOf(s, child)
    val onP = bondIn(mp.bonds, child)
    val onC = bondIn(mc.bonds, parent)
    val start = MemoryRates.FAMILY_BOND
    if ((onP == null && !canTake(mp.bonds, start, family = true)) || (onC == null && !canTake(mc.bonds, start, family = true))) return
    if (onP == null) {
        take(mp.bonds, child, parentSide, start)
    } else {
        onP.kind = parentSide
        onP.strength = maxOf(onP.strength, start)
    }
    if (onC == null) {
        take(mc.bonds, parent, childSide, start)
    } else {
        onC.kind = childSide
        onC.strength = maxOf(onC.strength, start)
    }
}

/** The bond to [other] in this list, or null. */
internal fun bondIn(bonds: List<Bond>, other: Int): Bond? {
    for (i in bonds.indices) if (bonds[i].other == other) return bonds[i]
    return null
}

/** Whether a bond of [incoming] strength can be added. A family bond is always added unless every bond is a family or partner bond. */
internal fun canTake(bonds: List<Bond>, incoming: Float, family: Boolean): Boolean {
    if (bonds.size < MemoryRates.BONDS_MAX) return true
    val weakest = weakestDroppable(bonds)
    if (weakest < 0) return false
    return family || bonds[weakest].strength < incoming
}

/** Adds a bond, dropping the weakest friend or rival if the list is full. Only call it after [canTake] said yes. */
internal fun take(bonds: ArrayList<Bond>, other: Int, kind: BondKind, strength: Float) {
    if (bonds.size >= MemoryRates.BONDS_MAX) bonds.removeAt(weakestDroppable(bonds))
    bonds.add(Bond(other, kind, strength))
}

/** The index of the weakest friend or rival (family and partner bonds are never dropped), the first one on a tie; -1 if none. */
internal fun weakestDroppable(bonds: List<Bond>): Int {
    var best = -1
    for (i in bonds.indices) {
        val b = bonds[i]
        if (b.kind != BondKind.FRIEND && b.kind != BondKind.RIVAL) continue
        if (best < 0 || b.strength < bonds[best].strength) best = i
    }
    return best
}

internal fun clampBond(value: Float): Float = value.coerceIn(MemoryRates.BOND_MIN, MemoryRates.BOND_MAX)
