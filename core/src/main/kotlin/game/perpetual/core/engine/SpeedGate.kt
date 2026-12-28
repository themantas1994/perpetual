package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Signs
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Tick
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.EnvironmentSystem

/**
 * The first speed gate (spec 12.5): 10,000 stand-in people in a world of the largest size. It has no clock, so whoever runs it
 * times [Simulation.step]:
 * ```
 * val simulation = SpeedGate.simulation()
 * repeat(ticks) { simulation.step() }
 * ```
 * The gate is passed with [NEEDED_TICKS_PER_SECOND] on the phone.
 */
object SpeedGate {
    const val SIDE = 256
    const val PEOPLE = 10_000
    const val NEEDED_TICKS_PER_SECOND = 60

    /** A world with rivers to walk round, plants to eat in half of its blocks and [people] stand-ins spread over the land. */
    fun state(side: Int = SIDE, people: Int = PEOPLE, seed: Long = 1): SimState {
        val spec = WorldSpec(
            seed = seed,
            side = side,
            seaLevel = 0.45f,
            latitude = 2f,
            richness = 1f,
            air = Air(oxygen = 7f, carbonDioxide = 4f, poison = 0f, warmth = 6.5f, rain = 5f),
            founders = 0,
            perpetualFounders = 0,
        )
        val state = SimState(spec, TechTree(emptyList(), emptyList(), emptyList(), 0))
        val rng = createRng(seed, Stream.WORLD_GEN)
        land(state)
        repeat(people) { person(state, rng) }
        return state
    }

    /** The gate with the real world rules and resource index. When [strict], a value out of range stops it. */
    fun simulation(state: SimState = state(), strict: Boolean = false): Simulation = Simulation(
        state,
        listOf(EnvironmentSystem(), StandInPeople()),
        handlers = emptyList(),
        signs = NoSigns,
        resources = DistanceResourceIndex(),
        strict = strict,
    )

    private fun land(state: SimState) {
        val world = state.world
        val side = world.side
        world.materials += Material(0, "Loam", 0xFF7A5C3A.toInt(), 2f, 0f, 7f, 0f, 0f, FloatArray(Deposit.entries.size))
        world.bodies += WaterBody(RIVER, "River", WaterKind.RIVER, salt = 0f, poison = 0f, acid = 1f, nourishment = 5f)
        val grain = PlantSpecies(
            0,
            "Wild grain",
            0xFFC2B04A.toInt(),
            growth = 0.22f,
            woody = 0f,
            fibre = 2f,
            edible = 8f,
            sap = 0f,
            habitat = Habitat.LAND,
            tolerance = floatArrayOf(5f, 8.5f, 3f, 2f, 3f),
            alive = true,
        )
        state.plantSpecies += grain
        for (t in 0 until world.tiles) {
            val x = t % side
            val y = t / side
            // A river every 32 tiles, with a ford every 16
            if (x % 32 == 16 && y % 16 >= 2) {
                world.water[t] = RIVER.toByte()
                continue
            }
            world.moisture[t] = 50
            if ((x / 8 + y / 8) % 2 == 0) state.plants[t * 24 + grain.id] = 40
        }
    }

    private fun person(state: SimState, rng: Rng) {
        val world = state.world
        var tile = rng.int(world.tiles)
        while (world.water[tile].toInt() != 0) tile = rng.int(world.tiles)
        val h = state.humans
        val slot = h.add(state.nextId++)
        h.tile[slot] = tile
        h.sex[slot] = rng.int(2).toByte()
        h.bornTick[slot] = -rng.int(60 * 365)
        h.traits.fill(0.5f, slot * 8, (slot + 1) * 8)
        h.looks.fill(0.5f, slot * 6, (slot + 1) * 6)
        h.maxAgeYears[slot] = 120f
        floatArrayOf(3.5f, 8.5f, 3f, 3f, 3f).copyInto(h.tolerance, slot * 5)
        h.health[slot] = 100f
        for (need in Need.entries) h.needs[slot * 5 + need.ordinal] = rng.float() * 100f
        h.needs[slot * 5 + Need.COLD.ordinal] = 0f
    }

    private const val RIVER = 1

    /** Signs come with B10. The stand-ins raise none. */
    private object NoSigns : Signs {
        override fun raise(tile: TileIndex, phenomenon: Int) = Unit

        override fun near(tile: TileIndex): Long = 0

        override fun roll(tick: Tick) = Unit
    }
}

/**
 * People who do only as much as the first speed gate asks (spec 12.5): their needs rise, they walk, and each looks up one resource
 * tag a day. They are never born and never die.
 */
class StandInPeople : SimSystem {
    override val name: String = "stand-in people"

    override fun update(state: SimState, ctx: SimContext) {
        val h = state.humans
        val needs = h.needs
        val rng = ctx.rng(Stream.BEHAVIOUR)
        for (slot in 0 until h.count) {
            val first = slot * 5
            val hunger = first + Need.HUNGER.ordinal
            val thirst = first + Need.THIRST.ordinal
            val fatigue = first + Need.FATIGUE.ordinal
            val social = first + Need.SOCIAL.ordinal
            needs[hunger] = minOf(FULL, needs[hunger] + HUNGER_A_DAY)
            needs[thirst] = minOf(FULL, needs[thirst] + THIRST_A_DAY)
            needs[fatigue] = minOf(FULL, needs[fatigue] + FATIGUE_A_DAY)
            needs[social] = minOf(FULL, needs[social] + SOCIAL_A_DAY)
            if (needs[fatigue] >= TIRED) needs[fatigue] -= SLEEP

            // The one tag check of the day, for whichever of the two presses more
            val wanted = if (needs[thirst] >= needs[hunger]) thirst else hunger
            val tag = if (wanted == thirst) ResourceTag.FRESH_WATER else ResourceTag.EDIBLE
            if (ctx.resources.distance(tag, h.tile[slot]) <= REACH) needs[wanted] = 0f

            walk(state, slot, rng)
        }
    }

    /** Up to 4 tiles straight towards the target. A new one is picked nearby on arrival, or when water is in the way. */
    private fun walk(state: SimState, slot: Int, rng: Rng) {
        val world = state.world
        val side = world.side
        val h = state.humans
        var x = h.tile[slot] % side
        var y = h.tile[slot] / side
        var target = h.target[slot]
        if (target < 0 || target == h.tile[slot]) {
            val tx = (x + rng.int(2 * ROAM + 1) - ROAM).coerceIn(0, side - 1)
            val ty = (y + rng.int(2 * ROAM + 1) - ROAM).coerceIn(0, side - 1)
            target = ty * side + tx
        }
        val tx = target % side
        val ty = target / side
        for (step in 0 until TILES_A_DAY) {
            if (x == tx && y == ty) break
            val nx = x + (tx - x).coerceIn(-1, 1)
            val ny = y + (ty - y).coerceIn(-1, 1)
            if (world.water[ny * side + nx].toInt() != 0) {
                target = -1
                break
            }
            x = nx
            y = ny
        }
        h.tile[slot] = y * side + x
        h.target[slot] = target
    }

    /** The needs as in spec 4.3 and the pace as in 4.5. */
    private companion object {
        const val FULL = 100f
        const val HUNGER_A_DAY = 14f
        const val THIRST_A_DAY = 34f
        const val FATIGUE_A_DAY = 25f
        const val SOCIAL_A_DAY = 5f
        const val TIRED = 70f
        const val SLEEP = 35f
        const val REACH = 5
        const val TILES_A_DAY = 4
        const val ROAM = 16
    }
}
