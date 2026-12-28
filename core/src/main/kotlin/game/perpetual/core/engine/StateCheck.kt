package game.perpetual.core.engine

import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Log
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.contracts.Tol

/**
 * Looks for numbers that are not numbers or lie outside what the specification allows (spec 11.2). A [strict] check throws and
 * leaves the state as it is; otherwise each value is brought into range and one line says what was wrong.
 *
 * Every system leaves its values in range by the end of the tick. Values without a range, such as ticks, counters and ids, are
 * not looked at.
 */
internal class StateCheck(private val strict: Boolean, private val log: Log?) {
    private val faults = ArrayList<String>()

    fun run(s: SimState) {
        faults.clear()
        world(s)
        animals(s)
        humans(s)
        groups(s)
        species(s)
        minds(s)
        souls(s)
        strains(s)
        holds(s)
        if (faults.isEmpty()) return
        val message = "state check at tick ${s.tick}: ${faults.joinToString("; ")}"
        check(!strict) { message }
        log?.warn(message)
    }

    private fun world(s: SimState) {
        val w = s.world
        val tiles = w.tiles
        bytes("material", w.material, tiles, w.materials.size - 1, fallback = 0)
        waterIds(s)
        bytes("mined", w.mined, tiles, PERCENT)
        bytes("moisture", w.moisture, tiles, PERCENT)
        bytes("fireDays", w.fireDays, tiles, FIRE_DAYS)
        bytes("floodDays", w.floodDays, tiles, FLOOD_DAYS)
        bytes("fatigue", w.fatigue, tiles, PERCENT)
        bytes("taint", w.taint, tiles, PERCENT)
        bytes("siteType", w.siteType, tiles, SiteType.entries.size - 1, fallback = 0)
        bytes("siteLevel", w.siteLevel, tiles, SITE_LEVEL)
        bytes("siteCondition", w.siteCondition, tiles, PERCENT)
        bytes("powered", w.powered, tiles, POWERED_DAYS)
        bytes("litByPerson", w.litByPerson, tiles, 1)
        bytes("plants", s.plants, s.plants.size, PERCENT)
        floats("plantShift", s.plantShift, s.plantShift.size, -MAX_SHIFT, MAX_SHIFT, ifNaN = 0f)

        w.airBase = air("airBase", w.airBase)
        w.air = air("air", w.air)
        for (m in w.materials) {
            m.hardness = one("hardness", m.hardness, 0f, TEN)
            m.edge = one("edge", m.edge, 0f, TEN)
            m.fertility = one("fertility", m.fertility, 0f, TEN)
            m.poison = one("material poison", m.poison, 0f, TEN)
            m.fuel = one("fuel", m.fuel, 0f, TEN)
            floats("deposits", m.deposits, m.deposits.size, 0f, TEN)
        }
        for (b in w.bodies) {
            b.salt = one("salt", b.salt, 0f, TEN)
            b.poison = one("water poison", b.poison, 0f, TEN)
            b.acid = one("acid", b.acid, 0f, TEN)
            b.nourishment = one("nourishment", b.nourishment, 0f, TEN)
        }
    }

    private fun waterIds(s: SimState) {
        val w = s.world
        val exists = BooleanArray(256)
        exists[0] = true
        for (body in w.bodies) exists[body.id and 0xFF] = true
        var bad = 0
        var first = 0
        for (t in 0 until w.tiles) {
            if (exists[w.water[t].toInt() and 0xFF]) continue
            if (bad++ == 0) first = t
            if (!strict) w.water[t] = 0
        }
        report("water", bad, first)
    }

    private fun animals(s: SimState) {
        val a = s.animals
        val n = a.count
        ints("animal tile", a.tile, n, s.world.tiles - 1)
        floats("animal health", a.health, n, 0f, HUNDRED, ifNaN = HUNDRED)
        floats("energy", a.energy, n, 0f, HUNDRED, ifNaN = HUNDRED)
        floats("animal temper", a.temper, n, 0f, TEN)
        tolerances("animal tolerance", a.tolerance, n)
        tolerances("unborn animal tolerance", a.unbornTolerance, n)
    }

    private fun humans(s: SimState) {
        val h = s.humans
        val n = h.count
        ints("tile", h.tile, n, s.world.tiles - 1)
        floats("health", h.health, n, 0f, HUNDRED, ifNaN = HUNDRED)
        floats("needs", h.needs, n * 5, 0f, HUNDRED)
        floats("wound", h.wound, n, 0f, HUNDRED)
        floats("clothing", h.clothing, n, 0f, MAX_CLOTHING)
        floats("traits", h.traits, n * 8, 0f, 1f)
        floats("looks", h.looks, n * 6, 0f, 1f)
        floats("maxAgeYears", h.maxAgeYears, n, MIN_AGE, MAX_AGE, ifNaN = USUAL_AGE)
        tolerances("tolerance", h.tolerance, n)
        floats("harm", h.harm, n * DeathCause.entries.size, 0f, ANY)
        floats("treated", h.treated, n, 0f, ANY)
        floats("studyDays", h.studyDays, n, 0f, ANY)
        floats("foodDebt", h.foodDebt, n, 0f, ANY)
        floats("workLeft", h.workLeft, n, -ANY, ANY, ifNaN = 0f)
        floats("unbornGenes", h.unbornGenes, n * 40, 0f, MAX_AGE, ifNaN = 0f)
        bytes("skill", h.skill, n * s.tree.nodes.size, PERCENT)
        bytes("bestSeen", h.bestSeen, n * 18, PERCENT)
        bytes("bestHandled", h.bestHandled, n * 18, PERCENT)
    }

    private fun groups(s: SimState) {
        for (town in s.settlements) {
            floats("stock", town.stock, town.stock.size, 0f, ANY)
            floats("aid", town.aid, town.aid.size, 0f, ANY)
            floats("aidToday", town.aidToday, town.aidToday.size, 0f, ANY)
            town.toolLevel = one("toolLevel", town.toolLevel, 0f, TEN)
            town.order = one("order", town.order, 0f, HUNDRED)
            town.violenceRate = one("violenceRate", town.violenceRate, 0f, 1f)
            town.edibleAverage = one("edibleAverage", town.edibleAverage, -1f, ANY)
            town.keptFood = one("keptFood", town.keptFood, 0f, ANY)
            town.keptRate = one("keptRate", town.keptRate, 0f, 1f)
            town.spoiledFood = one("spoiledFood", town.spoiledFood, 0f, ANY)
            for (other in town.trust.keys.sorted()) town.trust[other] = one("trust", town.trust.getValue(other), -ANY, ANY)
        }
        for (job in s.jobs) job.workLeft = one("job workLeft", job.workLeft, -ANY, ANY)
        for (record in s.records) record.condition = one("record condition", record.condition, 0f, HUNDRED)
    }

    private fun species(s: SimState) {
        for (p in s.plantSpecies) {
            p.growth = one("growth", p.growth, 0f, TEN)
            p.woody = one("woody", p.woody, 0f, TEN)
            p.fibre = one("fibre", p.fibre, 0f, TEN)
            p.edible = one("edible", p.edible, 0f, TEN)
            p.sap = one("sap", p.sap, 0f, TEN)
            tolerances("plant tolerance", p.tolerance, 1)
        }
        for (a in s.animalSpecies) {
            a.size = one("size", a.size, 0f, TEN)
            a.temper = one("species temper", a.temper, 0f, TEN)
            tolerances("species tolerance", a.tolerance, 1)
        }
    }

    private fun minds(s: SimState) {
        val weights = Tally()
        val feelings = Tally()
        val strengths = Tally()
        for (id in s.minds.keys.sorted()) {
            val mind = s.minds.getValue(id)
            memories(mind.memories, id, weights, feelings)
            bonds(mind.bonds, id, strengths)
        }
        report("memory weight", weights, "person")
        report("memory feeling", feelings, "person")
        report("bond strength", strengths, "person")
    }

    private fun souls(s: SimState) {
        val weights = Tally()
        val feelings = Tally()
        val strengths = Tally()
        for (soul in s.souls) {
            memories(soul.memories, soul.id, weights, feelings)
            bonds(soul.bonds, soul.id, strengths)
            bytes("soul skill", soul.skill, soul.skill.size, PERCENT)
            bytes("soul bestSeen", soul.bestSeen, soul.bestSeen.size, PERCENT)
            bytes("soul bestHandled", soul.bestHandled, soul.bestHandled.size, PERCENT)
        }
        report("soul memory weight", weights, "soul")
        report("soul memory feeling", feelings, "soul")
        report("soul bond strength", strengths, "soul")
    }

    /** Weight 0 to 100 and feeling -100 to 100 (spec 4.15). A memory's feeling cannot be set, so it is made again. */
    private fun memories(memories: ArrayList<Memory>, owner: Int, weights: Tally, feelings: Tally) {
        for (i in memories.indices) {
            val m = memories[i]
            if (!(m.weight >= 0f && m.weight <= HUNDRED)) {
                weights.add(owner)
                if (!strict) m.weight = if (m.weight.isNaN()) 0f else m.weight.coerceIn(0f, HUNDRED)
            }
            if (m.feeling < -MAX_FEELING || m.feeling > MAX_FEELING) {
                feelings.add(owner)
                if (!strict) {
                    val feeling = m.feeling.toInt().coerceIn(-MAX_FEELING, MAX_FEELING).toByte()
                    memories[i] = Memory(m.tick, m.kind, m.other, m.tile, m.tag, feeling, m.weight, m.otherName)
                }
            }
        }
    }

    /** Strength -100 to 100 (spec 4.10). */
    private fun bonds(bonds: ArrayList<Bond>, owner: Int, strengths: Tally) {
        for (i in bonds.indices) {
            val b = bonds[i]
            if (b.strength >= -HUNDRED && b.strength <= HUNDRED) continue
            strengths.add(owner)
            if (!strict) b.strength = if (b.strength.isNaN()) 0f else b.strength.coerceIn(-HUNDRED, HUNDRED)
        }
    }

    /** The ranges of spec 4.13, with lethality and spread as chances. A strain cannot be changed, so it is made again. */
    private fun strains(s: SimState) {
        for (slot in s.strains.indices) {
            val t = s.strains[slot] ?: continue
            val before = faults.size
            val spread = one("spread", t.spread, MIN_SPREAD, MAX_SPREAD, ifNaN = MIN_SPREAD)
            val lethality = one("lethality", t.lethality, MIN_LETHALITY, MAX_LETHALITY, ifNaN = MIN_LETHALITY)
            val days = whole("strain days", t.days, MIN_SICK_DAYS, MAX_SICK_DAYS)
            val immunity = whole("immunity", t.immunityDays, MIN_IMMUNITY_DAYS, MAX_IMMUNITY_DAYS)
            if (!strict && faults.size > before) {
                s.strains[slot] = Strain(t.slot, t.name, t.route, spread, lethality, days, immunity, t.bornTick)
            }
        }
    }

    /** What `EditTile` holds is put back on the tile every day, so it has the range of the tile (spec 8.1). */
    private fun holds(s: SimState) {
        val holds = s.world.holds
        for (i in holds.indices) {
            val h = holds[i]
            val before = faults.size
            val moisture = h.moisture?.let { whole("held moisture", it, 0, PERCENT) }
            val fatigue = h.fatigue?.let { whole("held fatigue", it, 0, PERCENT) }
            val taint = h.taint?.let { whole("held taint", it, 0, PERCENT) }
            if (!strict && faults.size > before) holds[i] = TileHold(h.tile, moisture, fatigue, taint)
        }
    }

    private fun air(name: String, a: Air): Air {
        val checked = Air(
            oxygen = one("$name oxygen", a.oxygen, 0f, TEN, ifNaN = 7f),
            carbonDioxide = one("$name carbonDioxide", a.carbonDioxide, 0f, TEN, ifNaN = 4f),
            poison = one("$name poison", a.poison, 0f, TEN, ifNaN = 0f),
            warmth = one("$name warmth", a.warmth, 0f, TEN, ifNaN = 6.5f),
            rain = one("$name rain", a.rain, 0f, TEN, ifNaN = 5f),
        )
        return if (checked == a) a else checked
    }

    /** One value by itself; the caller puts back what this returns, which in a strict run is never reached after a fault. */
    private fun one(name: String, value: Float, min: Float, max: Float, ifNaN: Float = 0f): Float {
        if (value >= min && value <= max) return value
        faults += "$name is $value"
        if (strict) return value
        return if (value.isNaN()) ifNaN else value.coerceIn(min, max)
    }

    /** As [one], for a whole number. */
    private fun whole(name: String, value: Int, min: Int, max: Int): Int {
        if (value in min..max) return value
        faults += "$name is $value"
        return if (strict) value else value.coerceIn(min, max)
    }

    private fun floats(name: String, values: FloatArray, size: Int, min: Float, max: Float, ifNaN: Float = 0f) {
        var bad = 0
        var first = 0
        for (i in 0 until size) {
            val v = values[i]
            if (v >= min && v <= max) continue
            if (bad++ == 0) first = i
            if (!strict) values[i] = if (v.isNaN()) ifNaN else v.coerceIn(min, max)
        }
        report(name, bad, first)
    }

    /** Five per slot, in the order of [Tol]. NaN becomes what a founder starts with (spec 4.2). */
    private fun tolerances(name: String, values: FloatArray, slots: Int) {
        var bad = 0
        var first = 0
        for (i in 0 until slots * Tol.entries.size) {
            val v = values[i]
            if (v >= 0f && v <= TEN) continue
            if (bad++ == 0) first = i
            if (!strict) values[i] = if (v.isNaN()) USUAL_TOLERANCE[i % Tol.entries.size] else v.coerceIn(0f, TEN)
        }
        report(name, bad, first)
    }

    /** Bytes are read without a sign. A value above [max] becomes [fallback], or [max] without one. */
    private fun bytes(name: String, values: ByteArray, size: Int, max: Int, fallback: Int = max) {
        var bad = 0
        var first = 0
        for (i in 0 until size) {
            if (values[i].toInt() and 0xFF <= max) continue
            if (bad++ == 0) first = i
            if (!strict) values[i] = fallback.toByte()
        }
        report(name, bad, first)
    }

    private fun ints(name: String, values: IntArray, size: Int, max: Int) {
        var bad = 0
        var first = 0
        for (i in 0 until size) {
            val v = values[i]
            if (v in 0..max) continue
            if (bad++ == 0) first = i
            if (!strict) values[i] = v.coerceIn(0, max)
        }
        report(name, bad, first)
    }

    private fun report(name: String, bad: Int, first: Int) {
        if (bad > 0) faults += "$name: $bad out of range, the first at $first"
    }

    private fun report(name: String, tally: Tally, owner: String) {
        if (tally.bad > 0) faults += "$name: ${tally.bad} out of range, the first of $owner ${tally.first}"
    }

    /** How many values of one kind are wrong, and whose the first one is. */
    private class Tally {
        var bad = 0
        var first = 0

        fun add(owner: Int) {
            if (bad++ == 0) first = owner
        }
    }

    private companion object {
        const val PERCENT = 100
        const val FIRE_DAYS = 10
        const val FLOOD_DAYS = 5
        const val SITE_LEVEL = 10
        const val POWERED_DAYS = 30
        const val TEN = 10f
        const val HUNDRED = 100f
        const val ANY = Float.MAX_VALUE
        const val MAX_SHIFT = 2f
        const val MAX_FEELING = 100
        const val MIN_SPREAD = 0.02f
        const val MAX_SPREAD = 0.4f
        const val MIN_LETHALITY = 0.001f
        const val MAX_LETHALITY = 0.3f
        const val MIN_SICK_DAYS = 5
        const val MAX_SICK_DAYS = 60
        const val MIN_IMMUNITY_DAYS = Limits.DAYS_PER_YEAR
        const val MAX_IMMUNITY_DAYS = 100 * Limits.DAYS_PER_YEAR
        const val MAX_CLOTHING = 3f
        const val MIN_AGE = 108f
        const val MAX_AGE = 132f
        const val USUAL_AGE = 120f
        val USUAL_TOLERANCE = floatArrayOf(3.5f, 8.5f, 3f, 3f, 3f)
    }
}
