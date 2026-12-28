package game.perpetual.core.engine

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.MapMode
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Snapshot
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WorldStats
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.poisonAt

/** Draws a state into a [Snapshot] (spec 9.5). It reads the state and nothing else. */
internal class SnapshotPainter(private val state: SimState) {
    private val world = state.world

    /** For the maps of people: what is known on each tile, -1 where nobody stands. */
    private val knownOnTile = IntArray(world.tiles)
    private var news: List<SimEvent> = emptyList()
    private var newsFrom = 0

    fun fill(s: Snapshot, mode: MapMode, deposit: Deposit?) {
        require(s.side == world.side) { "a snapshot of side ${s.side} cannot hold a world of side ${world.side}" }
        s.tick = state.tick
        ground(s.tileColour, mode, deposit)
        overlay(s.overlay)
        animals(s)
        people(s)
        s.news = latestNews()
        s.stats = stats()
    }

    private fun ground(colours: IntArray, mode: MapMode, deposit: Deposit?) {
        when (mode) {
            MapMode.NORMAL -> normal(colours)
            MapMode.FERTILITY -> onLand(colours) { t -> ramp(fertility(t)) }
            MapMode.MOISTURE -> onLand(colours) { t -> ramp(world.moisture[t] / PERCENT) }
            MapMode.POISON -> poison(colours)
            MapMode.WARMTH -> warmth(colours)
            MapMode.SETTLEMENTS -> settlements(colours)
            MapMode.KNOWLEDGE -> knowledge(colours)
            MapMode.DEPOSIT -> onLand(colours) { t -> ramp(left(t, deposit) / TEN) }
        }
    }

    private fun normal(colours: IntArray) {
        val side = world.side
        for (y in 0 until side) {
            // Warmth depends on the row and the day alone (spec 2.4)
            val below = FREEZING - effectiveWarmth(state, y * side)
            val snow = if (below > 0f) SNOW_AT_FREEZING + SNOW_MORE * below / FREEZING else 0f
            for (t in y * side until (y + 1) * side) {
                val body = world.water[t].toInt() and 0xFF
                val colour = if (body == 0) land(t) else water(world.body(body))
                colours[t] = mix(colour, SNOW, snow)
            }
        }
    }

    /** The material's colour, turned towards that of the plant with the most biomass. */
    private fun land(t: Int): Int {
        val material = world.materials[world.material[t].toInt() and 0xFF]
        var most = 0
        var plant = 0
        val species = state.plantSpecies
        for (i in species.indices) {
            val biomass = state.plants[t * Limits.MAX_PLANT_SPECIES + species[i].id].toInt()
            if (biomass > most) {
                most = biomass
                plant = species[i].colour
            }
        }
        return mix(material.colour, plant, PLANT_SHARE * most / PERCENT)
    }

    private fun water(body: WaterBody?): Int {
        if (body == null) return FRESH_WATER
        return mix(mix(FRESH_WATER, SALT_WATER, body.salt / TEN), FOUL_WATER, body.poison / TEN)
    }

    private inline fun onLand(colours: IntArray, colour: (Int) -> Int) {
        for (t in 0 until world.tiles) colours[t] = if (world.water[t].toInt() == 0) colour(t) else PLAIN_WATER
    }

    private fun fertility(t: Int): Float {
        val material = world.materials[world.material[t].toInt() and 0xFF]
        return material.fertility / TEN * (1f - TIRED_SHARE * world.fatigue[t] / PERCENT)
    }

    /** Richness times the part not yet mined (spec 2.2). */
    private fun left(t: Int, deposit: Deposit?): Float {
        if (deposit == null) return 0f
        val material = world.materials[world.material[t].toInt() and 0xFF]
        return material.deposits[deposit.ordinal] * (1f - world.mined[t] / PERCENT)
    }

    private fun poison(colours: IntArray) {
        for (t in 0 until world.tiles) {
            val body = world.water[t].toInt() and 0xFF
            colours[t] = if (body == 0) {
                ramp(poisonAt(state, t) / TEN)
            } else {
                val poison = world.body(body)?.poison ?: 0f
                if (poison > 0f) ramp(poison / TEN) else PLAIN_WATER
            }
        }
    }

    /** Water is a shade darker, so that the coast still shows. */
    private fun warmth(colours: IntArray) {
        val side = world.side
        for (y in 0 until side) {
            val land = ramp(effectiveWarmth(state, y * side) / TEN)
            val water = mix(land, BLACK, WATER_SHADE)
            for (t in y * side until (y + 1) * side) colours[t] = if (world.water[t].toInt() == 0) land else water
        }
    }

    private fun settlements(colours: IntArray) {
        onLand(colours) { PLAIN_LAND }
        val h = state.humans
        for (slot in 0 until h.count) {
            val id = h.settlement[slot]
            if (id < 0) continue
            colours[h.tile[slot]] = settlementColour(id)
            val home = h.home[slot]
            if (home >= 0) colours[home] = settlementColour(id)
        }
        val side = world.side
        for (i in state.settlements.indices) {
            val town = state.settlements[i]
            val x = town.home % side
            val y = town.home / side
            for (ny in maxOf(0, y - 1)..minOf(side - 1, y + 1)) {
                for (nx in maxOf(0, x - 1)..minOf(side - 1, x + 1)) colours[ny * side + nx] = settlementColour(town.id)
            }
        }
    }

    private fun settlementColour(id: Int): Int = SETTLEMENT_COLOURS[id % SETTLEMENT_COLOURS.size]

    /** Each tile with people shows the one there who knows most. The square root keeps the first few nodes visible. */
    private fun knowledge(colours: IntArray) {
        knownOnTile.fill(-1)
        val h = state.humans
        for (slot in 0 until h.count) {
            var nodes = 0
            for (i in slot * KNOWN_LONGS until (slot + 1) * KNOWN_LONGS) nodes += h.known[i].countOneBits()
            val tile = h.tile[slot]
            if (nodes > knownOnTile[tile]) knownOnTile[tile] = nodes
        }
        val all = maxOf(1, state.tree.nodes.size).toFloat()
        for (t in 0 until world.tiles) {
            val nodes = knownOnTile[t]
            colours[t] = when {
                nodes >= 0 -> ramp(StrictMath.sqrt((nodes / all).toDouble()).toFloat())
                world.water[t].toInt() == 0 -> PLAIN_LAND
                else -> PLAIN_WATER
            }
        }
    }

    private fun overlay(overlay: ByteArray) {
        for (t in 0 until world.tiles) {
            var bits = world.siteType[t].toInt()
            if (world.floodDays[t] > 0) bits = bits or FLOOD_BIT
            if (world.fireDays[t] > 0) bits = bits or FIRE_BIT
            overlay[t] = bits.toByte()
        }
    }

    private fun animals(s: Snapshot) {
        val a = state.animals
        s.animalCount = a.count
        a.id.copyInto(s.animalId, endIndex = a.count)
        a.tile.copyInto(s.animalTile, endIndex = a.count)
        a.species.copyInto(s.animalSpecies, endIndex = a.count)
    }

    private fun people(s: Snapshot) {
        val h = state.humans
        s.humanCount = h.count
        h.id.copyInto(s.humanId, endIndex = h.count)
        h.tile.copyInto(s.humanTile, endIndex = h.count)
        for (slot in 0 until h.count) {
            var flags = 0
            if (h.soul[slot] >= 0) flags = flags or PERPETUAL
            if (h.infection[slot] >= 0) flags = flags or SICK
            if (state.tick - h.bornTick[slot] < ADULT_FROM_DAYS) flags = flags or CHILD
            s.humanFlags[slot] = flags.toByte()
        }
        for (i in state.pins.indices) {
            val slot = h.slotOf(state.pins[i])
            if (slot >= 0) s.humanFlags[slot] = (s.humanFlags[slot].toInt() or FOLLOWED).toByte()
        }
    }

    /** The chronicle only grows, so the same list serves until it has. */
    private fun latestNews(): List<SimEvent> {
        if (state.chronicle.size != newsFrom) {
            newsFrom = state.chronicle.size
            news = state.chronicle.takeLast(NEWS)
        }
        return news
    }

    private fun stats(): WorldStats {
        val h = state.humans
        var perpetuals = 0
        for (slot in 0 until h.count) if (h.soul[slot] >= 0) perpetuals++
        var nodesKnown = 0
        for (holders in state.nodeState) if (holders == HELD_BY_THE_LIVING) nodesKnown++
        return WorldStats(
            people = h.count,
            unborn = state.unborn,
            perpetuals = perpetuals,
            waitingSouls = state.soulQueue.size,
            animals = state.animals.count,
            settlements = state.settlements.size,
            nodesKnown = nodesKnown,
        )
    }

    private companion object {
        const val PERPETUAL = 1
        const val SICK = 2
        const val CHILD = 4
        const val FOLLOWED = 8

        /** "Children under 12" (spec 4.3). */
        const val ADULT_FROM_DAYS = 12 * Limits.DAYS_PER_YEAR
        const val FLOOD_BIT = 0x20
        const val FIRE_BIT = 0x40
        const val NEWS = 20
        const val KNOWN_LONGS = 6
        const val HELD_BY_THE_LIVING: Byte = 1

        const val TEN = 10f
        const val PERCENT = 100f
        const val PLANT_SHARE = 0.7f
        const val TIRED_SHARE = 0.7f
        const val FREEZING = 4.3f
        const val SNOW_AT_FREEZING = 0.25f
        const val SNOW_MORE = 0.5f
        const val WATER_SHADE = 0.3f

        val BLACK = 0xFF000000.toInt()
        val SNOW = 0xFFF2F5F8.toInt()
        val FRESH_WATER = 0xFF3F7CB8.toInt()
        val SALT_WATER = 0xFF1F4E7A.toInt()
        val FOUL_WATER = 0xFF7D6A8C.toInt()
        val PLAIN_LAND = 0xFF55524A.toInt()
        val PLAIN_WATER = 0xFF10141C.toInt()
        val SETTLEMENT_COLOURS = intArrayOf(
            0xFFE6B800.toInt(), 0xFF2E86DE.toInt(), 0xFFD6453D.toInt(), 0xFF7BC96F.toInt(),
            0xFFB565C9.toInt(), 0xFFF28C28.toInt(), 0xFF34C7C0.toInt(), 0xFFF27EB0.toInt(),
            0xFFC9D45C.toInt(), 0xFF8C7BE6.toInt(), 0xFFA9744F.toInt(), 0xFFE8E8E8.toInt(),
        )

        /** From little to much. Brightness rises all the way, so the order shows without telling the hues apart. */
        val RAMP = intArrayOf(0xFF1B1F3A.toInt(), 0xFF3B5B8C.toInt(), 0xFF4FA39A.toInt(), 0xFFF2E66B.toInt())

        /** The colour for a value from 0 to 1. */
        fun ramp(value: Float): Int {
            val at = value.coerceIn(0f, 1f) * (RAMP.size - 1)
            val i = minOf(at.toInt(), RAMP.size - 2)
            return mix(RAMP[i], RAMP[i + 1], at - i)
        }

        /** The share [t] of the way from [a] to [b], fully opaque. */
        fun mix(a: Int, b: Int, t: Float): Int {
            var colour = BLACK
            for (shift in 16 downTo 0 step 8) {
                val from = a ushr shift and 0xFF
                val to = b ushr shift and 0xFF
                colour = colour or ((from + (to - from) * t + 0.5f).toInt() shl shift)
            }
            return colour
        }
    }
}
