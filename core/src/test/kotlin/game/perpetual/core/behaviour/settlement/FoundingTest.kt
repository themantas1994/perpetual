package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.flow
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.grow
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Founding, joining, splitting, moving and ending (spec 4.4). */
class FoundingTest {
    @Test
    fun `3 adults within 5 tiles of each other found a settlement, 2 do not`() {
        fun founded(vararg x: Int): SimState {
            val s = peopleState()
            for (each in x) s.person(s.tile(each, 16))
            Towns(s).days(1)
            return s
        }
        assertEquals(0, founded(10, 12).settlements.size)
        assertEquals(0, founded(4, 9, 15).settlements.size, "4 and 9, but 15 is 6 from 9")
        val s = founded(10, 12, 15)
        val town = s.settlements.single()
        assertTrue((0..2).all { s.humans.settlement[it] == town.id })
        assertEquals(s.humans.id.take(3), town.founders.toList())
        assertEquals(0, town.foundedTick)
        assertEquals("Place 1", town.name)
        assertTrue(town.stock.size == Good.entries.size && town.stock.all { it == 0f })

        val language = s.languages.single()
        assertEquals(town.language, language.id)
        assertEquals(-1, language.parent)
        assertTrue(s.humans.id.take(3).all { town.language in s.minds.getValue(it).languages })

        val event = s.events(EventKind.SETTLEMENT_FOUNDED).single()
        assertTrue(event.keep)
        assertEquals(town.founders[0], event.actor)
        assertEquals(town.id, event.other)
        assertEquals("Place 1", event.otherName)
        assertEquals(s.humans.name[0], event.actorName)
        assertEquals(town.home, event.tile)
    }

    @Test
    fun `children come along but do not count as founders`() {
        val s = peopleState()
        repeat(2) { s.person(s.tile(10, 10)) }
        repeat(3) { s.person(s.tile(11, 10)) { slot -> age(slot, 17f) } }
        Towns(s).days(1)
        assertEquals(0, s.settlements.size)
        s.person(s.tile(10, 11))
        Towns(s).days(1)
        assertEquals(6, s.membersOf(s.settlements.single()).size)
        assertEquals(3, s.settlements.single().founders.size)
    }

    @Test
    fun `the home is near fresh water and food if there is any within 5`() {
        val s = peopleState()
        s.flow(s.addBody(), s.tile(20, 16))
        s.grow(s.meadow(0), s.tile(14, 16), 90)
        repeat(3) { s.person(s.tile(10, 16)) }
        Towns(s).days(1)
        val home = s.settlements.single().home
        assertTrue(apart(s, home, s.tile(20, 16)) <= 5 && apart(s, home, s.tile(14, 16)) <= 5 && apart(s, home, s.tile(10, 16)) <= 5)
        assertEquals(0, s.world.water[home].toInt())
    }

    @Test
    fun `the lonely join the nearest settlement within 15 tiles`() {
        val s = peopleState(64)
        val near = s.town(s.tile(20, 10))
        val far = s.town(s.tile(50, 10))
        s.person(near.home, near)
        s.person(far.home, far)
        s.tick = 40
        val joins = s.person(s.tile(35, 10))
        val between = s.person(s.tile(36, 12))
        val outside = s.person(s.tile(36, 40))
        Towns(s).days(1)
        assertEquals(near.id, s.humans.settlement[joins], "15 away from both; the first of them")
        assertEquals(far.id, s.humans.settlement[between])
        assertEquals(-1, s.humans.settlement[outside])
        assertEquals(40, s.humans.settledTick[joins])
    }

    @Test
    fun `nobody joins a settlement that they cannot walk to`() {
        val s = peopleState(64)
        s.flowRow(s.addBody(), 20)
        val across = s.town(s.tile(20, 17))
        val far = s.town(s.tile(20, 34))
        s.person(across.home, across)
        s.person(far.home, far)
        val slot = s.person(s.tile(20, 23))
        Towns(s).days(1)
        assertEquals(far.id, s.humans.settlement[slot])

        s.humans.settlement[slot] = -1
        s.humans.tile[slot] = s.tile(20, 60)
        s.flowRow(s.world.bodies[0], 55)
        Towns(s).days(1)
        assertEquals(-1, s.humans.settlement[slot])
    }

    @Test
    fun `a settlement without members ends, and its sites stay`() {
        val s = peopleState()
        val town = s.town(s.tile(10, 10))
        val other = s.town(s.tile(30, 30)).also { it.trust[town.id] = 5f }
        s.person(other.home, other)
        s.build(SiteType.HUT, town.home)
        s.jobs += Job(5, 0, town.id, 10f)
        s.jobs += Job(6, 0, other.id, 10f)
        val towns = Towns(s)
        towns.days(1)
        assertEquals(listOf(other), s.settlements)
        assertEquals(SiteType.HUT.ordinal, s.world.siteType[town.home].toInt())
        assertEquals(listOf(6), s.jobs.map { it.tile })
        assertTrue(other.trust.isEmpty())
        val event = s.events(EventKind.SETTLEMENT_ENDED).single()
        assertTrue(event.keep)
        assertEquals(-1, event.actor)
        assertEquals(town.id, event.other)
        assertEquals("Town", event.otherName)
        assertEquals(town.home, event.tile)
        towns.days(1)
        assertEquals(1, s.events(EventKind.SETTLEMENT_ENDED).size)
    }

    /** A town of [people] in the middle of a wide meadow with ponds all over it. */
    private fun bigTown(people: Int, patch: SimState.(Settlement) -> Unit = {}): SimState {
        val s = peopleState(96)
        val pond = s.addBody()
        for (y in 4 until 96 step 8) for (x in 4 until 96 step 8) s.flow(pond, s.tile(x, y))
        s.meadow()
        val town = s.town(s.tile(48, 47), food = 500f)
        s.languages += Language(s.nextId++, -1, 0).also { town.language = it.id }
        repeat(people) { s.person(town.home, town) }
        s.patch(town)
        return s
    }

    @Test
    fun `a settlement above 60 splits, and 20 to 40 in 100 go 8 to 40 tiles away`() {
        val calm = bigTown(60)
        Towns(calm).days(60)
        assertEquals(1, calm.settlements.size)

        // Each settlement thinks of it once in 30 days
        val s = bigTown(61)
        s.tick = 100
        val towns = Towns(s)
        while (s.settlements.size == 1 && s.tick < 130) towns.days(1)
        val day = s.tick - 1
        val (old, new) = s.settlements
        val gone = s.membersOf(new).size
        assertTrue(gone in 13..24, "$gone of 61")
        assertEquals(61 - gone, s.membersOf(old).size)
        val away = apart(s, old.home, new.home)
        assertTrue(away in 8..40, "$away tiles")
        assertTrue(s.world.water[new.home].toInt() == 0)
        assertTrue(s.mapContext().resources.distance(ResourceTag.FRESH_WATER, new.home) <= 5)

        // They take their share, and their language with the day on which it began to be another
        assertEquals(gone / 61f, new.stock[Good.FOOD.ordinal] / (new.stock[Good.FOOD.ordinal] + old.stock[Good.FOOD.ordinal]), 1e-3f)
        assertEquals(old.language, new.parentLanguage)
        assertEquals(day, new.splitTick)
        val language = s.languages.last()
        assertEquals(listOf(new.language, old.language, day), listOf(language.id, language.parent, language.splitTick))
        val movers = s.membersOf(new)
        assertTrue(movers.all { s.humans.settledTick[it] == day && s.humans.home[it] == -1 && s.humans.purpose[it].toInt() == -1 })
        assertTrue(movers.all { new.language in s.minds.getValue(s.humans.id[it]).languages })
        assertEquals(movers.size, new.founders.size)
        assertEquals(1, s.events(EventKind.SETTLEMENT_FOUNDED).size)
        assertEquals(if (away > 20) gone else 0, s.events(EventKind.JOURNEY).size)
    }

    @Test
    fun `families go together`() {
        repeat(20) { seed ->
            val s = bigTown(0)
            val town = s.settlements[0]
            repeat(16) {
                val woman = s.person(town.home, town)
                val man = s.person(town.home, town)
                val ids = listOf(woman, man).map { s.humans.id[it] }
                s.minds.getValue(ids[0]).bonds += Bond(ids[1], BondKind.PARTNER, 60f)
                s.minds.getValue(ids[1]).bonds += Bond(ids[0], BondKind.PARTNER, 60f)
                s.person(town.home, town) { child ->
                    age(child, 9f)
                    mother[child] = ids[0]
                }
                s.person(town.home, town) { child ->
                    age(child, 12f)
                    father[child] = ids[1]
                }
            }
            Towns(s, s.mapContext(seed.toLong())).days(30)
            assertEquals(2, s.settlements.size)
            for (family in 0 until 16) assertEquals(1, (0..3).map { s.humans.settlement[family * 4 + it] }.distinct().size)
        }
    }

    @Test
    fun `the size limit grows with talk, villages, law and drains`() {
        fun splits(people: Int, patch: SimState.(Settlement) -> Unit): Boolean = bigTown(people, patch).let {
            Towns(it).days(30)
            it.settlements.size > 1
        }
        fun SimState.know(many: Int, action: String) = repeat(many) { humans.learnTo(it, action) }
        assertTrue(!splits(120) { know(40, "talk") })
        assertTrue(splits(120) { know(39, "talk") }, "less than a third")
        assertTrue(splits(151) { know(151, "talk") })
        assertTrue(!splits(600) { know(1, "planVillage") })
        assertTrue(splits(601) { know(1, "planVillage") })
        assertTrue(!splits(2000) { know(1, "keepLaw") })
        assertTrue(splits(2001) { know(1, "keepLaw") })
        assertTrue(!splits(2001) { know(1, "drain") })
    }

    @Test
    fun `60 days of hunger over 60 on average split a settlement`() {
        val s = bigTown(20)
        for (slot in 0 until 20) s.humans.need(slot, Need.HUNGER, 61f)
        val towns = Towns(s)
        towns.days(59)
        assertEquals(1, s.settlements.size)
        assertEquals(59, s.settlements[0].hungryDays)
        towns.days(30)
        assertEquals(2, s.settlements.size)
        assertTrue(s.settlements[0].hungryDays < 60)

        val fed = bigTown(20)
        for (slot in 0 until 20) fed.humans.need(slot, Need.HUNGER, 60f)
        Towns(fed).days(100)
        assertEquals(1, fed.settlements.size)
        assertEquals(0, fed.settlements[0].hungryDays)
    }

    @Test
    fun `nobody splits off where there is nowhere to go, or no room for another settlement`() {
        val island = peopleState(96)
        val sea = island.addBody(salt = 8f)
        for (t in 0 until 96 * 96) if (apart(island, t, island.tile(48, 48)) > 6) island.flow(sea, t)
        island.meadow()
        val town = island.town(island.tile(48, 48))
        repeat(80) { island.person(town.home, town) }
        Towns(island).days(40)
        assertEquals(1, island.settlements.size)

        val full = bigTown(80)
        repeat(Limits.MAX_SETTLEMENTS - 1) {
            val other = full.town(full.tile(1, 1))
            full.person(other.home, other)
        }
        Towns(full).days(31)
        assertEquals(Limits.MAX_SETTLEMENTS, full.settlements.size)
    }

    /** 10 nomads in a place where food fails after a year. */
    private fun nomads(site: Boolean, left: Int): SimState {
        val s = bigTown(10)
        val towns = Towns(s)
        if (site) s.build(SiteType.STORE, s.tile(50, 47))
        // The store is full, so only the plants count
        towns.days(365) { it.settlements[0].stock[Good.FOOD.ordinal] = 1_000f }
        val home = s.settlements[0].home
        for (y in 40..54) for (x in 41..55) s.plants[s.tile(x, y) * 24] = left.toByte()
        towns.ctx.resources.rebuild(s)
        towns.days(15) { it.settlements[0].stock[Good.FOOD.ordinal] = 1_000f }
        if (s.settlements[0].home != home) assertTrue(apart(s, home, s.settlements[0].home) in 8..40)
        return s
    }

    @Test
    fun `nomads move when food nearby falls below 30 in 100 of its average`() {
        val at = 96 * 47 + 48
        val moved = nomads(site = false, left = 10)
        assertNotEquals(at, moved.settlements.single().home)
        assertTrue(moved.membersOf(moved.settlements[0]).all { moved.humans.purpose[it].toInt() == -1 })
        assertEquals(at, nomads(site = false, left = 30).settlements.single().home)
        assertEquals(at, nomads(site = true, left = 10).settlements.single().home)
    }

    /** Where 5 nomads in a bare place go. Good places are [dry] tiles beyond the reach of their water, to the east of 10, 32. */
    private fun leaveBareGround(vararg dry: Int, patch: SimState.(Settlement) -> Unit = {}): Int {
        val s = peopleState(64)
        val plant = s.addPlant(edible = 8f)
        val pond = s.addBody()
        s.flow(pond, s.tile(10, 31))
        for (gap in dry) s.flow(pond, s.tile(10 + 5 + gap + 6, 31))
        for (gap in dry) {
            for (y in 24..40) {
                for (x in 10 + 5 + gap + 1..10 + 5 + gap + 11) {
                    if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 40 + gap)
                }
            }
        }
        val town = s.town(s.tile(10, 32))
        town.edibleAverage = 1_000f
        repeat(5) { s.person(town.home, town) }
        s.patch(town)
        Towns(s).days(10)
        return town.home % 64
    }

    @Test
    fun `nomads cross dry land only as far as they can live, and only if there is no other way`() {
        assertTrue(leaveBareGround(5) in 21..31)
        assertTrue(leaveBareGround(10) in 26..36, "drier than anyone likes, but they are fed and strong")
        assertEquals(10, leaveBareGround(18), "nobody would arrive")
        // Where a little still grows at home, the land behind the dry stretch is not worth those who die on the way
        fun aLittleLeft(dry: Int) = leaveBareGround(dry) { town ->
            town.edibleAverage = 10_000f
            for (t in 0 until world.tiles) if (t % 64 < 16 && world.water[t].toInt() == 0) grow(0, t, 32)
        }
        assertTrue(aLittleLeft(5) in 21..31)
        assertEquals(10, aLittleLeft(10))
        assertTrue(leaveBareGround(5, 26) in 21..31)
    }

    @Test
    fun `those whom the heat harms go where it is cooler`() {
        // It is hottest in the middle of the map, and as good to live everywhere
        fun homeAfter(harm: Float): Float {
            val s = peopleState(64)
            val plant = s.addPlant(edible = 8f)
            val river = s.addBody()
            for (y in 0 until 64) s.flow(river, s.tile(30, y))
            for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) s.grow(plant, t, 60)
            val town = s.town(s.tile(32, 32), food = 100f)
            repeat(5) { s.person(town.home, town) { slot -> this.harm[slot * DeathCause.entries.size + DeathCause.HEAT.ordinal] = harm } }
            Towns(s).days(10)
            return effectiveWarmth(s, town.home)
        }
        assertTrue(homeAfter(harm = 10f) > 8.9f)
        assertTrue(homeAfter(harm = 20f) < 8.6f, "${homeAfter(harm = 20f)}")
    }

    @Test
    fun `those who have nothing in store and little around them leave even houses, unless they have sown`() {
        fun homeAfter(food: Float, there: Int, field: Boolean = false): Boolean {
            val s = peopleState(64)
            val plant = s.addPlant(edible = 8f)
            val river = s.addBody()
            for (y in 0 until 64) s.flow(river, s.tile(30, y))
            // Almost nothing is left here
            for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) s.grow(plant, t, if (t / 64 < 36) there else 5)
            val home = s.tile(32, 50)
            s.build(SiteType.STORE, s.tile(33, 50))
            if (field) s.build(SiteType.FIELD, s.tile(34, 50))
            val town = s.town(home)
            repeat(10) { s.person(home, town) }
            Towns(s).days(10) { town.stock[Good.FOOD.ordinal] = food }
            return town.home == home
        }
        assertFalse(homeAfter(food = 0f, there = 90))
        assertTrue(homeAfter(food = 0f, there = 5), "it is no better anywhere")
        assertTrue(homeAfter(food = 0f, there = 90, field = true), "a harvest is to come")
        assertTrue(homeAfter(food = 50f, there = 90), "they have enough")
    }

    @Test
    fun `plants across the water do not keep nomads where they can gather nothing`() {
        val s = peopleState(64)
        val plant = s.addPlant(edible = 8f)
        val sea = s.addBody(salt = 8f)
        // Home is on the shore of a sound of 3 tiles with a meadow beyond it, and there is a better place to the west
        for (y in 0 until 64) for (x in 41..43) s.flow(sea, s.tile(x, y))
        s.flow(s.addBody(), s.tile(38, 31), s.tile(22, 31))
        for (y in 20..44) for (x in 44..60) s.grow(plant, s.tile(x, y), 90)
        for (y in 24..40) for (x in 16..27) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 60)
        for (y in 24..40) for (x in 32..40) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 60)
        val town = s.town(s.tile(40, 32))
        repeat(5) { s.person(town.home, town) }
        val towns = Towns(s)
        towns.days(10)
        assertEquals(40, town.home % 64, "there is enough yet")
        for (y in 24..40) for (x in 32..40) s.plants[s.tile(x, y) * 24] = 5
        towns.days(10)
        assertTrue(town.home % 64 in 16..32, "${town.home % 64}, ${town.home / 64}")
    }

    @Test
    fun `hunger alone does not drive nomads from a place where much grows`() {
        val home = leaveBareGround(5) { town ->
            town.hungryDays = 30
            for (slot in 0 until 5) humans.need(slot, Need.HUNGER, 90f)
            for (y in 26..38) for (x in 5..15) if (world.water[tile(x, y)].toInt() == 0) grow(0, tile(x, y), 20)
        }
        assertEquals(10, home)
    }

    @Test
    fun `rich land behind a desert does not hide the poorer place that people can walk to`() {
        val s = peopleState(96)
        val plant = s.addPlant(edible = 8f)
        // Water reaches 5 tiles: up to 15, from 17 to 27, and after 14 dry tiles from 42 on, where there are many good places
        s.flow(s.addBody(), s.tile(10, 47), s.tile(22, 47))
        val river = s.addBody()
        for (y in 20..76) s.flow(river, s.tile(47, y))
        for (y in 42..52) for (x in 18..26) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 50)
        for (y in 15..80) for (x in 42..52) if (s.world.water[s.tile(x, y)].toInt() == 0) s.grow(plant, s.tile(x, y), 90)
        val town = s.town(s.tile(10, 48))
        town.edibleAverage = 1_000f
        repeat(5) { s.person(town.home, town) }
        Towns(s).days(10)
        assertTrue(town.home % 96 in 17..27, "${town.home % 96}, ${town.home / 96}")
    }

    @Test
    fun `rich land round a long bay does not hide the poorer place on this side`() {
        val s = peopleState(128)
        val plant = s.addPlant(edible = 8f)
        // The way round the river is longer than anyone looks, though there is one, with water all along it
        val river = s.addBody()
        for (y in 28 until 128) s.flow(river, s.tile(60, y))
        for (y in 58..104) for (x in 62..72) s.grow(plant, s.tile(x, y), 90)
        for (y in 58..70) for (x in 40..50) s.grow(plant, s.tile(x, y), 50)
        s.flow(river, s.tile(45, 64))
        val town = s.town(s.tile(56, 64))
        town.edibleAverage = 10_000f
        repeat(5) { s.person(town.home, town) }
        Towns(s).days(10)
        assertTrue(town.home % 128 in 35..50, "${town.home % 128}, ${town.home / 128}")
    }

    @Test
    fun `a move of more than 20 tiles is a journey for all`() {
        val s = peopleState(96)
        s.meadow(5)
        val town = s.town(s.tile(10, 48))
        // A brook all the way
        s.flow(s.addBody(), *IntArray(40) { s.tile(8 + it, 42) })
        for (y in 44..52) for (x in 38..48) s.plants[s.tile(x, y) * 24] = 90
        repeat(5) { s.person(town.home, town) }
        town.edibleAverage = 1_000_000f
        val towns = Towns(s)
        towns.days(10)
        val away = apart(s, s.tile(10, 48), town.home)
        assertTrue(away > 20, "$away")
        assertEquals(5, s.events(EventKind.JOURNEY).size)
        assertTrue(s.events(EventKind.JOURNEY).all { it.tile == town.home && !it.keep })
    }

    @Test
    fun `a settlement without water moves to where there is some, even with houses`() {
        val s = peopleState(64)
        s.meadow()
        s.flow(s.addBody(), s.tile(40, 20))
        val town = s.contentTown(s.tile(20, 20))
        repeat(5) { s.person(town.home, town) }
        Towns(s).days(10)
        assertTrue(apart(s, town.home, s.tile(40, 20)) <= 5)
    }

    @Test
    fun `a home that was painted over with water goes to the nearest land`() {
        val s = peopleState()
        val town = s.town(s.tile(16, 16))
        s.person(s.tile(20, 16), town)
        val lake = s.addBody()
        for (y in 14..18) for (x in 14..18) s.flow(lake, s.tile(x, y))
        Towns(s).days(1)
        assertEquals(3, apart(s, town.home, s.tile(16, 16)))
        assertEquals(0, s.world.water[town.home].toInt())
    }

    @Test
    fun `a place is worth what can be gathered there on foot`() {
        fun worth(patch: SimState.(Int) -> Unit): Float {
            val s = peopleState()
            val plant = s.addPlant(edible = 8f)
            s.patch(plant)
            return SiteSearch(Walker(FakeOthers()).also { it.beginDay(s) }).livelihood(s, s.mapContext(), s.tile(16, 16))
        }
        fun SimState.ring(from: Int, to: Int) = (0 until world.tiles).filter { apart(this, it, tile(16, 16)) in from..to }
        val open = worth { plant -> ring(5, 5).forEach { grow(plant, it, 60) } }
        assertTrue(open > 0)
        val island = worth { plant ->
            flow(addBody(), *ring(1, 4).toIntArray())
            ring(5, 5).forEach { grow(plant, it, 60) }
        }
        assertEquals(0f, island, "the food is 5 tiles from the only ground they have")
    }

    @Test
    fun `a new home is not on poison, rock or somebody's site`() {
        val s = bigTown(61)
        val poison = s.addMaterial(fertility = 7f, poison = 5f)
        for (t in 0 until s.world.tiles) if (t % 96 < 48) s.paint(poison, t)
        for (t in 0 until s.world.tiles) if (t / 96 < 40 && s.world.water[t].toInt() == 0) s.build(SiteType.FIELD, t)
        Towns(s).days(30)
        val home = s.settlements[1].home
        assertTrue(home % 96 >= 48 && home / 96 >= 40, "${home % 96}, ${home / 96}")
    }
}
