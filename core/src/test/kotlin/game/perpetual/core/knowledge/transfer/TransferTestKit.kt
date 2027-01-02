package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState

/** A map of 32 tiles a side with the shipped tree. */
internal fun transferState(): SimState = makeState(side = 32, tree = gameTree) { nextId = 1000 }

/** Everything that a node could need is within reach, and reach is 5. */
internal fun SimState.everywhere(ctx: FakeContext = makeContext(1, this)): FakeContext {
    for (tag in ResourceTag.entries) ctx.resources.distances[tag] = 0
    return ctx
}

internal fun SimState.tileAt(x: Int, y: Int): Int = y * world.side + x

/** Adds a person of [years] at (x, y) who knows [knows], and returns their slot. */
internal fun SimState.soulless(x: Int = 16, y: Int = 16, years: Int = 20, vararg knows: String): Int {
    val id = makeHuman { slot ->
        tile[slot] = this@soulless.tileAt(x, y)
        bornTick[slot] = this@soulless.tick - years * 365
    }
    val slot = humans.slotOf(id)
    teach(slot, *knows)
    return slot
}

internal fun SimState.node(id: String): Int = tree.node(id).index

internal fun SimState.skill(slot: Int, node: String): Int = humans.skill[slot * tree.nodes.size + node(node)].toInt()

internal fun SimState.setSkill(slot: Int, node: String, value: Int) {
    humans.skill[slot * tree.nodes.size + node(node)] = value.toByte()
}

internal fun SimState.memory(slot: Int, value: Float) {
    humans.traits[slot * Trait.entries.size + Trait.MEMORY.ordinal] = value
}

internal fun SimState.speaks(slot: Int, vararg languages: Int) {
    minds.getValue(humans.id[slot]).languages = languages
}

/** A new language, parted from [parent] on day [split]. */
internal fun SimState.language(parent: Int = -1, split: Int = 0): Int {
    val id = nextId++
    languages += Language(id, parent, split)
    return id
}

internal fun SimState.record(
    node: String,
    x: Int = 16,
    y: Int = 16,
    material: RecordMaterial = RecordMaterial.CLAY,
    language: Int = -1,
    condition: Float = 100f,
): Record = Record(nextId++, node(node), tileAt(x, y), language, material, -1, tick, condition).also { records += it }

internal fun SimState.town(x: Int = 16, y: Int = 16): Settlement =
    Settlement(nextId++, "Town", tileAt(x, y), 0, -1, 0, 0, FloatArray(22), false, 0f, 0f).also { settlements += it }

/** Runs [system] for [days] days, one tick after the other. */
internal fun SimState.run(system: TransferSystem, ctx: FakeContext, days: Int) {
    repeat(days) {
        system.update(this, ctx)
        tick++
    }
}
