package game.perpetual.core.perpetual

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.humans.LifecycleSystem
import game.perpetual.core.humans.MemorySystem
import game.perpetual.core.humans.calmState
import game.perpetual.core.humans.kill
import game.perpetual.core.humans.slot

/** A small world with the real lifecycle, perpetual and memory systems, in the order of a tick. */
internal class Town(tree: TechTree = fixtureTree, val s: SimState = calmState(tree = tree), seed: Long = 1) {
    val ctx: FakeContext = makeContext(seed, s)
    private val perpetual = PerpetualSystem()
    private val systems = listOf(LifecycleSystem(), perpetual, MemorySystem())
    val events = ArrayList<SimEvent>()

    /** One tick. Nobody goes hungry, thirsty or cold, so only what a test arranges harms anyone. */
    fun day() {
        val h = s.humans
        h.needs.fill(0f, 0, h.count * 5)
        for (system in systems) system.update(s, ctx)
        events += s.events
        s.events.clear()
        s.tick++
    }

    /** What this module's system does in a tick, alone. */
    fun perpetualDay() = perpetual.update(s, ctx)

    fun days(n: Int) = repeat(n) { day() }

    fun die(id: Int, cause: DeathCause = DeathCause.ACCIDENT) = kill(s, id, cause, ctx)

    fun rebirths(): List<SimEvent> = (events + s.events).filter { it.kind == EventKind.REBIRTH }
}

/** Makes the person a Perpetual and returns their soul. */
internal fun Town.perpetual(id: Int): Soul {
    setPerpetual(s, id, true, ctx)
    return s.soulOf(id)
}

internal fun SimState.soulOf(human: Int): Soul = soul(humans.soul[slot(human)])

internal fun SimState.soul(id: Int): Soul = souls.single { it.id == id }

/** A soul that waits, made by the death of a Perpetual made for it. */
internal fun Town.waitingSoul(id: Int): Soul {
    val soul = perpetual(id)
    die(id)
    return soul
}

internal fun memory(tick: Int, tile: Int, feeling: Int, weight: Float = 50f) =
    Memory(tick, EventKind.FIRST_SIGHT, -1, tile, "sparks", feeling.toByte(), weight)
