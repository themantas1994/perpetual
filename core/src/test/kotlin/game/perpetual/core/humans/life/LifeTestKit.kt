package game.perpetual.core.humans

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.fixtureTree
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState

/** Stands in for what other assignments give: genes and names (B7), effects (B2) and souls (B12). It writes down the calls. */
internal open class TestCalls : LifeCalls {
    /** By person id: what `bestEffect` gives them in every mode asked. */
    val effects = LinkedHashMap<Int, Float>()

    /** Ids of people for whom `canDo` is true. */
    val able = LinkedHashSet<Int>()

    /** What was asked of the souls, in order, such as `release 7`. */
    val souls = ArrayList<String>()
    var named = 0

    override fun randomGenes(rng: Rng): Genes = Genes(
        FloatArray(8) { rng.float() },
        FloatArray(6) { rng.float() },
        108f + rng.float() * 24f,
        floatArrayOf(3.5f + rng.float() / 10, 8.5f, 3.07f, 3f, 3f),
    )

    override fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes = Genes(
        FloatArray(8) { ((a.traits[it] + b.traits[it]) / 2 + rng.normal(0f, 0.08f)).coerceIn(0f, 1f) },
        FloatArray(6) { ((a.looks[it] + b.looks[it]) / 2 + rng.normal(0f, 0.08f)).coerceIn(0f, 1f) },
        ((a.maxAgeYears + b.maxAgeYears) / 2 + rng.normal(0f, 3f)).coerceIn(108f, 132f),
        FloatArray(5) { (a.tolerance[it] + b.tolerance[it]) / 2 },
    )

    /** `Kid1`, `Kid2` and so on: never taken. */
    override fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String {
        var name: String
        do name = "Kid${++named}" while (taken(name))
        return name
    }

    override fun bestEffect(s: SimState, slot: Int, mode: Mode, ctx: SimContext): Float = effects[s.humans.id[slot]] ?: 0f

    override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean = s.humans.id[slot] in able

    override fun onDeath(s: SimState, id: Int, cause: DeathCause, ctx: SimContext) {
        check(s.humans.slotOf(id) >= 0) { "the soul is copied before the body is removed" }
        souls += "death $id $cause"
    }

    override fun claimSoul(s: SimState): Int {
        val soul = s.soulQueue.removeFirst()
        souls += "claim $soul"
        return soul
    }

    override fun releaseSoul(s: SimState, soul: Int) {
        souls += "release $soul"
        s.soulQueue.addFirst(soul)
    }

    override fun inhabit(s: SimState, child: Int, soul: Int) {
        s.humans.soul[s.humans.slotOf(child)] = soul
        souls += "inhabit $child $soul"
    }

    override fun setPerpetual(s: SimState, human: Int, value: Boolean, ctx: SimContext) {
        s.humans.soul[s.humans.slotOf(human)] = s.nextId++
        souls += "set $human $value"
    }
}

/** One person day after another on a small world where nothing harms by itself. */
internal class Life(val s: SimState = calmState(), val calls: TestCalls = TestCalls(), seed: Long = 1) {
    val ctx: FakeContext = makeContext(seed, s)
    val system = LifecycleSystem(calls)
    val events = ArrayList<SimEvent>()

    /** One day of the lifecycle. The events of the day are kept in [events]. */
    fun day() {
        system.update(s, ctx)
        events += s.events
        s.events.clear()
        s.tick++
    }

    fun days(n: Int) = repeat(n) { day() }

    fun deaths() = events.filter { it.kind == EventKind.DEATH }

    fun births() = events.filter { it.kind == EventKind.BIRTH }
}

/** Mild air without seasons to speak of on the middle rows, so that default people are neither hot nor cold. */
internal fun calmState(side: Int = 16, tree: game.perpetual.core.contracts.TechTree = fixtureTree): SimState = makeState(side, tree) {
    world.airBase = world.airBase.copy(warmth = 5f)
    world.air = world.airBase
}

internal fun SimState.slot(id: Int): Int = humans.slotOf(id)

internal fun SimState.need(id: Int, need: Need): Float = humans.needs[slot(id) * 5 + need.ordinal]

internal fun SimState.setNeed(id: Int, need: Need, value: Float) {
    humans.needs[slot(id) * 5 + need.ordinal] = value
}

internal fun SimState.trait(id: Int, trait: Trait, value: Float) {
    humans.traits[slot(id) * 8 + trait.ordinal] = value
}

internal fun SimState.tolerance(id: Int, tol: Tol, value: Float) {
    humans.tolerance[slot(id) * 5 + tol.ordinal] = value
}

internal fun SimState.years(id: Int): Float = (tick - humans.bornTick[slot(id)]) / 365f

internal fun SimState.addSettlement(home: Int = world.tiles / 2 + world.side / 2): Settlement {
    val made = Settlement(nextId++, "Home", home, 0, -1, 0, 0, FloatArray(22), false, 0f, 0f)
    settlements += made
    return made
}

internal fun SimState.addHome(tile: Int, type: SiteType = SiteType.HUT) {
    world.siteType[tile] = type.ordinal.toByte()
    world.siteCondition[tile] = 100
}

internal fun SimState.person(sex: Sex = Sex.F, age: Int = 20, settlement: Int = -1, tile: Int? = null): Int = makeHuman { slot ->
    this.sex[slot] = sex.ordinal.toByte()
    bornTick[slot] = this@person.tick - age * 365
    this.settlement[slot] = settlement
    if (tile != null) this.tile[slot] = tile
}

internal fun SimState.bond(a: Int, b: Int, kind: BondKind = BondKind.PARTNER, strength: Float = 60f) {
    minds.getValue(a).bonds += Bond(b, kind, strength)
    minds.getValue(b).bonds += Bond(a, kind, strength)
}

/** Makes the woman [mother] due at [due], with [n] children of her own genes on the way, and reserves their places. */
internal fun SimState.pregnant(mother: Int, due: Int = tick, father: Int = -1, n: Int = 1, souls: IntArray = IntArray(0)) {
    check(PopulationCap.tryReserve(this, n))
    val h = humans
    val slot = slot(mother)
    h.dueTick[slot] = due
    h.unbornFather[slot] = father
    h.unborn[slot] = n.toByte()
    for (child in 0 until n) {
        val at = slot * 40 + child * 20
        h.traits.copyInto(h.unbornGenes, at, slot * 8, slot * 8 + 8)
        h.looks.copyInto(h.unbornGenes, at + 8, slot * 6, slot * 6 + 6)
        h.unbornGenes[at + 14] = h.maxAgeYears[slot]
        h.tolerance.copyInto(h.unbornGenes, at + 15, slot * 5, slot * 5 + 5)
        h.unbornSouls[slot * 2 + child] = souls.getOrElse(child) { -1 }
    }
}

/** Who is on the way in all pregnancies together; [SimState.unborn] must say the same. */
internal fun SimState.carried(): Int = (0 until humans.count).sumOf { humans.unborn[it].toInt() }
