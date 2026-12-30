package game.perpetual.core.humans

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SimSystem
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.Trait
import game.perpetual.core.world.waterHarm

/**
 * A day of disease (spec 4.13): lung illness from bad air, the course of each illness, who catches what, new strains in the
 * settlements, strains that have died out, and epidemics. It never kills: death is a harm, and `LifecycleSystem` ends the life.
 * The arrays are only room to work in and are filled anew each day, so that a day allocates next to nothing (spec 9.8). That is why
 * the loops run over positions.
 */
class DiseaseSystem : SimSystem {
    override val name: String get() = "disease"

    /** The people of settlement `g` (its position in the list) are [members] from `first[g]` until `first[g + 1]`. */
    private val first = IntArray(Limits.MAX_SETTLEMENTS + 1)
    private val members = IntArray(Limits.MAX_HUMANS)
    private val townOf = IntArray(Limits.MAX_HUMANS)
    private val next = IntArray(Limits.MAX_SETTLEMENTS)

    /** The tame animals of each settlement, and the sick of each strain in one. */
    private val tame = IntArray(Limits.MAX_SETTLEMENTS)
    private val sick = IntArray(STRAINS)

    /** The index of the action `milk` and the node that gives `drain` in [tree], -1 without one. */
    private var tree: TechTree? = null
    private var milk = -1
    private var drain = -1

    /** The people in each block, and the sick of each strain in each block. */
    private var crowd = IntArray(0)
    private var carriers = IntArray(0)

    /** The wild rats on each tile. */
    private var rats = IntArray(0)

    override fun update(state: SimState, ctx: SimContext) {
        if (tree !== state.tree) readTree(state.tree)
        val rng = ctx.rng(Stream.DISEASE)
        lungIllness(state, rng)
        course(state, rng)
        groupPeople(state)
        countBlocks(state)
        spread(state, rng)
        newStrains(state, rng)
        dropDeadStrains(state)
        epidemics(state, ctx)
    }

    private fun readTree(of: TechTree) {
        tree = of
        milk = of.actions.firstOrNull { it.id == "milk" }?.index ?: -1
        drain = of.actions.firstOrNull { it.id == "drain" }?.givenBy ?: -1
    }

    private fun lungIllness(s: SimState, rng: Rng) {
        val above = s.world.air.poison - DiseaseRates.CLEAN_AIR
        if (above <= 0f) return
        val h = s.humans
        for (slot in 0 until h.count) {
            if (!isHere(s, slot)) continue
            if (rng.chance(DiseaseRates.LUNG_CHANCE * above)) h.hurt(slot, DeathCause.POISON, DiseaseRates.LUNG_HARM)
        }
    }

    private fun course(s: SimState, rng: Rng) {
        val h = s.humans
        for (slot in 0 until h.count) {
            val strain = s.strains.getOrNull(h.infection[slot].toInt())
            if (strain == null) {
                if (h.infection[slot] >= 0) recover(s, slot)
                continue
            }
            if (h.health[slot] <= 0f) continue
            h.hurt(slot, DeathCause.DISEASE, DiseaseRates.SICK_HARM)
            val endurance = h.traits[slot * TRAITS + Trait.ENDURANCE.ordinal]
            var death = strain.lethality / strain.days * (DiseaseRates.DEATH_BASE - DiseaseRates.DEATH_PER_ENDURANCE * endurance)
            death /= 1 + DiseaseRates.TREATMENT * h.treated[slot]
            if (s.tick - h.bornTick[slot] < DiseaseRates.CHILD_YEARS * Limits.DAYS_PER_YEAR) death *= DiseaseRates.CHILD
            if (rng.chance(death)) {
                h.hurt(slot, DeathCause.DISEASE, SUDDEN_DEATH)
                continue
            }
            val days = h.infectionDays[slot] + 1
            h.infectionDays[slot] = days.toByte()
            if (days >= strain.days) {
                h.immuneUntil[slot * STRAINS + strain.slot] = s.tick + strain.immunityDays
                recover(s, slot)
            }
        }
    }

    private fun recover(s: SimState, slot: Int) {
        s.humans.infection[slot] = -1
        s.humans.infectionDays[slot] = 0
        s.humans.treated[slot] = 0f
    }

    private fun groupPeople(s: SimState) {
        val h = s.humans
        val towns = s.settlements
        first.fill(0)
        for (slot in 0 until h.count) {
            val town = if (h.settlement[slot] < 0 || h.health[slot] <= 0f) -1 else position(towns, h.settlement[slot])
            townOf[slot] = town
            if (town >= 0) first[town + 1]++
        }
        for (g in 1..Limits.MAX_SETTLEMENTS) first[g] += first[g - 1]
        first.copyInto(next, endIndex = Limits.MAX_SETTLEMENTS)
        for (slot in 0 until h.count) if (townOf[slot] >= 0) members[next[townOf[slot]]++] = slot
    }

    private fun countBlocks(s: SimState) {
        val h = s.humans
        val blocks = blocksAcross(s) * blocksAcross(s)
        if (crowd.size < blocks) {
            crowd = IntArray(blocks)
            carriers = IntArray(blocks * STRAINS)
        }
        crowd.fill(0)
        carriers.fill(0)
        for (slot in 0 until h.count) {
            if (!isHere(s, slot)) continue
            val block = blockOf(s, h.tile[slot])
            crowd[block]++
            val strain = h.infection[slot].toInt()
            if (strain >= 0) carriers[block * STRAINS + strain]++
        }
    }

    /** Uses the counts made before anyone catches anything today, so nobody passes on what they caught today. */
    private fun spread(s: SimState, rng: Rng) {
        if (s.strains.all { it == null }) return
        val h = s.humans
        for (slot in 0 until h.count) {
            if (h.infection[slot] >= 0 || !isHere(s, slot)) continue
            val block = blockOf(s, h.tile[slot])
            val town = if (townOf[slot] < 0) null else s.settlements[townOf[slot]]
            for (strain in s.strains) {
                if (strain == null) continue
                val contacts = minOf(DiseaseRates.MOST_CONTACTS, carriers[block * STRAINS + strain.slot])
                if (contacts == 0 || h.immuneUntil[slot * STRAINS + strain.slot] > s.tick) continue
                var p = strain.spread
                if (town != null) {
                    p /= 1 + DiseaseRates.PREVENTION * town.aid[Aid.PREVENTION.ordinal]
                    if (strain.route == Route.WATER) p *= 1 - cleaned(s, town, townOf[slot])
                }
                if (strain.route == Route.ANIMAL && milk >= 0 && h.did[slot * didStride(s) + Instinct.entries.size + milk] > 0) {
                    p *= DiseaseRates.MILKER
                }
                var missed = 1f
                repeat(contacts) { missed *= 1 - p }
                if (rng.chance(1 - missed)) {
                    infect(s, slot, strain.slot)
                    break
                }
            }
        }
    }

    private fun newStrains(s: SimState, rng: Rng) {
        if (s.settlements.isEmpty()) return
        countAnimals(s)
        for (g in s.settlements.indices) {
            val count = first[g + 1] - first[g]
            if (count == 0) continue
            val base = DiseaseRates.NEW_STRAIN * count
            for (r in Route.entries.indices) {
                val route = Route.entries[r]
                if (rng.chance(base * factor(s, route, g))) begin(s, rng, route, g)
            }
        }
    }

    /** The tame animals of each settlement, and the wild rats on each tile. */
    private fun countAnimals(s: SimState) {
        val animals = s.animals
        if (rats.size != s.world.tiles) rats = IntArray(s.world.tiles)
        rats.fill(0)
        tame.fill(0)
        for (a in 0 until animals.count) {
            val owner = animals.owner[a]
            if (owner >= 0) {
                val town = position(s.settlements, owner)
                if (town >= 0) tame[town]++
            } else if ((animals.species[a].toInt() and 0xFF) == DiseaseRates.RAT) {
                rats[animals.tile[a]]++
            }
        }
    }

    /** What multiplies the chance of a new strain of this [route] in settlement [g]. */
    private fun factor(s: SimState, route: Route, g: Int): Float {
        val town = s.settlements[g]
        return when (route) {
            Route.CONTACT -> crowd[blockOf(s, town.home)] / DiseaseRates.CROWDING

            Route.WATER -> (1 + DiseaseRates.WATER_HARM * harmNear(s, town.home)) *
                (if (hasDrain(s, g)) 1f else DiseaseRates.NO_DRAIN) * (1 - cleaned(s, town, g))

            Route.ANIMAL -> (tame[g] + ratsNear(s, town.home)) / DiseaseRates.ANIMALS

            Route.FOOD -> town.spoiledFood / ((first[g + 1] - first[g]) * DiseaseRates.SPOILED_PER_MEMBER)
        }
    }

    private fun hasDrain(s: SimState, g: Int): Boolean {
        if (drain < 0) return false
        for (i in first[g] until first[g + 1]) if (knows(s, members[i], drain)) return true
        return false
    }

    /** A new strain begins with one member who can catch it. With nobody to catch it there is no strain. */
    private fun begin(s: SimState, rng: Rng, route: Route, g: Int) {
        if (s.strains.all { it != null }) return
        var free = 0
        for (i in first[g] until first[g + 1]) if (canBegin(s, members[i])) free++
        if (free == 0) return
        val strain = startStrain(s, rng, route)
        var pick = rng.int(free)
        for (i in first[g] until first[g + 1]) {
            val slot = members[i]
            if (canBegin(s, slot) && pick-- == 0) {
                infect(s, slot, strain)
                return
            }
        }
    }

    private fun canBegin(s: SimState, slot: Int): Boolean = s.humans.infection[slot] < 0 && isHere(s, slot)

    private fun dropDeadStrains(s: SimState) {
        var carried = 0
        for (slot in 0 until s.humans.count) {
            val strain = s.humans.infection[slot].toInt()
            if (strain >= 0) carried = carried or (1 shl strain)
        }
        for (i in s.strains.indices) {
            if (s.strains[i] == null || carried and (1 shl i) != 0) continue
            s.strains[i] = null
            forgetImmunity(s, i)
        }
    }

    private fun epidemics(s: SimState, ctx: SimContext) {
        val h = s.humans
        for (g in s.settlements.indices) {
            val town = s.settlements[g]
            sick.fill(0)
            var all = 0
            for (i in first[g] until first[g + 1]) {
                val strain = h.infection[members[i]].toInt()
                if (strain < 0) continue
                sick[strain]++
                all++
            }
            val count = first[g + 1] - first[g]
            if (all < DiseaseRates.EPIDEMIC_PEOPLE || all * DiseaseRates.EPIDEMIC_ONE_IN < count) {
                town.epidemicSince = -1
                continue
            }
            if (town.epidemicSince >= 0) continue
            town.epidemicSince = s.tick
            var commonest = 0
            for (i in 1 until STRAINS) if (sick[i] > sick[commonest]) commonest = i
            ctx.events += SimEvent(
                s.tick,
                EventKind.EPIDEMIC,
                other = town.id,
                tile = town.home,
                tag = s.strains[commonest]?.name,
                otherName = town.name,
                keep = true,
            )
        }
    }

    /** The share of water-borne disease that CLEAN_WATER takes away, scaled by how many of the members it covers. */
    private fun cleaned(s: SimState, town: Settlement, g: Int): Float {
        val covered = town.aid[Aid.CLEANED.ordinal]
        val count = first[g + 1] - first[g]
        if (covered <= 0f || count == 0) return 0f
        val cut = 1 - 1 / (1 + town.aid[Aid.CLEANING.ordinal])
        return cut * minOf(1f, covered / count)
    }

    private fun ratsNear(s: SimState, home: Int): Int {
        val side = s.world.side
        val x = home % side
        val y = home / side
        val range = DiseaseRates.RAT_RANGE
        var found = 0
        for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
            for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) found += rats[ny * side + nx]
        }
        return found
    }

    /** The harm of the nearest water near [home] that can be drunk, 0 if there is none. */
    private fun harmNear(s: SimState, home: Int): Float {
        val side = s.world.side
        val x = home % side
        val y = home / side
        val range = DiseaseRates.WATER_RANGE
        var best = range + 1
        var harm = 0f
        for (ny in maxOf(0, y - range)..minOf(side - 1, y + range)) {
            for (nx in maxOf(0, x - range)..minOf(side - 1, x + range)) {
                val away = maxOf(kotlin.math.abs(nx - x), kotlin.math.abs(ny - y))
                if (away >= best) continue
                val water = s.world.water[ny * side + nx].toInt() and 0xFF
                val body = if (water == 0) null else s.world.body(water)
                if (body == null || body.salt > DiseaseRates.DRINKABLE_SALT) continue
                best = away
                harm = waterHarm(body)
            }
        }
        return harm
    }

    private fun knows(s: SimState, slot: Int, node: Int): Boolean =
        s.humans.known[slot * KNOWN_WORDS + node / Long.SIZE_BITS] and (1L shl (node % Long.SIZE_BITS)) != 0L

    private fun didStride(s: SimState): Int = Instinct.entries.size + s.tree.actions.size

    /** Alive and not off the world. */
    private fun isHere(s: SimState, slot: Int): Boolean = s.humans.health[slot] > 0f && s.humans.awayUntil[slot] <= s.tick

    /** The position of the settlement [id] in the list, which is in id order, or -1. */
    private fun position(towns: List<Settlement>, id: Int): Int {
        var low = 0
        var high = towns.size - 1
        while (low <= high) {
            val middle = (low + high) / 2
            val found = towns[middle].id
            if (found == id) return middle
            if (found < id) low = middle + 1 else high = middle - 1
        }
        return -1
    }

    private fun blocksAcross(s: SimState): Int = (s.world.side + Limits.BLOCK - 1) / Limits.BLOCK

    private fun blockOf(s: SimState, tile: Int): Int =
        tile / s.world.side / Limits.BLOCK * blocksAcross(s) + tile % s.world.side / Limits.BLOCK

    private companion object {
        /** More than anyone's health, so that disease is the cause of the death. */
        const val SUDDEN_DEATH = 1000f
        const val TRAITS = 8
        const val KNOWN_WORDS = 6
    }
}
