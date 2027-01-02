package game.perpetual.core.humans

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState

// Every bond is held by both people with the same strength (4.10). Whatever adds, changes or drops one does so on both sides.

/**
 * Changes the bond between two living people in both directions. Makes a FRIEND bond if there is none, which needs room on both
 * sides (4.10). Nothing happens if either is not alive.
 */
fun changeBond(s: SimState, a: Int, b: Int, by: Float) {
    if (a == b) return
    val slotA = s.humans.slotOf(a)
    val slotB = s.humans.slotOf(b)
    if (slotA < 0 || slotB < 0) return
    val minds = mindList()
    meet(s, minds.of(s, slotA) ?: mindOf(s, a), minds.of(s, slotB) ?: mindOf(s, b), a, b, by)
}

/**
 * [changeBond] between two minds already looked up: [ma] is the mind of [a], [mb] of [b]. Both people must be alive. A change that
 * takes a partnership below [MemoryRates.QUARREL_BOND] ends it at once, and it becomes a friend bond.
 */
internal fun meet(s: SimState, ma: Mind, mb: Mind, a: Int, b: Int, by: Float) {
    val onA = bondIn(ma.bonds, b)
    val onB = bondIn(mb.bonds, a)
    val next = clampBond((onA?.strength ?: onB?.strength ?: 0f) + by)
    if ((onA == null && !canTake(ma.bonds, next, family = false)) || (onB == null && !canTake(mb.bonds, next, family = false))) return
    val quarrel = next < MemoryRates.QUARREL_BOND && (onA?.kind == BondKind.PARTNER || onB?.kind == BondKind.PARTNER)
    if (onA == null) {
        addSide(s, ma, a, b, BondKind.FRIEND, next)
    } else {
        onA.strength = next
        if (quarrel) onA.kind = BondKind.FRIEND
    }
    if (onB == null) {
        addSide(s, mb, b, a, BondKind.FRIEND, next)
    } else {
        onB.strength = next
        if (quarrel) onB.kind = BondKind.FRIEND
    }
}

/** The strength of the bond from [a] to [b], 0 if there is none. */
fun bondBetween(s: SimState, a: Int, b: Int): Float {
    val mind = s.minds[a] ?: return 0f
    return bondIn(mind.bonds, b)?.strength ?: 0f
}

/**
 * Makes or keeps a family bond between a parent, whose mind is [mp], and a child, whose mind is [mc] (4.10): kind [parentSide] on the
 * parent's side and [childSide] on the child's, strength at least [MemoryRates.FAMILY_BOND]. A family bond takes room, dropping the
 * weakest friend if it must. If either side has no room, neither gets the bond.
 */
internal fun linkFamily(s: SimState, mp: Mind, mc: Mind, parent: Int, child: Int, parentSide: BondKind, childSide: BondKind) {
    val onP = bondIn(mp.bonds, child)
    val onC = bondIn(mc.bonds, parent)
    val start = MemoryRates.FAMILY_BOND
    if ((onP == null && !canTake(mp.bonds, start, family = true)) || (onC == null && !canTake(mc.bonds, start, family = true))) return
    val strength = maxOf(start, onP?.strength ?: start, onC?.strength ?: start)
    if (onP == null) {
        addSide(s, mp, parent, child, parentSide, strength)
    } else {
        onP.kind = parentSide
        onP.strength = strength
    }
    if (onC == null) {
        addSide(s, mc, child, parent, childSide, strength)
    } else {
        onC.kind = childSide
        onC.strength = strength
    }
}

/** Adds [owner]'s side of a bond. A bond that is dropped to make room is removed from the other person as well. */
private fun addSide(s: SimState, mind: Mind, owner: Int, other: Int, kind: BondKind, strength: Float) {
    val dropped = take(mind.bonds, other, kind, strength)
    if (dropped < 0) return
    val slot = s.humans.slotOf(dropped)
    val theirs = (if (slot >= 0) mindAt(s, slot) else s.minds[dropped])?.bonds ?: return
    theirs.remove(bondIn(theirs, owner) ?: return)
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

/**
 * Adds a bond to one list, dropping the weakest friend or rival if it is full. Only call it after [canTake] said yes. Returns the
 * person whose bond was dropped, or -1.
 */
private fun take(bonds: ArrayList<Bond>, other: Int, kind: BondKind, strength: Float): Int {
    val dropped = if (bonds.size >= MemoryRates.BONDS_MAX) bonds.removeAt(weakestDroppable(bonds)).other else -1
    bonds.add(Bond(other, kind, strength))
    return dropped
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
