package game.perpetual.core.save

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.save.IdMatch.Companion.INSTINCTS
import game.perpetual.core.save.IdMatch.Companion.KNOWN_LONGS

// The chunks `HUMN`, `MIND` and `SOUL` of spec 9.7. `HUMN` goes array by array, which also deflates better than person by person.

/** Entries of `bestSeen` and `bestHandled` for one person (spec 13.1). */
private const val SENSES = 18

internal fun ByteSink.writeHumans(s: SimState) {
    val h = s.humans
    val n = h.count
    val nodes = s.tree.nodes.size
    count(n, Limits.MAX_HUMANS)
    ints(h.id, n)
    for (slot in 0 until n) text(h.name[slot])
    for (column in humanColumns(h)) column(column, sizeOf(column) / h.id.size * n)

    // What goes by node or action comes last, and is read by id
    longs(h.known, n * KNOWN_LONGS)
    bytes(h.skill, n * nodes)
    shorts(h.lastUsed, n * nodes)
    shorts(h.did, n * (INSTINCTS + s.tree.actions.size))
    shorts(h.action, n)
    shorts(h.doing, n)
}

internal fun ChunkSource.readHumans(s: SimState, ids: IdMatch) {
    val h = s.humans
    val n = count(h.id.size, atLeast = 4)
    repeat(n) { add(h, int()) }
    for (slot in 0 until n) h.name[slot] = textOrNull()
    for (column in humanColumns(h)) column(column, sizeOf(column) / h.id.size * n)

    val nodes = s.tree.nodes.size
    val deeds = INSTINCTS + s.tree.actions.size
    for (slot in 0 until n) ids.readSet(this, h.known, slot * KNOWN_LONGS)
    for (slot in 0 until n) ids.readPerNode(this, h.skill, slot * nodes)
    for (slot in 0 until n) ids.readPerNode(this, h.lastUsed, slot * nodes)
    for (slot in 0 until n) ids.readPerDeed(this, h.did, slot * deeds)
    for (slot in 0 until n) {
        val before = short().toInt()
        h.action[slot] = ids.action(before).toShort()
        // Whoever was at work on an action that the tree no longer has plans again
        if (before >= 0 && h.action[slot] < 0) h.purpose[slot] = -1
    }
    for (slot in 0 until n) h.doing[slot] = ids.deed(short().toInt()).toShort()
}

/** A repeated id makes `Humans.add` throw, which `SaveCodec.read` reports as damage. */
private fun add(h: Humans, id: Int) {
    if (id < 0) damaged()
    h.add(id)
}

/** The arrays of a person that do not depend on the tech tree, in the order of the file. */
private fun humanColumns(h: Humans): List<Any> = listOf(
    h.sex, h.mother, h.father, h.bornTick, h.tile, h.settlement, h.soul, h.unbornGenes, h.studyDays, h.settledTick,
    h.slowAgeingUntil, h.awayUntil, h.traits, h.looks, h.maxAgeYears, h.tolerance, h.health, h.needs, h.wound, h.clothing, h.harm,
    h.infection, h.infectionDays, h.treated, h.immuneUntil, h.dueTick, h.unbornFather, h.unborn, h.unbornSouls, h.phenomena,
    h.bestSeen, h.bestHandled, h.experience, h.purpose, h.target, h.workLeft, h.home, h.foodDebt, h.met,
)

/** `MIND`: the memories, bonds and languages of living people, in the order of their ids. */
internal fun ByteSink.writeMinds(s: SimState) {
    count(s.minds.size, Limits.MAX_HUMANS)
    for (id in s.minds.keys.sorted()) {
        val mind = s.minds.getValue(id)
        int(id)
        memories(mind.memories)
        bonds(mind.bonds)
        idList(mind.languages)
    }
}

internal fun ChunkSource.readMinds(s: SimState) {
    repeat(count(Limits.MAX_HUMANS, atLeast = 16)) {
        val id = int()
        if (s.minds.put(id, Mind(memories(), bonds(), idList())) != null) damaged()
    }
}

/** `SOUL`: the souls and the queue of those that wait. A soul's arrays are as long as those of a living person. */
internal fun ByteSink.writeSouls(s: SimState) {
    val nodes = s.tree.nodes.size
    count(s.souls.size)
    for (soul in s.souls) {
        require(soul.known.size == KNOWN_LONGS && soul.skill.size == nodes && soul.did.size == INSTINCTS + s.tree.actions.size) {
            "soul ${soul.id} does not fit the tree"
        }
        require(soul.bestSeen.size == SENSES && soul.bestHandled.size == SENSES && soul.experience.size == Counter.entries.size) {
            "soul ${soul.id} holds arrays of the wrong length"
        }
        int(soul.id)
        text(soul.firstName)
        int(soul.waitingSince)
        count(soul.pastLives.size)
        for (life in soul.pastLives) pastLife(life)
        memories(soul.memories)
        bonds(soul.bonds)
        idList(soul.languages)
        long(soul.phenomena)
        bytes(soul.bestSeen)
        bytes(soul.bestHandled)
        shorts(soul.experience)
        longs(soul.known)
        bytes(soul.skill)
        shorts(soul.did)
    }
    count(s.soulQueue.size)
    for (id in s.soulQueue) int(id)
}

internal fun ChunkSource.readSouls(s: SimState, ids: IdMatch) {
    repeat(count()) {
        val id = int()
        val firstName = text()
        val waitingSince = int()
        val pastLives = ArrayList<PastLife>()
        repeat(count()) { pastLives += pastLife() }
        val soul = Soul(
            id = id,
            firstName = firstName,
            waitingSince = waitingSince,
            pastLives = pastLives,
            memories = memories(),
            bonds = bonds(),
            languages = idList(),
            known = LongArray(KNOWN_LONGS),
            skill = ByteArray(s.tree.nodes.size),
            phenomena = long(),
            bestSeen = ByteArray(SENSES).also { bytes(it) },
            bestHandled = ByteArray(SENSES).also { bytes(it) },
            experience = ShortArray(Counter.entries.size).also { shorts(it) },
            did = ShortArray(INSTINCTS + s.tree.actions.size),
        )
        ids.readSet(this, soul.known, 0)
        ids.readPerNode(this, soul.skill, 0)
        ids.readPerDeed(this, soul.did, 0)
        s.souls += soul
    }
    repeat(count(atLeast = 4)) { s.soulQueue.addLast(int()) }
}

private fun ByteSink.pastLife(life: PastLife) {
    text(life.name)
    int(life.bornTick)
    int(life.diedTick)
    int(life.tile)
    byte(life.cause.ordinal)
}

private fun ChunkSource.pastLife() = PastLife(text(), int(), int(), int(), pick(DeathCause.entries))

private fun ByteSink.memories(memories: List<Memory>) {
    count(memories.size)
    for (m in memories) {
        int(m.tick)
        byte(m.kind.ordinal)
        int(m.other)
        int(m.tile)
        text(m.tag)
        byte(m.feeling.toInt())
        float(m.weight)
        text(m.otherName)
    }
}

private fun ChunkSource.memories(): ArrayList<Memory> {
    val memories = ArrayList<Memory>()
    repeat(count()) { memories += Memory(int(), pick(EventKind.entries), int(), int(), textOrNull(), byte(), float(), textOrNull()) }
    return memories
}

private fun ByteSink.bonds(bonds: List<Bond>) {
    count(bonds.size)
    for (b in bonds) {
        int(b.other)
        byte(b.kind.ordinal)
        float(b.strength)
    }
}

private fun ChunkSource.bonds(): ArrayList<Bond> {
    val bonds = ArrayList<Bond>()
    repeat(count()) { bonds += Bond(int(), pick(BondKind.entries), float()) }
    return bonds
}
