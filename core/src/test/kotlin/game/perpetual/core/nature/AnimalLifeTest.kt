package game.perpetual.core.nature

import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Tol
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.biomass
import game.perpetual.core.world.build
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class AnimalLifeTest {
    private fun apart(s: SimState, a: Int, b: Int): Int {
        val side = s.world.side
        return maxOf(abs(a % side - b % side), abs(a / side - b / side))
    }

    @Test
    fun `T-NAT-1 a grazer without plants starves`() {
        fun after45Days(grass: Int) = natureState {
            lakeRow(8)
            growAll(GRASS, grass)
            repeat(10) { place(DEER, tile(it, 6)) }
        }.also { it.live(45, makeContext()) }.alive(DEER)
        assertEquals(0, after45Days(grass = 0))
        assertEquals(10, after45Days(grass = 60))
    }

    @Test
    fun `T-NAT-1 salted water kills the grazers that drink it`() {
        fun after45Days(salt: Float) = natureState {
            lakeRow(8, salt = salt)
            growAll(GRASS, 60)
            repeat(10) { place(DEER, tile(it, 6)) }
        }.also { it.live(45, makeContext()) }.alive(DEER)
        assertEquals(0, after45Days(salt = 8f))
        assertEquals(10, after45Days(salt = 2f))
    }

    @Test
    fun `T-NAT-1 fish vanish at acid 8`() {
        fun after30Days(acid: Float) = natureState {
            lake(0..15, acid = acid)
            for (t in 0 until 256) grow(WEED, t, 50)
            repeat(10) {
                place(SMALL_FISH, tile(it, 6))
                place(SHELLFISH, tile(it, 9))
            }
        }.also { it.live(30, makeContext()) }.animals.count
        assertEquals(0, after30Days(acid = 8f))
        assertEquals(20, after30Days(acid = 1f))
    }

    @Test
    fun `poisoned water costs a drinker health`() {
        // waterHarm of poison 5 is 0.4: 8 health a day, of which 3 come back
        val s = natureState {
            lakeRow(8, poison = 5f)
            growAll(GRASS, 60)
            place(DEER, tile(5, 6))
        }
        s.live(3, makeContext())
        assertEquals(85f, s.animals.health[0], 0.01f)
    }

    @Test
    fun `energy is used up by size and comes back from plants by what they are worth`() {
        val s = natureState {
            lakeRow(8)
            stopGrowth()
            growAll(BERRY, 50)
            place(DEER, tile(5, 6))
            place(DEER, tile(9, 6)) { energy[it] = 40f }
        }
        s.live(3, makeContext())
        assertEquals(88f, s.animals.energy[0], 0.01f)
        // 0.2 x 6 x 3 days = 3.6 points, 3 or 4 by chance, of 8 x 6 energy each
        assertEquals(100f, s.animals.energy[1], 0.01f)
        assertTrue(50 * 240 - (0 until 256).sumOf { s.biomass(BERRY, it) } in 3..4)
    }

    @Test
    fun `a hungry grazer goes to the best tile within its speed`() {
        val s = natureState(32) {
            lakeRow(12)
            stopGrowth()
            // Grazers leave 5 points standing, so the first two tiles hold less than a deer eats in three days
            growAll(GRASS, 6)
            grow(GRASS, tile(11, 10), 7)
            grow(GRASS, tile(13, 10), 60)
            place(DEER, tile(6, 10)) { energy[it] = 40f }
            place(DEER, tile(20, 9)) { energy[it] = 40f }
        }
        // Speed 6 reaches x = 12 from the first, and x = 14 from the second
        s.live(3, makeContext())
        assertEquals(s.tile(11, 10), s.animals.tile[0])
        assertEquals(s.tile(20, 9), s.animals.tile[1])
    }

    @Test
    fun `food without water near is the second choice`() {
        val s = natureState(32) {
            lakeRow(3)
            stopGrowth()
            growAll(GRASS, 6)
            for (x in 0 until 32) grow(GRASS, tile(x, 10), 60)
            place(DEER, tile(6, 8)) { energy[it] = 40f }
        }
        s.live(3, makeContext())
        assertTrue(s.animals.tile[0] / 32 <= 9)
    }

    @Test
    fun `the wrong warmth and too little oxygen take health`() {
        fun loss(change: SimState.() -> Unit): Float {
            val s = natureState {
                lakeRow(8)
                place(DEER, tile(5, 7))
                change()
            }
            s.live(3, makeContext())
            return if (s.animals.count == 0) 100f else 100f - s.animals.health[0]
        }
        assertEquals(0f, loss {})
        // Row 7 is 0.75 warmer than the air, so 10 there: 1 point above 9, 4 health a day
        assertEquals(12f, loss { setAir { copy(warmth = 9.25f) } }, 0.01f)
        // Half a point of oxygen too little: stress 1 and breathing 10 + 5
        assertEquals(57f, loss { setAir { copy(oxygen = 2.5f) } }, 0.01f)
        assertEquals(12f, loss { setAir { copy(poison = 4f) } }, 0.01f)
    }

    @Test
    fun `hunters catch prey by the sizes of both, and leave a corpse`() {
        val s = natureState(32)
        val ctx = makeContext()
        val system = natureSystem()
        s.lakeRow(8)
        var kills = 0
        repeat(TRIALS) {
            while (s.animals.count > 0) s.animals.remove(0)
            s.tick = SPRING
            s.world.carrion.fill(0)
            s.place(CAT, s.tile(10, 10)) { energy[it] = 50f }
            s.place(CATTLE, s.tile(12, 10))
            s.live(3, ctx, system)
            if (s.alive(CATTLE) == 0) {
                kills++
                assertEquals(50f - 13.2f + 60f, s.animals.energy[0], 0.01f)
                assertEquals(64, s.world.carrion.sum())
            }
        }
        // 0.25 x 6/8 a day, in one of three days
        assertEquals(1 - 0.8125 * 0.8125 * 0.8125, kills / TRIALS.toDouble(), 0.05)
        assertTrue(ctx.saw(Phenomenon.DEAD_ANIMAL))
    }

    @Test
    fun `prey runs from a hunter within two tiles, and gets away by the speeds of both`() {
        fun runs(hunter: Int, distance: Int): Double {
            val s = natureState(32) { lakeRow(12) }
            val ctx = makeContext()
            val system = natureSystem()
            var ran = 0
            repeat(TRIALS) {
                while (s.animals.count > 0) s.animals.remove(0)
                s.tick = SPRING
                s.place(DEER, s.tile(15, 16))
                s.place(hunter, s.tile(15 + distance, 16))
                s.live(3, ctx, system)
                val far = apart(s, s.animals.tile[0], s.tile(15 + distance, 16))
                if (far != distance) {
                    ran++
                    assertEquals(distance + 6, far)
                }
            }
            return ran / TRIALS.toDouble()
        }
        assertEquals(6 / 14.0, runs(WOLF, 2), 0.05)
        assertEquals(0.0, runs(WOLF, 3))
        assertEquals(0.0, runs(CATTLE, 1))
    }

    @Test
    fun `animals run from armed people`() {
        val s = natureState(32, armedTree) { lakeRow(12) }
        val armed = NatureSystem { _, _, _, _ -> 1f }
        val ctx = makeContext()
        var ran = 0
        s.addPerson(s.tile(16, 16)) { known[it * 6] = 1L }
        repeat(TRIALS) {
            while (s.animals.count > 0) s.animals.remove(0)
            s.tick = SPRING
            s.place(DEER, s.tile(15, 16))
            s.live(3, ctx, armed)
            if (s.animals.tile[0] != s.tile(15, 16)) ran++
        }
        assertEquals(6 / 10.0, ran / TRIALS.toDouble(), 0.05)
        // Someone who knows arms but cannot have any now is no danger
        while (s.animals.count > 0) s.animals.remove(0)
        s.tick = SPRING
        s.place(DEER, s.tile(15, 16))
        s.live(6, ctx, NatureSystem { _, _, _, _ -> 0f })
        assertEquals(s.tile(15, 16), s.animals.tile[0])
    }

    /** The share of updates in which a full grown doe that could conceive does. */
    private fun conceptions(trials: Int, change: SimState.() -> Unit = {}): Double {
        val s = natureState(32) {
            lakeRow(8)
            place(DEER, tile(10, 10))
            place(DEER, tile(14, 10)) { female[it] = false }
            change()
        }
        val ctx = makeContext()
        val system = natureSystem()
        var count = 0
        repeat(trials) {
            s.animals.energy.fill(100f, 0, s.animals.count)
            s.live(3, ctx, system)
            if (s.animals.dueTick[0] >= 0) count++
            s.animals.dueTick[0] = -1
            s.tick -= 3
        }
        return count / trials.toDouble()
    }

    @Test
    fun `a female conceives with chance 0-01 a day when a mature male is near`() {
        assertEquals(0.03, conceptions(8000), 0.006)
        assertEquals(0.0, conceptions(1000) { animals.tile[1] = tile(15, 10) })
        assertEquals(0.0, conceptions(1000) { animals.bornTick[1] = tick - 490 })
        assertEquals(0.0, conceptions(1000) { animals.female[1] = true })
        assertEquals(0.0, conceptions(1000) { animals.restUntil[0] = tick + 100 })
        assertEquals(0.0, conceptions(1000) { animals.bornTick[0] = tick - 400 })
        assertEquals(
            0.0,
            conceptions(1000) {
                animalSpecies[DEER].size = 10f
                animalSpecies[DEER].capShare = 0f
            },
        )
    }

    @Test
    fun `tame animals conceive half as often again`() {
        val tame = conceptions(8000) {
            val town = addSettlement(tile(12, 10))
            animals.owner.fill(town.id, 0, 2)
        }
        assertEquals(0.045, tame, 0.007)
    }

    @Test
    fun `T-KNO-7 a birth gives a litter, tires the mother and leaves its signs`() {
        val s = natureState {
            lakeRow(8)
            growAll(GRASS, 60)
            place(RABBIT, tile(5, 6)) {
                dueTick[it] = tick
                for (i in 0 until 5) unbornTolerance[it * 5 + i] = 3f + i
            }
        }
        val ctx = makeContext()
        val system = natureSystem()
        while (s.animals.count == 1) s.live(1, ctx, system)
        val a = s.animals
        assertEquals(6, a.count)
        assertEquals(-1, a.dueTick[0])
        assertEquals(s.tick - 1 + 31, a.restUntil[0])
        assertEquals(100f - 7.2f - 30f, a.energy[0], 0.01f)
        for (slot in 1..5) {
            assertEquals(RABBIT, a.species[slot].toInt())
            assertEquals(a.tile[0], a.tile[slot])
            assertEquals(s.tick - 1, a.bornTick[slot])
            for (i in 0 until 5) assertEquals(3f + i, a.tolerance[slot * 5 + i], 0.2001f)
            assertEquals(-1, a.owner[slot])
        }
        assertTrue(ctx.saw(Phenomenon.YOUNG_ANIMAL) && ctx.saw(Phenomenon.BIRTH_SEEN))
        assertFalse(ctx.saw(Phenomenon.DEAD_ANIMAL))
    }

    @Test
    fun `T-KNO-7 fish are born and die without a sign on land`() {
        val s = natureState {
            lake(0..15)
            for (t in 0 until 256) grow(WEED, t, 50)
            place(SMALL_FISH, tile(5, 6)) { dueTick[it] = tick }
            place(SMALL_FISH, tile(9, 6)) { health[it] = 0f }
        }
        val ctx = makeContext()
        s.live(3, ctx)
        assertEquals(9, s.animals.count)
        assertTrue(ctx.signs.raised.isEmpty())
        assertEquals(0, s.world.carrion.sum())
    }

    @Test
    fun `T-NAT-3 a child differs from its parents' average by at most 0-2`() {
        val s = natureState(32) { lakeRow(8) }
        val ctx = makeContext()
        val system = natureSystem()
        val differences = ArrayList<Float>()
        repeat(1500) {
            while (s.animals.count > 0) s.animals.remove(0)
            s.tick = SPRING
            s.place(RABBIT, s.tile(10, 10)) { for (i in 0 until 5) tolerance[it * 5 + i] = 2f }
            s.place(RABBIT, s.tile(11, 10)) { slot ->
                female[slot] = false
                for (i in 0 until 5) tolerance[slot * 5 + i] = 4f
            }
            // The range 2 to 2, 4 to 4 is all stress, so the pair is kept well by hand
            var days = 0
            while (s.animals.dueTick[0] < 0 && days < 900) {
                s.animals.energy.fill(100f, 0, 2)
                s.animals.health.fill(100f, 0, 2)
                s.live(3, ctx, system)
                days += 3
            }
            if (s.animals.dueTick[0] < 0) return@repeat
            s.animals.dueTick[0] = s.tick
            s.animals.health.fill(100f, 0, 2)
            s.live(3, ctx, system)
            for (slot in 2 until s.animals.count) for (i in 0 until 5) differences += s.animals.tolerance[slot * 5 + i] - 3f
        }
        assertTrue(differences.size > 5_000)
        assertTrue(differences.all { abs(it) <= 0.2001f })
        assertEquals(0.0, differences.average(), 0.01)
        assertEquals(0.05, kotlin.math.sqrt(differences.map { it * it.toDouble() }.average()), 0.005)
    }

    @Test
    fun `T-NAT-3 a slow fall of oxygen keeps some of the animals that a sudden one kills`() {
        fun rabbits(oxygenOnDay: (Int) -> Float): SimState {
            val s = natureState {
                lakeRow(8)
                growAll(GRASS, 60)
                repeat(60) { n -> place(RABBIT, tile(n % 16, 4 + n / 16)) { female[it] = n % 2 == 0 } }
            }
            var day = 0
            s.live(300 * 365, makeContext()) { s.setAir { copy(oxygen = oxygenOnDay(++day)) } }
            return s
        }
        val slow = rabbits { 3.3f - 3f * it / (300 * 365) }
        assertTrue(slow.alive(RABBIT) > 20, "${slow.alive(RABBIT)}")
        val needs = (0 until slow.animals.count).map { slow.animals.tolerance[it * 5 + Tol.OXYGEN_MIN.ordinal] }.average()
        assertTrue(needs < 0.5, "$needs")
        assertEquals(0, rabbits { if (it < 365) 3.3f else 0.3f }.alive(RABBIT))
    }

    @Test
    fun `T-NAT-2 the cap holds for a thousand days of forced breeding`() {
        val s = natureState(64) {
            lakeRow(20)
            lakeRow(40)
            for (kind in animalSpecies) {
                kind.capShare = 0.3f
                kind.litter = 12
                kind.gestationDays = 1
                kind.matureDays = 1
            }
            for (n in 0 until 3000) {
                place(intArrayOf(DEER, GOAT, CATTLE, RABBIT, FOWL, RAT)[n % 6], tile(n % 64, 41 + n / 64 % 20)) {
                    female[it] =
                        n % 4 < 2
                }
            }
        }
        // 14 shares of 0.3 are scaled down to a fourteenth each
        val ceiling = 20_000 / 14
        val ctx = makeContext()
        var most = 0
        s.live(1000, ctx) {
            s.animals.energy.fill(100f, 0, s.animals.count)
            s.animals.health.fill(100f, 0, s.animals.count)
            assertTrue(s.animals.count <= 20_000)
            most = maxOf(most, s.alive(RABBIT))
        }
        assertTrue(most in ceiling * 9 / 10..ceiling, "$most of $ceiling")

        // The same with one share for all: only the total stops them
        for (kind in s.animalSpecies) kind.capShare = if (kind.id in listOf(DEER, GOAT)) 0.5f else 0f
        var highest = 0
        s.live(1000, ctx) {
            s.animals.energy.fill(100f, 0, s.animals.count)
            s.animals.health.fill(100f, 0, s.animals.count)
            highest = maxOf(highest, s.animals.count)
        }
        assertTrue(highest in 18_000..20_000, "$highest")
    }

    @Test
    fun `old animals die, each at an age of its own that does not change`() {
        fun survivors(seed: Long, share: Float): Set<Int> {
            val s = natureState(32) {
                lakeRow(8)
                val age = (animalSpecies[DEER].lifespanDays * share).toInt()
                repeat(300) { n -> place(DEER, tile(n % 32, 10 + n / 32)) { bornTick[it] = tick - age } }
            }
            s.live(30, makeContext(seed))
            return (0 until s.animals.count).map { s.animals.id[it] }.toSet()
        }
        assertEquals(300, survivors(1, 0.89f).size)
        assertEquals(0, survivors(1, 1.11f).size)
        val half = survivors(1, 1f)
        assertTrue(half.size in 110..190, "${half.size}")
        assertEquals(half, survivors(2, 1f))
    }

    @Test
    fun `a corpse lies for thirty days`() {
        val s = natureState {
            lakeRow(8)
            place(DEER, tile(5, 5)) { health[it] = 0f }
        }
        val ctx = makeContext()
        val system = natureSystem()
        s.live(1, ctx, system)
        assertEquals(0, s.animals.count)
        assertEquals(40, s.world.carrion[s.tile(5, 5)].toInt())
        assertEquals(listOf(s.tile(5, 5) to Phenomenon.DEAD_ANIMAL.ordinal), ctx.signs.raised.toList())
        s.live(29, ctx, system)
        assertEquals(40, s.world.carrion[s.tile(5, 5)].toInt())
        s.live(2, ctx, system)
        assertEquals(0, s.world.carrion[s.tile(5, 5)].toInt())
        assertEquals(0, s.world.carrionDays[s.tile(5, 5)].toInt())
    }

    @Test
    fun `an animal species that dies out is told of once`() {
        val s = natureState {
            lakeRow(8)
            growAll(GRASS, 60)
            place(DEER, tile(5, 6))
            place(GOAT, tile(6, 6))
        }
        val ctx = makeContext(state = s)
        s.live(1, ctx)
        assertTrue(s.animalSpecies[DEER].alive)
        assertFalse(s.animalSpecies[WOLF].alive)
        s.animals.health[0] = 0f
        s.live(5, ctx)
        val event = ctx.events.single()
        assertEquals(EventKind.EXTINCTION, event.kind)
        assertEquals(DEER, event.other)
        assertEquals(s.animalSpecies[DEER].name, event.tag)
        assertTrue(event.keep)
    }

    @Test
    fun `animals leave a burning tile the same day`() {
        val s = natureState {
            lakeRow(8)
            for (n in 0 until 6) {
                place(DEER, tile(2 * n, 5))
                world.fireDays[tile(2 * n, 5)] = 4
            }
        }
        s.live(1, makeContext())
        for (slot in 0 until 6) assertEquals(0, s.world.fireDays[s.animals.tile[slot]].toInt())
    }

    @Test
    fun `whoever is in the wrong element goes back or dies`() {
        val s = natureState(32) {
            lakeRow(8)
            place(SMALL_FISH, tile(5, 10))
            place(SMALL_FISH, tile(5, 20))
            lake(20..30)
            place(DEER, tile(20, 21))
            place(DEER, tile(20, 26))
            place(FOWL, tile(9, 26))
            place(DEER, tile(25, 26))
            world.siteType[tile(25, 26)] = SiteType.BRIDGE.ordinal.toByte()
        }
        s.animals.tile[1] = s.tile(5, 14)
        s.live(1, makeContext())
        val left = (0 until s.animals.count).associate { s.animals.id[it] to s.animals.tile[it] }
        assertEquals(4, left.size)
        assertEquals(8, left.getValue(1) / 32)
        assertEquals(19, left.getValue(3) / 32)
        assertEquals(s.tile(9, 26), left.getValue(5))
        assertEquals(s.tile(25, 26), left.getValue(6))
    }

    @Test
    fun `a tame animal stays near home, and is wild again without its settlement`() {
        val s = natureState(32) {
            lakeRow(16)
            growAll(GRASS, 5)
            for (x in 0 until 32) grow(GRASS, tile(x, 6), 90)
            val town = addSettlement(tile(12, 12))
            repeat(8) { n -> place(GOAT, tile(9 + n, 12)) { owner[it] = town.id } }
        }
        val ctx = makeContext()
        val system = natureSystem()
        s.live(400, ctx, system) {
            for (slot in 0 until s.animals.count) assertTrue(apart(s, s.animals.tile[slot], s.tile(12, 12)) <= 5)
        }
        s.animals.tile[0] = s.tile(12, 22)
        s.live(6, ctx, system)
        assertTrue(apart(s, s.animals.tile[0], s.tile(12, 12)) <= 5)
        s.settlements.clear()
        s.live(3, ctx, system)
        assertTrue((0 until s.animals.count).all { s.animals.owner[it] == -1 })
    }

    @Test
    fun `the young of tame animals are tamer and belong to the same settlement`() {
        val s = natureState {
            lakeRow(8)
            val town = addSettlement(tile(5, 5))
            place(CATTLE, tile(5, 6)) {
                owner[it] = town.id
                dueTick[it] = tick
            }
            place(CATTLE, tile(6, 6)) {
                owner[it] = town.id
                dueTick[it] = tick
                temper[it] = 0.05f
            }
            place(DEER, tile(7, 6)) { dueTick[it] = tick }
        }
        s.live(3, makeContext())
        val young = (3 until s.animals.count).map { Triple(s.animals.species[it].toInt(), s.animals.temper[it], s.animals.owner[it]) }
        val town = s.settlements.single().id
        assertEquals(setOf(Triple(CATTLE, 2.9f, town), Triple(CATTLE, 0f, town), Triple(DEER, 5f, -1)), young.toSet())
    }

    @Test
    fun `a dog leaves the herd of its settlement alone`() {
        val s = natureState {
            lakeRow(8)
            val town = addSettlement(tile(5, 5))
            place(WOLF, tile(5, 6)) {
                owner[it] = town.id
                energy[it] = 40f
            }
            place(GOAT, tile(6, 6)) { owner[it] = town.id }
        }
        val ctx = makeContext()
        s.live(3, ctx)
        assertEquals(s.tile(6, 6), s.animals.tile[1], "the goat does not run from it either")
        s.live(6, ctx)
        assertEquals(1, s.alive(GOAT))
    }

    @Test
    fun `rats eat from the stores near them`() {
        val s = natureState {
            lakeRow(8)
            val town = addSettlement(tile(5, 5))
            town.stock[Good.FOOD.ordinal] = 10f
            town.keptFood = 9.5f
            repeat(4) { place(RAT, tile(3 + it, 7)) }
            place(RAT, tile(9, 5))
            place(RABBIT, tile(5, 5))
        }
        s.live(3, makeContext())
        val town = s.settlements.single()
        assertEquals(8.8f, town.stock[Good.FOOD.ordinal], 0.001f)
        assertEquals(8.8f, town.keptFood, 0.001f)
        s.live(300, makeContext()) { s.animals.health.fill(100f, 0, s.animals.count) }
        assertEquals(0f, town.stock[Good.FOOD.ordinal], 0.001f)
    }

    @Test
    fun `the young of animals that cannot move settle on tiles around them`() {
        val s = natureState {
            lake(0..15)
            for (t in 0 until 256) grow(WEED, t, 50)
            repeat(5) { n -> place(SHELLFISH, tile(8, 8)) { dueTick[it] = tick } }
        }
        s.live(3, makeContext())
        val tiles = (5 until s.animals.count).map { s.animals.tile[it] }
        assertEquals(30, tiles.size)
        assertTrue(tiles.toSet().size > 10)
        assertTrue(tiles.all { apart(s, it, s.tile(8, 8)) <= 4 })
    }

    @Test
    fun `a hungry animal that finds nothing looks elsewhere, and fish stay in the water`() {
        val s = natureState(32) {
            lake(0..5)
            place(DEER, tile(10, 8)) { energy[it] = 60f }
            place(LARGE_FISH, tile(10, 2)) { energy[it] = 60f }
        }
        val seen = HashSet<Int>()
        s.live(15, makeContext()) {
            seen += s.animals.tile[0]
            assertTrue(s.world.water[s.animals.tile[1]] != 0.toByte())
            assertTrue(s.world.water[s.animals.tile[0]] == 0.toByte())
        }
        assertTrue(seen.size > 2)
    }

    @Test
    fun `sites do not matter to wild animals`() {
        val s = natureState {
            lakeRow(8)
            growAll(GRASS, 60)
            build(SiteType.HUT, tile(5, 5))
            place(DEER, tile(5, 5))
        }
        s.live(30, makeContext())
        assertEquals(1, s.alive(DEER))
    }

    private companion object {
        const val TRIALS = 2000
    }
}
