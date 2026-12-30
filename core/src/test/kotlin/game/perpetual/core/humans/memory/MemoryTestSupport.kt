package game.perpetual.core.humans.memory

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.humans.MemorySystem

/** Adds an adult of [ageYears] on [tile], in [settlement] (-1 for none). Returns the id. */
internal fun SimState.person(sex: Sex = Sex.F, tile: Int = 0, settlement: Int = -1, ageYears: Int = 30): Int {
    val now = tick
    return makeHuman { slot ->
        this.sex[slot] = sex.ordinal.toByte()
        this.tile[slot] = tile
        this.settlement[slot] = settlement
        bornTick[slot] = now - ageYears * 365
    }
}

/** A person's slot. */
internal fun SimState.slot(id: Int): Int = humans.slotOf(id)

/** Sets the memory trait of a living person. */
internal fun SimState.setMemoryTrait(id: Int, value: Float) {
    humans.traits[slot(id) * 8 + Trait.MEMORY.ordinal] = value
}

/** Sets the sociability trait of a living person. */
internal fun SimState.setSociability(id: Int, value: Float) {
    humans.traits[slot(id) * 8 + Trait.SOCIABILITY.ordinal] = value
}

/** Adds a settlement with this id. */
internal fun SimState.addSettlement(id: Int) {
    settlements += Settlement(id, "Town $id", 0, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 50f)
}

/** Adds a bond in both directions, the kind of [a]'s side given; the other side gets its mirror kind. */
internal fun SimState.bond(a: Int, b: Int, kind: BondKind, strength: Float) {
    val mirror = when (kind) {
        BondKind.PARENT -> BondKind.CHILD
        BondKind.CHILD -> BondKind.PARENT
        else -> kind
    }
    mindOf(a).bonds += Bond(b, kind, strength)
    mindOf(b).bonds += Bond(a, mirror, strength)
}

/** The mind of a person, made if it is missing. */
internal fun SimState.mindOf(id: Int): Mind = minds.getOrPut(id) { Mind(ArrayList(), ArrayList(), IntArray(0)) }

/** A memory with the given weight, for tests that count and sort them. */
internal fun memoryOf(tick: Int, weight: Float, feeling: Int = 0, tile: Int = -1): Memory =
    Memory(tick, game.perpetual.core.contracts.EventKind.DISCOVERY, -1, tile, null, feeling.toByte(), weight)

/** A soul that holds these memories. */
internal fun SimState.addSoul(id: Int, memories: List<Memory> = emptyList()) {
    souls += Soul(
        id = id,
        firstName = "Soul $id",
        waitingSince = -1,
        pastLives = ArrayList(),
        memories = ArrayList(memories),
        bonds = ArrayList(),
        languages = IntArray(0),
        known = LongArray(6),
        skill = ByteArray(0),
        phenomena = 0L,
        bestSeen = ByteArray(0),
        bestHandled = ByteArray(0),
        experience = ShortArray(0),
        did = ShortArray(0),
    )
}

/** One context and one system per state, so that the random streams go on from tick to tick as they do in a run. */
private val harnesses = java.util.WeakHashMap<SimState, Pair<MemorySystem, game.perpetual.core.fixtures.FakeContext>>()

/** Runs the memory system on this tick, with the random streams of [seed] carried on from the last run of this state. */
internal fun SimState.runMemory(atTick: Int, seed: Long = 1) {
    tick = atTick
    val (system, context) = harnesses.getOrPut(this) { MemorySystem() to makeContext(seed, this) }
    system.update(this, context)
}
