package game.perpetual.core.nature

import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.world.effectiveWarmth

/**
 * One day of animals (spec 3.4). A third of them live three days each; who is near whom is taken from where everybody stood in the
 * morning. Slots do not move in between: whoever dies is taken away at the end. The arrays are scratch space.
 */
internal class AnimalLife(private val bestEffect: BestEffect) {
    private val attacks = Attacks(bestEffect)
    private val water = DrinkMap()

    // By species
    private val counts = IntArray(Limits.MAX_ANIMAL_SPECIES)
    private val ceilings = FloatArray(Limits.MAX_ANIMAL_SPECIES)

    /** A bit for each species that eats this one, and for each that this one eats. */
    private val huntedBy = LongArray(Limits.MAX_ANIMAL_SPECIES)
    private val hunts = LongArray(Limits.MAX_ANIMAL_SPECIES)

    /** The plants of its diet, the most nourishing first, and the energy of one point of each. */
    private val foods = Array(Limits.MAX_ANIMAL_SPECIES) { IntArray(0) }
    private val worth = Array(Limits.MAX_ANIMAL_SPECIES) { FloatArray(0) }
    private val diet = IntArray(Limits.MAX_ANIMAL_SPECIES)

    // By tile
    private var warmthOfRow = FloatArray(0)
    private var firstHere = IntArray(0)

    /** A bit for each hunting species within 2 tiles, and [ARMED] for people who know arms. */
    private var danger = LongArray(0)
    private var stores = IntArray(0)

    /** A bit for each plant that can be grazed here today, or [UNSEEN]. Many animals look at the same tiles. */
    private var pasture = IntArray(0)

    private val nextHere = IntArray(Limits.MAX_ANIMALS)

    /** By tile and slot, the people who know arms, and the effect of their best, [UNKNOWN] until it is asked for. */
    private var firstArmed = IntArray(0)
    private val nextArmed = IntArray(Limits.MAX_HUMANS)
    private val armedEffect = FloatArray(Limits.MAX_HUMANS)

    fun update(state: SimState, ctx: SimContext, rng: Rng) {
        prepare(state)
        val animals = state.animals
        escape(state)
        bury(state, ctx)
        lookRound(state)
        markStores(state)

        val count = animals.count
        var slot = state.tick % NatureRates.ANIMAL_EVERY
        while (slot < count) {
            if (animals.health[slot] > 0) live(state, ctx, rng, slot)
            slot += NatureRates.ANIMAL_EVERY
        }

        unmarkStores(state)
        bury(state, ctx)
        tellOfExtinctions(state, ctx)
    }

    private fun prepare(state: SimState) {
        val world = state.world
        if (firstHere.size != world.tiles) {
            warmthOfRow = FloatArray(world.side)
            firstHere = IntArray(world.tiles)
            danger = LongArray(world.tiles)
            stores = IntArray(world.tiles) { NOBODY }
            pasture = IntArray(world.tiles)
            firstArmed = IntArray(world.tiles)
        }
        pasture.fill(UNSEEN)
        for (y in 0 until world.side) warmthOfRow[y] = effectiveWarmth(state, y * world.side)
        water.refresh(state)

        val species = state.animalSpecies
        var shares = 0f
        for (i in species.indices) shares += species[i].capShare
        for (i in species.indices) {
            val kind = species[i]
            huntedBy[kind.id] = 0L
            ceilings[kind.id] = kind.capShare / maxOf(1f, shares) * Limits.MAX_ANIMALS
            learnDiet(state, kind)
        }
        for (i in species.indices) {
            val hunter = species[i].id
            hunts[hunter] = 0L
            for (prey in species[i].eatsAnimals) {
                hunts[hunter] = hunts[hunter] or (1L shl prey)
                // An animal does not run from its own kind
                if (prey != hunter) huntedBy[prey] = huntedBy[prey] or (1L shl hunter)
            }
        }
    }

    private fun learnDiet(state: SimState, kind: AnimalSpecies) {
        val eaten = kind.eatsPlants
        if (foods[kind.id].size != eaten.size) {
            foods[kind.id] = IntArray(eaten.size)
            worth[kind.id] = FloatArray(eaten.size)
        }
        val ids = foods[kind.id]
        val worths = worth[kind.id]
        diet[kind.id] = 0
        for (i in eaten.indices) {
            diet[kind.id] = diet[kind.id] or (1 shl eaten[i])
            val value = NatureRates.ENERGY_PER_BIOMASS * maxOf(1f, state.plantSpecies[eaten[i]].edible)
            var at = i
            while (at > 0 && worths[at - 1] < value) {
                ids[at] = ids[at - 1]
                worths[at] = worths[at - 1]
                at--
            }
            ids[at] = eaten[i]
            worths[at] = value
        }
    }

    /**
     * Every animal, on every day: away from fire and flood after they did their harm (spec 2.8), and back into its own element if
     * the map changed under it. One that cannot reach it dies that day.
     */
    private fun escape(state: SimState) {
        val world = state.world
        val animals = state.animals
        for (slot in 0 until animals.count) {
            if (animals.health[slot] <= 0) continue
            val t = animals.tile[slot]
            val kind = kindOf(state, slot)
            if (!canStay(state, kind, t)) {
                val refuge = nearest(world.side, t, NatureRates.RESCUE_RANGE) { canStand(state, kind, it) }
                if (refuge < 0) animals.health[slot] = 0f else animals.tile[slot] = refuge
            } else if (world.fireDays[t] > 0 || (world.floodDays[t] > 0 && !kind.flies)) {
                val refuge = nearest(world.side, t, kind.speed) {
                    world.fireDays[it] <= 0 && world.floodDays[it] <= 0 && canStand(state, kind, it)
                }
                if (refuge >= 0) animals.tile[slot] = refuge
            }
        }
    }

    /** Takes away the dead. On land they leave a corpse (spec 3.4). */
    private fun bury(state: SimState, ctx: SimContext) {
        val world = state.world
        val animals = state.animals
        for (slot in animals.count - 1 downTo 0) {
            if (animals.health[slot] > 0) continue
            val kind = kindOf(state, slot)
            val t = animals.tile[slot]
            if (kind.habitat != Habitat.WATER && isLand(state, t)) {
                ctx.signs.raise(t, Phenomenon.DEAD_ANIMAL.ordinal)
                val food = world.carrion[t] + StrictMath.round(NatureRates.CARRION_PER_SIZE * kind.size)
                world.carrion[t] = minOf(Byte.MAX_VALUE.toInt(), food).toByte()
                world.carrionDays[t] = 0
            }
            animals.remove(slot)
        }
    }

    /** Counts the animals and notes who stands where, and where hunters and armed people are near. */
    private fun lookRound(state: SimState) {
        val animals = state.animals
        val side = state.world.side
        firstHere.fill(NOBODY)
        danger.fill(0L)
        counts.fill(0)
        // Backwards, so that the lists of a tile begin with the lowest slot
        for (slot in animals.count - 1 downTo 0) {
            val species = animals.species[slot].toInt()
            val t = animals.tile[slot]
            counts[species]++
            nextHere[slot] = firstHere[t]
            firstHere[t] = slot
            if (hunts[species] != 0L) forSquare(side, t, NatureRates.FEAR_RANGE) { danger[it] = danger[it] or (1L shl species) }
        }

        val humans = state.humans
        if (humans.count > 0) firstArmed.fill(NOBODY)
        for (slot in 0 until humans.count) {
            if (!Attacks.isPresent(state, slot) || !attacks.knowsArms(state, slot)) continue
            val t = humans.tile[slot]
            if (firstArmed[t] == NOBODY) forSquare(side, t, NatureRates.FEAR_RANGE) { danger[it] = danger[it] or ARMED }
            nextArmed[slot] = firstArmed[t]
            firstArmed[t] = slot
            armedEffect[slot] = UNKNOWN
        }
    }

    /** Marks the tiles from which a rat reaches the food of a settlement (spec 3.5). */
    private fun markStores(state: SimState) {
        for (i in state.settlements.indices) {
            if (state.settlements[i].stock[Good.FOOD.ordinal] <= 0) continue
            forSquare(state.world.side, state.settlements[i].home, NatureRates.STORE_RANGE) { stores[it] = i }
        }
    }

    private fun unmarkStores(state: SimState) {
        for (i in state.settlements.indices) {
            forSquare(state.world.side, state.settlements[i].home, NatureRates.STORE_RANGE) { stores[it] = NOBODY }
        }
    }

    /** Three days of one animal, in the order of spec 3.4. */
    private fun live(state: SimState, ctx: SimContext, rng: Rng, slot: Int) {
        val animals = state.animals
        val kind = kindOf(state, slot)
        if (animals.owner[slot] >= 0 && state.settlement(animals.owner[slot]) == null) animals.owner[slot] = -1
        if (state.tick - animals.bornTick[slot] > lifespan(kind, animals.id[slot])) {
            animals.health[slot] = 0f
            return
        }
        keepAlive(state, slot, kind)
        if (animals.health[slot] <= 0) return

        returnHome(state, slot, kind)
        val fled = flee(state, ctx, rng, slot, kind)
        if (kind.id == NatureRates.RAT) robStore(state, slot)
        if (animals.energy[slot] < NatureRates.HUNGRY) {
            // Whoever has run today eats only what is here
            val reach = if (fled) 0 else kind.speed
            val fed = graze(state, rng, slot, kind, reach) || scavenge(state, slot, kind, reach) || hunt(state, rng, slot, kind, reach)
            if (!fed && !fled) {
                considerPeople(state, ctx, rng, slot, kind)
                if (animals.health[slot] <= 0) return
                wander(state, rng, slot, kind)
            }
        } else if (!fled && kind.speed > 0) {
            val cost = costOf(state, slot, kind, animals.tile[slot])
            if (cost > 0 && !seekComfort(state, slot, kind, cost) && cost >= NatureRates.THIRST) wander(state, rng, slot, kind)
        }
        breed(state, ctx, rng, slot, kind)
    }

    /** Steps 1 and 2: energy, the conditions of the place, and water. */
    private fun keepAlive(state: SimState, slot: Int, kind: AnimalSpecies) {
        val animals = state.animals
        val t = animals.tile[slot]
        val air = state.world.air
        val use = NatureRates.ENERGY_USE + NatureRates.ENERGY_USE_PER_SIZE * kind.size
        val energy = maxOf(0f, animals.energy[slot] - use * NatureRates.ANIMAL_EVERY)
        animals.energy[slot] = energy

        val first = slot * TOLERANCES
        val tolerance = animals.tolerance
        var stress = stress(tolerance, first, warmthOfRow[t / state.world.side], air.oxygen, poisonFor(state, t))
        var change = 0f // health a day
        if (kind.habitat == Habitat.WATER) {
            val body = state.world.body(state.world.water[t].toInt() and 0xFF)
            if (body != null) {
                stress += maxOf(0f, body.salt - tolerance[first + SALT_MAX]) + maxOf(0f, body.acid - NatureRates.FISH_ACID)
            }
        } else if (canDrink(state, slot, t)) {
            change -= water.harm(t) * NatureRates.HARM_OF_WATER
        } else {
            change -= NatureRates.THIRST
        }
        val lack = tolerance[first + OXYGEN_MIN] - air.oxygen
        if (lack > 0) change -= NatureRates.CHOKING + NatureRates.CHOKING_PER_OXYGEN * lack
        if (energy <= 0) change -= NatureRates.STARVING
        change -= stress * NatureRates.HARM_PER_STRESS
        if (stress <= 0 && energy > 0) change += NatureRates.HEALING
        animals.health[slot] = (animals.health[slot] + change * NatureRates.ANIMAL_EVERY).coerceIn(0f, NatureRates.FULL)
    }

    private fun canDrink(state: SimState, slot: Int, t: TileIndex): Boolean =
        water.salt(t) <= state.animals.tolerance[slot * TOLERANCES + SALT_MAX]

    /** A tame animal that is too far from its settlement walks back (spec 3.6). */
    private fun returnHome(state: SimState, slot: Int, kind: AnimalSpecies) {
        val animals = state.animals
        val home = homeOf(state, slot)
        if (home < 0) return
        val side = state.world.side
        val t = animals.tile[slot]
        val far = distance(side, t, home)
        if (far <= NatureRates.HOME_RANGE) return
        val steps = minOf(far, kind.speed * NatureRates.ANIMAL_EVERY)
        val x = t % side + (home % side - t % side) * steps / far
        val y = t / side + (home / side - t / side) * steps / far
        val to = nearest(side, y * side + x, NatureRates.RESCUE_RANGE) { canStand(state, kind, it) && distance(side, it, home) < far }
        if (to >= 0) animals.tile[slot] = to
    }

    /** The home tile of the settlement that this animal belongs to, -1 if it is wild. */
    private fun homeOf(state: SimState, slot: Int): TileIndex {
        val owner = state.animals.owner[slot]
        return if (owner < 0) -1 else state.settlement(owner)?.home ?: -1
    }

    /** Whether the animal may go to [to]: a tame one stays near home, and a fish in its water or the one beside it. */
    private fun canGo(state: SimState, slot: Int, kind: AnimalSpecies, home: TileIndex, to: TileIndex): Boolean {
        if (!canStand(state, kind, to)) return false
        if (home >= 0 && distance(state.world.side, to, home) > NatureRates.HOME_RANGE) return false
        if (kind.habitat != Habitat.WATER) return true
        val from = state.animals.tile[slot]
        return state.world.water[to] == state.world.water[from] || distance(state.world.side, from, to) <= 1
    }

    /** Step 3. True if a hunter or an armed person was near and the animal got away. */
    private fun flee(state: SimState, ctx: SimContext, rng: Rng, slot: Int, kind: AnimalSpecies): Boolean {
        val animals = state.animals
        val t = animals.tile[slot]
        val tame = animals.owner[slot] >= 0
        val feared = huntedBy[kind.id] or if (tame) 0L else ARMED
        if (danger[t] and feared == 0L || kind.speed == 0) return false

        val side = state.world.side
        val hunters = huntedBy[kind.id]
        // A herd does not run from the dogs of its settlement
        val herd = animals.owner[slot]
        var from = nearest(side, t, NatureRates.FEAR_RANGE) { firstOf(state, it, hunters, herd) != NOBODY }
        var hunterSpeed = NatureRates.WALKING
        if (from >= 0) hunterSpeed = kindOf(state, firstOf(state, from, hunters, herd)).speed
        if (!tame && danger[t] and ARMED != 0L) {
            val person = nearest(side, t, NatureRates.FEAR_RANGE) { isArmed(state, ctx, it) }
            if (person >= 0 && (from < 0 || distance(side, t, person) < distance(side, t, from))) {
                from = person
                hunterSpeed = NatureRates.WALKING
            }
        }
        if (from < 0 || !rng.chance(kind.speed / (kind.speed + hunterSpeed).toFloat())) return false

        // Straight away from it; from one on the same tile anywhere. Then ever more to the side
        val dx = Integer.signum(t % side - from % side)
        val dy = Integer.signum(t / side - from / side)
        val ahead = if (dx == 0 && dy == 0) rng.int(DIRECTIONS) else directionOf(dx, dy)
        val home = homeOf(state, slot)
        for (steps in kind.speed downTo 1) {
            for (turn in TURNS) {
                val direction = (ahead + turn) and (DIRECTIONS - 1)
                val x = t % side + DX[direction] * steps
                val y = t / side + DY[direction] * steps
                if (x !in 0 until side || y !in 0 until side || !canGo(state, slot, kind, home, y * side + x)) continue
                animals.tile[slot] = y * side + x
                return true
            }
        }
        return false
    }

    /** The first living animal on [t] of one of the [wanted] species, not of the herd of [spare]. */
    private fun firstOf(state: SimState, t: TileIndex, wanted: Long, spare: Int): Int {
        val animals = state.animals
        var slot = firstHere[t]
        while (slot != NOBODY) {
            val right = wanted ushr animals.species[slot].toInt() and 1L != 0L
            if (right && animals.health[slot] > 0 && (spare < 0 || animals.owner[slot] != spare)) return slot
            slot = nextHere[slot]
        }
        return NOBODY
    }

    /** Whether someone on [t] has arms now. */
    private fun isArmed(state: SimState, ctx: SimContext, t: TileIndex): Boolean {
        var slot = firstArmed[t]
        while (slot != NOBODY) {
            if (armedEffect[slot] == UNKNOWN) armedEffect[slot] = bestEffect(state, slot, Mode.ARM, ctx)
            if (armedEffect[slot] > 0) return true
            slot = nextArmed[slot]
        }
        return false
    }

    /** Rats take their share of a store near them, hungry or not (spec 3.5). */
    private fun robStore(state: SimState, slot: Int) {
        val near = stores[state.animals.tile[slot]]
        if (near == NOBODY) return
        val town = state.settlements[near]
        val food = town.stock[Good.FOOD.ordinal]
        val eaten = minOf(food, NatureRates.RAT_FOOD * NatureRates.ANIMAL_EVERY)
        town.stock[Good.FOOD.ordinal] = food - eaten
        town.keptFood = minOf(town.keptFood, food - eaten)
        feed(state, slot, eaten * NatureRates.RAT_ENERGY_PER_FOOD)
    }

    private fun feed(state: SimState, slot: Int, energy: Float) {
        state.animals.energy[slot] = minOf(NatureRates.FULL, state.animals.energy[slot] + energy)
    }

    /** Health a day that the warmth of the row [y] takes. */
    private fun warmthCost(state: SimState, slot: Int, y: Int): Float {
        val first = slot * TOLERANCES
        val tolerance = state.animals.tolerance
        val warmth = warmthOfRow[y]
        val stress = maxOf(0f, tolerance[first + WARMTH_MIN] - warmth) + maxOf(0f, warmth - tolerance[first + WARMTH_MAX])
        return stress * NatureRates.HARM_PER_STRESS
    }

    private fun thirstCost(state: SimState, slot: Int, kind: AnimalSpecies, t: TileIndex): Float =
        if (kind.habitat == Habitat.WATER || canDrink(state, slot, t)) 0f else NatureRates.THIRST

    /** Health a day that the warmth of [t] and the want of water there take. */
    private fun costOf(state: SimState, slot: Int, kind: AnimalSpecies, t: TileIndex): Float =
        warmthCost(state, slot, t / state.world.side) + thirstCost(state, slot, kind, t)

    /**
     * To a place with water within a day's way where the warmth costs less than [cost], and least: so animals follow the seasons.
     * False if there is none.
     */
    private fun seekComfort(state: SimState, slot: Int, kind: AnimalSpecies, cost: Float): Boolean {
        val side = state.world.side
        val from = state.animals.tile[slot]
        val home = homeOf(state, slot)
        val x = from % side
        val top = maxOf(0, from / side - kind.speed)
        val bottom = minOf(side - 1, from / side + kind.speed)
        var tried = 0L // a bit for each row
        while (true) {
            var row = -1
            var least = cost
            for (y in top..bottom) {
                if (tried ushr (y - top) and 1L != 0L) continue
                val ofRow = warmthCost(state, slot, y)
                val nearer = row >= 0 && StrictMath.abs(y - from / side) < StrictMath.abs(row - from / side)
                if (ofRow < least || (ofRow == least && nearer)) {
                    row = y
                    least = ofRow
                }
            }
            if (row < 0) return false
            tried = tried or (1L shl (row - top))
            for (aside in 0..2 * kind.speed) {
                // 0, 1, -1, 2, -2 and so on
                val nx = x + if (aside % 2 == 0) -aside / 2 else (aside + 1) / 2
                val t = row * side + nx
                if (nx !in 0 until side || thirstCost(state, slot, kind, t) > 0 || !canGo(state, slot, kind, home, t)) continue
                state.animals.tile[slot] = t
                return true
            }
        }
    }

    /**
     * Step 4 for those that eat plants: to the best tile within [reach], and eat there. The best is where the animal gets the most
     * energy today, less what the warmth and the want of water there would cost it, and of equal ones the nearest. False if there
     * is nothing to eat.
     */
    private fun graze(state: SimState, rng: Rng, slot: Int, kind: AnimalSpecies, reach: Int): Boolean {
        if (foods[kind.id].isEmpty()) return false
        val animals = state.animals
        val side = state.world.side
        val from = animals.tile[slot]
        val home = homeOf(state, slot)
        val wanted = NatureRates.FULL - animals.energy[slot]
        val bite = NatureRates.BITE_PER_SIZE * (kind.size + 1) * NatureRates.ANIMAL_EVERY
        // No tile can be better than this
        val most = minOf(wanted, bite * worth[kind.id][0])
        var best = -1
        var value = -Float.MAX_VALUE
        nearest(side, from, reach) { t ->
            // Each question costs more than the one before it, and most tiles fall at the first
            val here = pastureOn(state, t) and diet[kind.id]
            if (here != 0 && bite * bestWorth(kind.id, here) > value) {
                val meal = mealOn(state, kind.id, t, bite, wanted)
                val dry = meal - NatureRates.ENERGY_PER_HEALTH * warmthCost(state, slot, t / side)
                if (dry > value) {
                    val worth = dry - NatureRates.ENERGY_PER_HEALTH * thirstCost(state, slot, kind, t)
                    if (worth > value && (t == from || canGo(state, slot, kind, home, t))) {
                        best = t
                        value = worth
                    }
                }
            }
            value >= most
        }
        if (best < 0) return false
        animals.tile[slot] = best
        eat(state, rng, slot, kind, best)
        return true
    }

    /** Energy of a point of the best of the [plants], a bit each, that this species eats. At least one of them has to be. */
    private fun bestWorth(species: Int, plants: Int): Float {
        val ids = foods[species]
        var i = 0
        while (plants ushr ids[i] and 1 == 0) i++
        return worth[species][i]
    }

    private fun pastureOn(state: SimState, t: TileIndex): Int {
        val known = pasture[t]
        if (known != UNSEEN) return known
        var plants = 0
        val first = t * Limits.MAX_PLANT_SPECIES
        for (id in state.plantSpecies.indices) if (state.plants[first + id] > NatureRates.STUBBLE) plants = plants or (1 shl id)
        pasture[t] = plants
        return plants
    }

    /** The energy that an animal gets from [bite] points of the plants on [t], the best first, up to what it [wanted]. */
    private fun mealOn(state: SimState, species: Int, t: TileIndex, bite: Float, wanted: Float): Float {
        val ids = foods[species]
        val first = t * Limits.MAX_PLANT_SPECIES
        var left = bite
        var energy = 0f
        for (i in ids.indices) {
            val within = state.plants[first + ids[i]] - NatureRates.STUBBLE
            if (within <= 0) continue
            val eaten = minOf(left, within.toFloat())
            energy += eaten * worth[species][i]
            left -= eaten
        }
        return minOf(energy, wanted)
    }

    private fun eat(state: SimState, rng: Rng, slot: Int, kind: AnimalSpecies, t: TileIndex) {
        val ids = foods[kind.id]
        var bite = byChance(rng, NatureRates.BITE_PER_SIZE * (kind.size + 1) * NatureRates.ANIMAL_EVERY)
        for (i in ids.indices) {
            val at = t * Limits.MAX_PLANT_SPECIES + ids[i]
            val eaten = minOf(bite, maxOf(0, state.plants[at] - NatureRates.STUBBLE))
            state.plants[at] = (state.plants[at] - eaten).toByte()
            feed(state, slot, eaten * worth[kind.id][i])
            bite -= eaten
        }
        pasture[t] = UNSEEN
    }

    /** Hunters are among those who find what the dead left (spec 3.4). True if there was some within [reach]. */
    private fun scavenge(state: SimState, slot: Int, kind: AnimalSpecies, reach: Int): Boolean {
        if (kind.eatsAnimals.isEmpty() || kind.habitat == Habitat.WATER) return false
        val carrion = state.world.carrion
        val home = homeOf(state, slot)
        val t = nearest(state.world.side, state.animals.tile[slot], reach) { carrion[it] > 0 && canGo(state, slot, kind, home, it) }
        if (t < 0) return false
        val wanted = (NatureRates.FULL - state.animals.energy[slot]) / NatureRates.ENERGY_PER_CARRION
        val eaten = minOf(carrion[t].toInt(), StrictMath.ceil(wanted.toDouble()).toInt())
        carrion[t] = (carrion[t] - eaten).toByte()
        state.animals.tile[slot] = t
        feed(state, slot, eaten * NatureRates.ENERGY_PER_CARRION)
        return true
    }

    /** Step 4 for hunters: three days after the nearest prey within [reach]. False if there is none. */
    private fun hunt(state: SimState, rng: Rng, slot: Int, kind: AnimalSpecies, reach: Int): Boolean {
        val wanted = hunts[kind.id]
        if (wanted == 0L) return false
        val animals = state.animals
        val herd = animals.owner[slot]
        // Not itself, if its kind eats its own
        val health = animals.health[slot]
        animals.health[slot] = 0f
        val t = nearest(state.world.side, animals.tile[slot], reach) { firstOf(state, it, wanted, herd) != NOBODY }
        val prey = if (t < 0) NOBODY else firstOf(state, t, wanted, herd)
        animals.health[slot] = health
        if (prey == NOBODY) return false

        val bySize = NatureRates.KILL_CHANCE * kind.size / maxOf(0.1f, kindOf(state, prey).size)
        val miss = 1 - bySize.coerceIn(NatureRates.KILL_CHANCE_LOW, NatureRates.KILL_CHANCE_HIGH)
        if (rng.chance(1 - miss * miss * miss)) {
            animals.health[prey] = 0f
            feed(state, slot, NatureRates.KILL_ENERGY)
        }
        if (canGo(state, slot, kind, homeOf(state, slot), t)) animals.tile[slot] = t
        return true
    }

    /** Step 4a: a dangerous animal that found nothing to eat. */
    private fun considerPeople(state: SimState, ctx: SimContext, rng: Rng, slot: Int, kind: AnimalSpecies) {
        val animals = state.animals
        if (kind.eatsAnimals.isEmpty() || kind.size < NatureRates.DANGEROUS_SIZE || kind.habitat == Habitat.WATER) return
        if (animals.owner[slot] >= 0 || animals.energy[slot] >= NatureRates.ATTACK_ENERGY) return
        if (rng.chance(NatureRates.ATTACK_CHANCE * animals.temper[slot] / NatureRates.USUAL_TEMPER)) attacks.attack(state, ctx, rng, slot)
    }

    /** Somewhere else within a day's way, to look for food or water. It does not leave water for a place without. */
    private fun wander(state: SimState, rng: Rng, slot: Int, kind: AnimalSpecies) {
        if (kind.speed == 0) return
        val side = state.world.side
        val from = state.animals.tile[slot]
        val home = homeOf(state, slot)
        val tied = kind.habitat != Habitat.WATER && canDrink(state, slot, from)
        repeat(NatureRates.WANDER_TRIES) {
            val x = from % side + rng.int(2 * kind.speed + 1) - kind.speed
            val y = from / side + rng.int(2 * kind.speed + 1) - kind.speed
            if (x !in 0 until side || y !in 0 until side) return@repeat
            val to = y * side + x
            if (canGo(state, slot, kind, home, to) && (!tied || canDrink(state, slot, to))) {
                state.animals.tile[slot] = to
                return
            }
        }
    }

    /** Step 5: a birth that is due, or perhaps the beginning of the next one. */
    private fun breed(state: SimState, ctx: SimContext, rng: Rng, slot: Int, kind: AnimalSpecies) {
        val animals = state.animals
        if (!animals.female[slot]) return
        val due = animals.dueTick[slot]
        if (due >= 0) {
            if (due <= state.tick) giveBirth(state, ctx, rng, slot, kind)
            return
        }
        if (animals.energy[slot] <= NatureRates.BREEDING_ENERGY || state.tick < animals.restUntil[slot] ||
            !isMature(state, slot, kind)
        ) {
            return
        }
        val tame = if (animals.owner[slot] >= 0) NatureRates.TAME_CONCEPTION else 1f
        // Chance first, so that few have to look for a mate
        if (!rng.chance(NatureRates.CONCEPTION * NatureRates.ANIMAL_EVERY * tame * room(state, kind))) return
        val mate = mateOf(state, slot, kind)
        if (mate == NOBODY) return
        animals.dueTick[slot] = state.tick + kind.gestationDays
        for (i in 0 until TOLERANCES) {
            val both = animals.tolerance[slot * TOLERANCES + i] + animals.tolerance[mate * TOLERANCES + i]
            animals.unbornTolerance[slot * TOLERANCES + i] = both / 2
        }
    }

    private fun isMature(state: SimState, slot: Int, kind: AnimalSpecies): Boolean =
        state.tick - state.animals.bornTick[slot] >= kind.matureDays

    /** From 1 down to 0 as the species nears its ceiling and all animals together near the cap. */
    private fun room(state: SimState, kind: AnimalSpecies): Float {
        val ceiling = ceilings[kind.id]
        if (counts[kind.id] >= ceiling) return 0f
        val ofSpecies = minOf(1f, (ceiling - counts[kind.id]) / (NatureRates.CEILING_TAPER * ceiling))
        val ofAll = ((Limits.MAX_ANIMALS - state.animals.count) / NatureRates.TOTAL_TAPER).coerceIn(0f, 1f)
        return ofSpecies * ofAll * prey(kind)
    }

    /** From 0 to 1: animals that live by hunting alone hold back when there is little prey for each of them. */
    private fun prey(kind: AnimalSpecies): Float {
        if (kind.eatsPlants.isNotEmpty()) return 1f
        var prey = 0
        for (id in kind.eatsAnimals) if (id != kind.id) prey += counts[id]
        val needed = if (kind.habitat == Habitat.WATER) NatureRates.PREY_PER_HUNTER_IN_WATER else NatureRates.PREY_PER_HUNTER
        return (prey / (needed * counts[kind.id]) - 1).coerceIn(0f, 1f)
    }

    /** The nearest mature male of the species within 4 tiles, or [NOBODY]. */
    private fun mateOf(state: SimState, slot: Int, kind: AnimalSpecies): Int {
        var mate = NOBODY
        nearest(state.world.side, state.animals.tile[slot], NatureRates.MATE_RANGE) { t ->
            mate = maleOn(state, t, kind)
            mate != NOBODY
        }
        return mate
    }

    private fun maleOn(state: SimState, t: TileIndex, kind: AnimalSpecies): Int {
        val animals = state.animals
        var other = firstHere[t]
        while (other != NOBODY) {
            val right = animals.species[other].toInt() == kind.id && !animals.female[other]
            if (right && animals.health[other] > 0 && isMature(state, other, kind)) return other
            other = nextHere[other]
        }
        return NOBODY
    }

    private fun giveBirth(state: SimState, ctx: SimContext, rng: Rng, mother: Int, kind: AnimalSpecies) {
        val animals = state.animals
        val free = minOf(ceilings[kind.id].toInt() - counts[kind.id], Limits.MAX_ANIMALS - animals.count)
        val litter = minOf(kind.litter, free)
        repeat(maxOf(0, litter)) { bear(state, rng, mother, kind) }
        animals.dueTick[mother] = -1
        animals.restUntil[mother] = state.tick + kind.gestationDays
        animals.energy[mother] = maxOf(0f, animals.energy[mother] - NatureRates.BIRTH_ENERGY)
        if (litter > 0 && kind.habitat != Habitat.WATER) {
            ctx.signs.raise(animals.tile[mother], Phenomenon.YOUNG_ANIMAL.ordinal)
            ctx.signs.raise(animals.tile[mother], Phenomenon.BIRTH_SEEN.ordinal)
        }
    }

    private fun bear(state: SimState, rng: Rng, mother: Int, kind: AnimalSpecies) {
        val animals = state.animals
        val child = animals.add(state.nextId++)
        counts[kind.id]++
        animals.species[child] = animals.species[mother]
        animals.tile[child] = if (kind.speed > 0) animals.tile[mother] else driftFrom(state, rng, mother, kind)
        animals.bornTick[child] = state.tick
        animals.energy[child] = NatureRates.NEWBORN_ENERGY
        animals.health[child] = NatureRates.FULL
        animals.female[child] = rng.chance(0.5f)
        animals.owner[child] = animals.owner[mother]
        val tamer = if (animals.owner[mother] >= 0) NatureRates.TAMER_YOUNG else 0f
        animals.temper[child] = maxOf(0f, animals.temper[mother] - tamer)
        for (i in 0 until TOLERANCES) {
            val change = rng.normal(0f, NatureRates.INHERITED_SPREAD).coerceIn(-NatureRates.INHERITED_LIMIT, NatureRates.INHERITED_LIMIT)
            val inherited = animals.unbornTolerance[mother * TOLERANCES + i] + change
            animals.tolerance[child * TOLERANCES + i] = inherited.coerceIn(0f, 10f)
        }
    }

    /** Animals that cannot move, as shellfish, spread only while they are young. */
    private fun driftFrom(state: SimState, rng: Rng, mother: Int, kind: AnimalSpecies): TileIndex {
        val side = state.world.side
        val from = state.animals.tile[mother]
        val far = NatureRates.DRIFT_OF_YOUNG
        repeat(NatureRates.WANDER_TRIES) {
            val x = from % side + rng.int(2 * far + 1) - far
            val y = from / side + rng.int(2 * far + 1) - far
            if (x in 0 until side && y in 0 until side && canGo(state, mother, kind, -1, y * side + x)) return y * side + x
        }
        return from
    }

    private fun tellOfExtinctions(state: SimState, ctx: SimContext) {
        val animals = state.animals
        counts.fill(0)
        for (slot in 0 until animals.count) counts[animals.species[slot].toInt()]++
        for (i in state.animalSpecies.indices) {
            val kind = state.animalSpecies[i]
            if (kind.alive && counts[kind.id] == 0) {
                ctx.events += SimEvent(state.tick, EventKind.EXTINCTION, other = kind.id, tag = kind.name, keep = true)
            }
            kind.alive = counts[kind.id] > 0
        }
    }

    private fun kindOf(state: SimState, slot: Int): AnimalSpecies = state.animalSpecies[state.animals.species[slot].toInt()]

    private companion object {
        const val NOBODY = -1
        const val UNKNOWN = -1f
        const val UNSEEN = -1

        /** A bit above those of the 40 species. */
        const val ARMED = 1L shl 62

        // The eight directions in a circle
        const val DIRECTIONS = 8
        val DX = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        val DY = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        val TURNS = intArrayOf(0, 1, -1, 2, -2)

        fun directionOf(dx: Int, dy: Int): Int {
            for (i in 0 until DIRECTIONS) if (DX[i] == dx && DY[i] == dy) return i
            return 0
        }

        /** The age in days at which this animal dies: its species' lifespan, 10% more or less by its id (spec 3.4). */
        fun lifespan(kind: AnimalSpecies, id: Int): Float {
            // Neighbouring ids give shares that look unrelated
            var mixed = id * -0x61c88647
            mixed = (mixed xor (mixed ushr 15)) * -0x7a143589
            val share = (mixed ushr 8) / 16_777_216f
            return kind.lifespanDays * (NatureRates.LIFESPAN_LOW + NatureRates.LIFESPAN_SPREAD * share)
        }
    }
}
