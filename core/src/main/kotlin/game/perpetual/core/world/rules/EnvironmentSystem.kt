package game.perpetual.core.world

import game.perpetual.core.behaviour.reachOf
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind

/**
 * One day of weather, water, air and fire (spec 2.4 to 2.10). It runs before people move, so fire and flood harm whoever is
 * still there. The arrays held here are scratch space: nothing in them is needed on the next day.
 *
 * [reach] is how far a person in a slot can fetch from; it is asked only about someone firing clay.
 */
class EnvironmentSystem(private val reach: (SimState, Int) -> Int = ::reachOf) : SimSystem {
    override val name: String = "environment"

    /** For each tile what happens to it today: [BURNING], [BURNT], [FLOODED] and [WARNED]. */
    private var today = ByteArray(0)

    /** The tiles burning at the start of the day, and the queue of a flood. */
    private var tiles = IntArray(0)
    private var burning = 0
    private var flooded = 0

    private val bodyTiles = IntArray(IDS)
    private val freshBody = BooleanArray(IDS)
    private val drowns = BooleanArray(IDS)
    private var freshColumn = BooleanArray(0)

    override fun update(state: SimState, ctx: SimContext) {
        val world = state.world
        if (today.size != world.tiles) {
            today = ByteArray(world.tiles)
            tiles = IntArray(world.tiles)
            freshColumn = BooleanArray(world.side)
        }
        today.fill(0)
        val rng = ctx.rng(Stream.ENVIRONMENT)

        startDrought(state, ctx, rng)
        driftAir(state)
        storms(state, ctx, rng)
        floods(state, ctx, rng)
        lookOverMap(state, ctx, rng)
        burn(state, ctx, rng)
        harm(state, rng)
        acid(state, rng)
        moisture(state)
        fadeTaint(state, rng)
        endDay(state)
        deleteEmptyBodies(state)
        applyHolds(state)
        if (state.tick % WorldRates.REBUILD_EVERY == 0) ctx.resources.rebuild(state)
        hearthSigns(state, ctx, rng)
        workSigns(state, ctx, rng)
    }

    private fun startDrought(state: SimState, ctx: SimContext, rng: Rng) {
        val world = state.world
        if (state.tick % Limits.DAYS_PER_YEAR != 0 || world.droughtDaysLeft > 0) return
        val dryness = maxOf(0f, WorldRates.DROUGHT_RAIN - world.air.rain)
        if (!rng.chance(WorldRates.DROUGHT_CHANCE + WorldRates.DROUGHT_CHANCE_PER_DRY * dryness)) return
        world.droughtDaysLeft = WorldRates.DROUGHT_DAYS
        ctx.events += SimEvent(state.tick, EventKind.DISASTER, tag = DisasterKind.DROUGHT.name, keep = true)
    }

    private fun driftAir(state: SimState) {
        val air = state.world.air
        val base = state.world.airBase
        if (air == base) return
        fun drift(now: Float, to: Float) = now + (to - now) * WorldRates.AIR_DRIFT
        state.world.air = Air(
            oxygen = drift(air.oxygen, base.oxygen),
            carbonDioxide = drift(air.carbonDioxide, base.carbonDioxide),
            poison = drift(air.poison, base.poison),
            warmth = drift(air.warmth, base.warmth),
            rain = drift(air.rain, base.rain),
        )
    }

    /** The natural storm of today and the player's storms, and with them the wind. */
    private fun storms(state: SimState, ctx: SimContext, rng: Rng) {
        val world = state.world
        val rain = world.air.rain
        var windy = false
        if (rng.chance(WorldRates.STORM_CHANCE_PER_RAIN * rain)) {
            windy = true
            val centre = rng.int(world.tiles)
            putOut(state, ctx, rng, centre, WorldRates.STORM_RADIUS)
            strike(state, ctx, rng, centre, WorldRates.STORM_RADIUS)
        }
        for (i in world.storms.indices) {
            val storm = world.storms[i]
            windy = true
            putOut(state, ctx, rng, storm.tile, storm.radius)
            repeat(WorldRates.GREAT_STORM_STRIKES) { strike(state, ctx, rng, storm.tile, storm.radius) }
            forSquare(state, storm.tile, storm.radius) { wear(state, it, WorldRates.GREAT_STORM_SITE_DAMAGE) }
        }
        world.windy = windy || rng.chance(WorldRates.WIND_CHANCE + WorldRates.WIND_CHANCE_PER_RAIN * rain)
    }

    private fun putOut(state: SimState, ctx: SimContext, rng: Rng, centre: TileIndex, radius: Int) {
        forSquare(state, centre, radius) { t ->
            if (state.world.fireDays[t] != NONE && rng.chance(WorldRates.STORM_PUTS_OUT)) {
                endFire(state, ctx, rng, t, fuelAt(state, t), hasWood(state, t))
            }
        }
    }

    /** One lightning strike somewhere in the square of the storm. */
    private fun strike(state: SimState, ctx: SimContext, rng: Rng, centre: TileIndex, radius: Int) {
        val world = state.world
        val side = world.side
        val left = maxOf(0, centre % side - radius)
        val top = maxOf(0, centre / side - radius)
        val x = left + rng.int(minOf(side - 1, centre % side + radius) - left + 1)
        val y = top + rng.int(minOf(side - 1, centre / side + radius) - top + 1)
        val t = y * side + x
        ctx.signs.raise(t, Phenomenon.STATIC_SPARK.ordinal)
        if (isSand(state, t)) ctx.signs.raise(t, Phenomenon.MELTED_SAND.ordinal)
        if (world.moisture[t] < WorldRates.LIGHTNING_MOISTURE) ignite(state, t, byPerson = false)
    }

    private fun isSand(state: SimState, t: TileIndex): Boolean {
        if (state.world.water[t] != NONE) return false
        val material = materialAt(state, t)
        return material.hardness <= WorldRates.SAND_HARDNESS && material.fertility <= WorldRates.SAND_FERTILITY
    }

    /** Each river and lake may flood today (spec 2.6). */
    private fun floods(state: SimState, ctx: SimContext, rng: Rng) {
        val rain = state.world.air.rain
        if (rain <= WorldRates.FLOOD_RAIN) return
        val excess = StrictMath.pow((rain - WorldRates.FLOOD_RAIN).toDouble(), WorldRates.FLOOD_RAIN_POWER).toFloat()
        val chance = WorldRates.FLOOD_CHANCE * excess
        val bodies = state.world.bodies
        for (i in bodies.indices) {
            if (bodies[i].kind != WaterKind.SEA && rng.chance(chance)) flood(state, ctx, rng, bodies[i])
        }
    }

    /** Floods the land around a stretch of [body] and tells of it. Only the first flood of a body in a year stays in the chronicle. */
    private fun flood(state: SimState, ctx: SimContext, rng: Rng, body: WaterBody) {
        val world = state.world
        val id = body.id.toByte()
        var count = 0
        for (t in 0 until world.tiles) if (world.water[t] == id) tiles[count++] = t
        if (count == 0) return
        val start = tiles[rng.int(count)]

        // Outwards from the start, along the body, until the stretch is long enough
        var queued = 0
        var next = 0
        tiles[queued++] = start
        today[start] = QUEUED
        while (next < queued) {
            forSquare(state, tiles[next++], 1) { t ->
                if (queued < WorldRates.FLOOD_STRETCH && today[t] == NONE && world.water[t] == id) {
                    today[t] = QUEUED
                    tiles[queued++] = t
                }
            }
        }

        val reach = if (world.air.rain >= WorldRates.WIDE_FLOOD_RAIN) WorldRates.WIDE_FLOOD_REACH else WorldRates.FLOOD_REACH
        var radius = -1
        for (i in 0 until queued) {
            today[tiles[i]] = NONE
            forSquare(state, tiles[i], reach) { t ->
                if (world.water[t] == NONE) {
                    world.floodDays[t] = WorldRates.FLOOD_DAYS.toByte()
                    radius = maxOf(radius, distance(world.side, start, t))
                }
            }
        }
        if (radius < 0) return
        val keep = !hasFloodThisYear(state, id)
        ctx.events += SimEvent(state.tick, EventKind.DISASTER, other = radius, tile = start, tag = DisasterKind.FLOOD.name, keep = keep)
    }

    /**
     * Whether the chronicle tells of a flood of this year on water that is now of the same body. The events that still wait to go
     * there need no look: a body floods once a day at most.
     */
    private fun hasFloodThisYear(state: SimState, body: Byte): Boolean {
        val firstDay = state.tick - state.tick % Limits.DAYS_PER_YEAR
        for (i in state.chronicle.indices.reversed()) {
            val entry = state.chronicle[i]
            if (entry.tick < firstDay) return false
            val isFlood = entry.kind == EventKind.DISASTER && entry.tag == DisasterKind.FLOOD.name
            if (isFlood && entry.tile >= 0 && state.world.water[entry.tile] == body) return true
        }
        return false
    }

    /** One pass over the map: floods take effect, power fades, and the fires and the water tiles are counted. */
    private fun lookOverMap(state: SimState, ctx: SimContext, rng: Rng) {
        val world = state.world
        burning = 0
        flooded = 0
        bodyTiles.fill(0)
        for (t in 0 until world.tiles) {
            bodyTiles[world.water[t].toInt() and 0xFF]++
            if (world.powered[t] > 0) world.powered[t]--
            if (world.floodDays[t] != NONE && world.water[t] == NONE) flow(state, ctx, rng, t)
            if (world.fireDays[t] != NONE) {
                today[t] = (today[t].toInt() or BURNING).toByte()
                tiles[burning++] = t
            }
        }
    }

    /** A flooded land tile: its fire goes out, and on the first day silt and water do their work. */
    private fun flow(state: SimState, ctx: SimContext, rng: Rng, t: TileIndex) {
        val world = state.world
        val warned = isWarned(state, t)
        today[t] = (if (warned) FLOODED or WARNED else FLOODED).toByte()
        flooded++
        if (world.fireDays[t] != NONE) endFire(state, ctx, rng, t, fuelAt(state, t), hasWood(state, t))
        if (world.floodDays[t].toInt() != WorldRates.FLOOD_DAYS) return
        world.fatigue[t] = maxOf(0, world.fatigue[t] - WorldRates.FLOOD_FATIGUE).toByte()
        val damage = WorldRates.FLOOD_SITE_DAMAGE
        wear(state, t, if (warned) (damage * WorldRates.WARNED_SHARE).toInt() else damage)
    }

    /** Whether a warned settlement has its home close enough to halve the harm of a flood (spec 4.8). */
    private fun isWarned(state: SimState, t: TileIndex): Boolean {
        for (i in state.settlements.indices) {
            val settlement = state.settlements[i]
            if (settlement.aid[Aid.WARNING.ordinal] > 0 && distance(state.world.side, settlement.home, t) <= WorldRates.WARNED_RANGE) {
                return true
            }
        }
        return false
    }

    /** The fires that burnt at the start of the day. What they light now burns from tomorrow. */
    private fun burn(state: SimState, ctx: SimContext, rng: Rng) {
        val world = state.world
        for (i in 0 until burning) {
            val t = tiles[i]
            val fuel = fuelAt(state, t)
            if (world.air.oxygen < Limits.FIRE_OXYGEN || fuel < WorldRates.BURNING_FUEL) {
                endFire(state, ctx, rng, t, fuel, hasWood(state, t))
                continue
            }
            today[t] = (today[t].toInt() or BURNT).toByte()
            if (world.litByPerson[t] == NONE) ctx.signs.raise(t, Phenomenon.NATURAL_FIRE.ordinal)
            val wood = hasWood(state, t)
            burnPlants(state, rng, t)
            wear(state, t, WorldRates.FIRE_SITE_DAMAGE)
            spread(state, rng, t)
            world.fireDays[t]--
            if (world.fireDays[t] == NONE || fuelAt(state, t) < WorldRates.BURNING_FUEL) {
                endFire(state, ctx, rng, t, fuel, wood)
            } else if (wood && !hasWood(state, t)) {
                // By the end of the fire nothing would show that there was wood here
                ctx.signs.raise(t, Phenomenon.CHARRED_WOOD.ordinal)
            }
        }
    }

    private fun burnPlants(state: SimState, rng: Rng, t: TileIndex) {
        val first = t * Limits.MAX_PLANT_SPECIES
        for (i in first until first + Limits.MAX_PLANT_SPECIES) {
            if (state.plants[i] != NONE) state.plants[i] = byChance(rng, state.plants[i] * WorldRates.BURNT_PLANTS).toByte()
        }
    }

    private fun spread(state: SimState, rng: Rng, from: TileIndex) {
        val world = state.world
        val byPerson = world.litByPerson[from] != NONE
        val air = (world.air.oxygen - WorldRates.SPREAD_OXYGEN_FROM) / WorldRates.SPREAD_OXYGEN *
            if (world.windy) WorldRates.WIND_SPREAD else 1f
        forSquare(state, from, 1) { t ->
            // A tile that burnt today does not catch again today
            if (today[t].toInt() and BURNING == 0 && world.fireDays[t] == NONE && canBurn(state, t)) {
                val chance = WorldRates.SPREAD_CHANCE * fuelAt(state, t) / WorldRates.SPREAD_FUEL * air * (1 - world.moisture[t] / 100f)
                if (rng.chance(minOf(WorldRates.MAX_SPREAD_CHANCE, chance))) ignite(state, t, byPerson)
            }
        }
    }

    /** Puts a fire out and leaves its ash (spec 2.8). [fuel] and [wood] are what the tile had when it burnt. */
    private fun endFire(state: SimState, ctx: SimContext, rng: Rng, t: TileIndex, fuel: Float, wood: Boolean) {
        val world = state.world
        world.fireDays[t] = 0
        world.litByPerson[t] = 0
        if (world.water[t] != NONE) return
        world.taint[t] = minOf(100, world.taint[t] + byChance(rng, WorldRates.ASH_TAINT * fuel)).toByte()
        world.fatigue[t] = maxOf(0, world.fatigue[t] - WorldRates.ASH_FATIGUE).toByte()
        if (wood) ctx.signs.raise(t, Phenomenon.CHARRED_WOOD.ordinal)
    }

    private fun hasWood(state: SimState, t: TileIndex): Boolean {
        val first = t * Limits.MAX_PLANT_SPECIES
        for (i in state.plantSpecies.indices) {
            val species = state.plantSpecies[i]
            if (species.woody >= WorldRates.WOOD_VALUE && state.plants[first + species.id] != NONE) return true
        }
        return false
    }

    /** Fire and flood hurt the people and animals that are there (spec 2.6, 2.8). Those off the world are safe. */
    private fun harm(state: SimState, rng: Rng) {
        if (burning == 0 && flooded == 0) return
        val humans = state.humans
        for (slot in 0 until humans.count) {
            if (humans.awayUntil[slot] > state.tick || humans.health[slot] <= 0) continue
            val here = today[humans.tile[slot]].toInt()
            if (here and BURNT != 0) humans.hurt(slot, DeathCause.ACCIDENT, WorldRates.FIRE_HARM)
            if (here and FLOODED != 0 && drowned(rng, here)) humans.hurt(slot, DeathCause.ACCIDENT, WorldRates.SUDDEN_DEATH)
        }

        drowns.fill(true)
        for (i in state.animalSpecies.indices) {
            val species = state.animalSpecies[i]
            drowns[species.id] = species.habitat == Habitat.LAND && !species.flies
        }
        val animals = state.animals
        for (slot in 0 until animals.count) {
            if (animals.health[slot] <= 0) continue
            val here = today[animals.tile[slot]].toInt()
            if (here and BURNT != 0) animals.health[slot] = maxOf(0f, animals.health[slot] - WorldRates.FIRE_HARM)
            if (here and FLOODED != 0 && drowns[animals.species[slot].toInt() and 0xFF] && drowned(rng, here)) {
                animals.health[slot] = 0f
            }
        }
    }

    private fun drowned(rng: Rng, here: Int): Boolean =
        rng.chance(if (here and WARNED != 0) WorldRates.DROWN_CHANCE * WorldRates.WARNED_SHARE else WorldRates.DROWN_CHANCE)

    /** Acid water wears the stone and metal sites on and beside it (spec 2.3). */
    private fun acid(state: SimState, rng: Rng) {
        val world = state.world
        var any = false
        for (i in world.bodies.indices) any = any || world.bodies[i].acid > WorldRates.HARMLESS_ACID
        if (!any) return
        for (t in 0 until world.tiles) {
            if (ACID_WEARS and (1 shl world.siteType[t].toInt()) == 0) continue
            var worst = 0f
            forSquare(state, t, 1) { near ->
                val water = world.water[near].toInt() and 0xFF
                if (water != 0) worst = maxOf(worst, checkNotNull(world.body(water)).acid)
            }
            if (worst > WorldRates.HARMLESS_ACID && rng.chance(worst * WorldRates.ACID_WEAR)) wear(state, t, 1)
        }
    }

    /** Ground moisture of this day's rows, then what the player's storms pour on top (spec 2.6, 8.2). */
    private fun moisture(state: SimState) {
        val world = state.world
        val side = world.side
        freshBody.fill(false)
        for (i in world.bodies.indices) freshBody[world.bodies[i].id] = world.bodies[i].salt <= WorldRates.FRESH_SALT
        val drought = if (world.droughtDaysLeft > 0) WorldRates.DROUGHT_FACTOR else 1f
        val rained = WorldRates.MOISTURE_PER_RAIN * world.air.rain * drought
        val near = WorldRates.WATER_NEARBY

        var y = state.tick % WorldRates.MOISTURE_EVERY
        while (y < side) {
            val dried = WorldRates.DRYING_PER_WARMTH * maxOf(0f, warmthOfRow(state, y) - WorldRates.DRYING_ABOVE)
            for (x in 0 until side) {
                var fresh = false
                for (ny in maxOf(0, y - near)..minOf(side - 1, y + near)) {
                    fresh = fresh || freshBody[world.water[ny * side + x].toInt() and 0xFF]
                }
                freshColumn[x] = fresh
            }
            for (x in 0 until side) {
                val t = y * side + x
                if (world.water[t] != NONE) continue
                var target = rained - dried
                for (nx in maxOf(0, x - near)..minOf(side - 1, x + near)) {
                    if (freshColumn[nx]) {
                        target += WorldRates.MOISTURE_NEAR_WATER
                        break
                    }
                }
                if (world.siteType[t].toInt() == SiteType.CHANNEL.ordinal) target += WorldRates.MOISTURE_CHANNEL
                val now = world.moisture[t].toFloat()
                val step = (target - now).coerceIn(-WorldRates.MOISTURE_STEP, WorldRates.MOISTURE_STEP)
                world.moisture[t] = StrictMath.round((now + step).coerceIn(0f, 100f)).toByte()
            }
            y += WorldRates.MOISTURE_EVERY
        }

        for (i in world.storms.indices) {
            forSquare(state, world.storms[i].tile, world.storms[i].radius) { t ->
                val wetter = world.moisture[t] + WorldRates.GREAT_STORM_MOISTURE
                if (world.water[t] == NONE) world.moisture[t] = minOf(100, wetter).toByte()
            }
        }
    }

    /** Pollution on the ground fades (spec 2.10). Each row has its own day. */
    private fun fadeTaint(state: SimState, rng: Rng) {
        val world = state.world
        var y = state.tick % WorldRates.TAINT_EVERY
        while (y < world.side) {
            for (t in y * world.side until (y + 1) * world.side) {
                val taint = world.taint[t]
                if (taint != NONE) world.taint[t] = (taint - byChance(rng, taint * WorldRates.TAINT_FADE)).toByte()
            }
            y += WorldRates.TAINT_EVERY
        }
    }

    /** Takes a day off the floods, the drought and the storms. */
    private fun endDay(state: SimState) {
        val world = state.world
        for (t in 0 until world.tiles) if (world.floodDays[t] != NONE) world.floodDays[t]--
        if (world.droughtDaysLeft > 0) world.droughtDaysLeft--
        for (i in world.storms.indices.reversed()) {
            if (--world.storms[i].daysLeft <= 0) world.storms.removeAt(i)
        }
    }

    /** A body that has had tiles and has none for a day is gone (spec 2.12). */
    private fun deleteEmptyBodies(state: SimState) {
        val bodies = state.world.bodies
        for (i in bodies.indices.reversed()) {
            val body = bodies[i]
            if (bodyTiles[body.id] > 0) {
                body.emptyDays = 0
            } else if (body.emptyDays >= 0 && ++body.emptyDays >= 1) {
                bodies.removeAt(i)
            }
        }
    }

    /** The values the player holds come back at the end of the day (spec 8.1 `EditTile`). */
    private fun applyHolds(state: SimState) {
        val world = state.world
        for (i in world.holds.indices) {
            val hold = world.holds[i]
            if (world.water[hold.tile] != NONE) continue
            hold.moisture?.let { world.moisture[hold.tile] = it.toByte() }
            hold.fatigue?.let { world.fatigue[hold.tile] = it.toByte() }
            hold.taint?.let { world.taint[hold.tile] = it.toByte() }
        }
    }

    /** A tended hearth leaves charred wood now and then (spec 5.3). */
    private fun hearthSigns(state: SimState, ctx: SimContext, rng: Rng) {
        for (i in state.settlements.indices) {
            val town = state.settlements[i]
            if (town.hearthLit && rng.chance(WorldRates.HEARTH_CHAR_CHANCE)) ctx.signs.raise(town.home, Phenomenon.CHARRED_WOOD.ordinal)
        }
    }

    /**
     * What people's work shows: sand that melts where clay is fired, and sparks from hides and cloth on dry ground (spec 5.3).
     * [game.perpetual.core.contracts.Humans.doing] is what they did the day before. Anyone clothed counts as wearing hides.
     */
    private fun workSigns(state: SimState, ctx: SimContext, rng: Rng) {
        val world = state.world
        val fireClay = didIndex(state, "fireClay")
        val sew = didIndex(state, "sew")
        val weave = didIndex(state, "weave")
        val humans = state.humans
        for (slot in 0 until humans.count) {
            if (humans.awayUntil[slot] > state.tick || humans.health[slot] <= 0) continue
            val doing = humans.doing[slot].toInt()
            val t = humans.tile[slot]
            // Chance first, so that reach and resources are looked up for the few it falls on
            if (doing == fireClay && rng.chance(WorldRates.FIRED_SAND_CHANCE) && canFetch(state, ctx, slot, SAND_AND_HOT_FIRE)) {
                ctx.signs.raise(t, Phenomenon.MELTED_SAND.ordinal)
            }
            val rubbing = humans.clothing[slot] > 0 || doing == sew || doing == weave
            val dry = world.water[t] == NONE && world.moisture[t] < WorldRates.STATIC_MOISTURE
            if (rubbing && dry && rng.chance(WorldRates.STATIC_SPARK_CHANCE)) ctx.signs.raise(t, Phenomenon.STATIC_SPARK.ordinal)
        }
    }

    /** What `doing` holds for a day of this action, or [NEVER] if the tree has no such action. */
    private fun didIndex(state: SimState, action: String): Int {
        val found = state.tree.actions.firstOrNull { it.id == action } ?: return NEVER
        return Instinct.entries.size + found.index
    }

    /** Whether all of [tags] are within reach of the person, or of their home while they are near it (spec 5.5). */
    private fun canFetch(state: SimState, ctx: SimContext, slot: Int, tags: Int): Boolean {
        val here = state.humans.tile[slot]
        val far = reach(state, slot)
        var found = ctx.resources.mask(here, far)
        val town = state.settlement(state.humans.settlement[slot])
        if (town != null && distance(state.world.side, here, town.home) <= WorldRates.HOME_RANGE) {
            found = found or ctx.resources.mask(town.home, far)
        }
        return found and tags == tags
    }

    private fun wear(state: SimState, t: TileIndex, points: Int) {
        val world = state.world
        if (world.siteType[t] == NONE) return
        val left = world.siteCondition[t] - points
        if (left > 0) {
            world.siteCondition[t] = left.toByte()
        } else {
            world.siteType[t] = 0
            world.siteLevel[t] = 0
            world.siteCondition[t] = 0
            world.tended[t] = 0
        }
    }

    /** [value] as a whole number, rounded up with the chance of its fraction. */
    private fun byChance(rng: Rng, value: Float): Int {
        val whole = value.toInt()
        return if (rng.chance(value - whole)) whole + 1 else whole
    }

    /** The tiles within [radius] of [centre], itself included, in the order of their index. */
    private inline fun forSquare(state: SimState, centre: TileIndex, radius: Int, action: (TileIndex) -> Unit) {
        val side = state.world.side
        val x = centre % side
        val y = centre / side
        for (ny in maxOf(0, y - radius)..minOf(side - 1, y + radius)) {
            for (nx in maxOf(0, x - radius)..minOf(side - 1, x + radius)) action(ny * side + nx)
        }
    }

    private fun distance(side: Int, a: TileIndex, b: TileIndex): Int =
        maxOf(StrictMath.abs(a % side - b % side), StrictMath.abs(a / side - b / side))

    private companion object {
        const val BURNING = 1
        const val BURNT = 2
        const val FLOODED = 4
        const val WARNED = 8
        const val QUEUED: Byte = 16

        /** Water bodies and species both have ids below this. */
        const val IDS = 256

        /** A value that `doing` never holds: it is -1 for no work at all. */
        const val NEVER = -2

        val SAND_AND_HOT_FIRE = (1 shl ResourceTag.SAND.ordinal) or (1 shl ResourceTag.HOT_FIRE.ordinal)

        /** A bit per [SiteType] built of stone or metal. */
        val ACID_WEARS = listOf(
            SiteType.STONE_HOUSE,
            SiteType.CONCRETE_HOUSE,
            SiteType.TOWER,
            SiteType.BRIDGE,
            SiteType.WALL,
            SiteType.POWER_WORKS,
        ).fold(0) { mask, type -> mask or (1 shl type.ordinal) }
    }
}
