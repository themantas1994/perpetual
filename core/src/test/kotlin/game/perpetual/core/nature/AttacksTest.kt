package game.perpetual.core.nature

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A person of 20 with average strength, so a power of 0.5. */
internal fun SimState.addPerson(tile: TileIndex, patch: Humans.(slot: Int) -> Unit = {}): Int = makeHuman { slot ->
    this.tile[slot] = tile
    patch(slot)
}

class AttacksTest {
    private val noArms = { _: SimState, _: Int, _: game.perpetual.core.contracts.Mode, _: game.perpetual.core.contracts.SimContext -> 0f }

    /** A hungry great cat at 10, 10 with nobody else about, and 16 rows of dry land south of a lake. */
    private fun wild(species: Int = CAT, patch: SimState.() -> Unit = {}) = natureState(32, armedTree) {
        lakeRow(4)
        place(species, tile(10, 10)) { energy[it] = 25f }
        patch()
    }

    private fun SimState.rest() {
        humans.health.fill(100f, 0, humans.count)
        humans.wound.fill(0f, 0, humans.count)
        animals.health[0] = 100f
        animals.energy[0] = 25f
    }

    /** The share of [trials] attacks that hit someone. */
    private fun SimState.hits(ctx: FakeContext = makeContext(), trials: Int = 20_000, arms: Float = 0f): Double {
        val attacks = Attacks { _, _, _, _ -> arms }
        var hits = 0
        repeat(trials) {
            rest()
            assertTrue(attacks.attack(this, ctx, ctx.rng(Stream.NATURE), 0))
            if ((0 until humans.count).any { humans.health[it] < 100f }) hits++
        }
        return hits / trials.toDouble()
    }

    /** How many updates of the animal in slot 0 end in an attack. */
    private fun SimState.attacks(updates: Int, energy: Float = 25f, corpses: Int = 0): Int {
        val system = NatureSystem(noArms)
        val ctx = makeContext()
        val start = animals.tile.copyOf(animals.count)
        val from = tick
        var count = 0
        repeat(updates) {
            rest()
            animals.energy.fill(energy, 0, animals.count)
            animals.health.fill(100f, 0, animals.count)
            while (animals.count < start.size) place(CATTLE, start[animals.count])
            world.carrion.fill(corpses.toByte())
            start.copyInto(animals.tile)
            tick = from
            live(3, ctx, system)
            if (animals.health[0] < 100f || (0 until humans.count).any { humans.health[it] < 100f }) count++
        }
        return count
    }

    private val cat = 0.6 * (0.5 + 0.9)

    @Test
    fun `T-NAT-4 the chance to hit follows the powers of both sides`() {
        fun one(patch: SimState.() -> Unit = {}) = wild {
            addPerson(tile(11, 10)) { traits[it * 8] = 1f }
            patch()
        }
        assertEquals(cat / (cat + 1), one().hits(), 0.012)
        // Two others at a power of 0.5 add half of it
        val two: SimState.() -> Unit = { repeat(2) { addPerson(tile(12, 12)) } }
        assertEquals(cat / (cat + 1.5), one(two).hits(), 0.012)
        // Not those farther than 2 tiles, or under 12
        val far: SimState.() -> Unit = {
            addPerson(tile(14, 10))
            addPerson(tile(12, 10)) { bornTick[it] = tick - 11 * 365 }
            addPerson(tile(12, 10)) { awayUntil[it] = tick + 9 }
        }
        assertEquals(cat / (cat + 1), one(far).hits(), 0.012)
        // Ten of them count as 4
        val ten: SimState.() -> Unit = { repeat(10) { addPerson(tile(12, 12)) } }
        assertEquals(cat / (cat + 3), one(ten).hits(), 0.012)
        // A weak victim: no more than 0.6
        assertEquals(0.6, wild { addPerson(tile(11, 10)) { traits[it * 8] = 0.1f } }.hits(), 0.012)
    }

    @Test
    fun `power follows age, and a Perpetual stays 30`() {
        fun at(years: Int, soul: Int = -1) = wild {
            addPerson(tile(11, 10)) {
                traits[it * 8] = 1f
                bornTick[it] = tick - years * 365
                this.soul[it] = soul
            }
        }.hits()
        assertEquals(cat / (cat + 15 / 18.0), at(15), 0.012)
        assertEquals(cat / (cat + 1), at(40), 0.012)
        assertEquals(cat / (cat + 0.75), at(65), 0.012)
        assertEquals(0.6, at(110), 0.012)
        assertEquals(cat / (cat + 1), at(110, soul = 7), 0.012)
    }

    @Test
    fun `arms raise the power of those who know them`() {
        fun armed(knows: Boolean) = wild {
            addPerson(tile(11, 10)) {
                traits[it * 8] = 1f
                if (knows) known[it * 6] = 1L
            }
        }.hits(arms = 2f)
        assertEquals(cat / (cat + 3), armed(true), 0.012)
        assertEquals(cat / (cat + 1), armed(false), 0.012)
    }

    @Test
    fun `T-NAT-4 guarding and walls give fewer hits near home`() {
        fun town(home: Int = 14, guard: Float = 0f, wall: Int = 0, wallAt: Int = 17) = wild {
            val town = addSettlement(tile(home, 10))
            town.aid[Aid.GUARD.ordinal] = guard
            world.siteType[tile(wallAt, 10)] = SiteType.WALL.ordinal.toByte()
            world.siteLevel[tile(wallAt, 10)] = wall.toByte()
            addPerson(tile(11, 10)) {
                traits[it * 8] = 1f
                settlement[it] = town.id
            }
        }.hits()
        val open = cat / (cat + 1)
        assertEquals(open, town(), 0.012)
        assertEquals(open / 1.6, town(guard = 2f), 0.012)
        assertEquals(open / 2.5, town(guard = 2f, wall = 5), 0.012)
        assertEquals(open / 2.5, town(guard = 5f, wall = 2), 0.012)
        assertEquals(open, town(guard = 5f, wall = 5, home = 17), 0.012)
        assertEquals(open, town(wall = 5, wallAt = 20), 0.012)
    }

    @Test
    fun `T-NAT-4 one hit costs 48 health at most here and never kills someone above 60`() {
        val s = wild { addPerson(tile(11, 10)) { traits[it * 8] = 0.1f } }
        val ctx = makeContext(state = s)
        val attacks = Attacks(noArms)
        val rng = ctx.rng(Stream.NATURE)
        while (s.humans.health[0] == 100f) {
            s.animals.health[0] = 100f
            s.animals.energy[0] = 25f
            attacks.attack(s, ctx, rng, 0)
        }
        assertEquals(52f, s.humans.health[0])
        assertEquals(48f, s.humans.wound[0])
        assertEquals(48f, s.humans.harm[DeathCause.ACCIDENT.ordinal])
        assertEquals(-1, s.humans.purpose[0].toInt())
        assertEquals(45f, s.animals.energy[0])
        val event = s.events.single()
        assertEquals(EventKind.INJURY, event.kind)
        assertEquals(s.humans.id[0], event.actor)
        assertEquals(-1, event.other)
        assertEquals(s.tile(11, 10), event.tile)
        assertEquals("ACCIDENT", event.tag)
        assertEquals(s.humans.name[0], event.actorName)
        assertEquals(s.animalSpecies[CAT].name, event.otherName)
        assertFalse(event.keep)

        // The greatest there can be: size 10, and a wound that is there already
        s.animalSpecies[CAT].size = 10f
        s.humans.wound[0] = 70f
        s.humans.health[0] = 61f
        while (s.humans.health[0] == 61f) {
            s.animals.health[0] = 100f
            attacks.attack(s, ctx, rng, 0)
        }
        assertEquals(1f, s.humans.health[0])
        assertEquals(100f, s.humans.wound[0])
    }

    @Test
    fun `a miss drives the animal off, hurt by the defence`() {
        fun loss(people: Int): Float {
            val s = wild { repeat(people) { n -> addPerson(tile(11, 10)) { traits[n * 8] = 1f } } }
            val ctx = makeContext(state = s)
            while (true) {
                s.rest()
                s.events.clear()
                Attacks(noArms).attack(s, ctx, ctx.rng(Stream.NATURE), 0)
                if (s.events.isEmpty()) return 100f - s.animals.health[0]
            }
        }
        assertEquals(10f, loss(1), 0.01f)
        assertEquals(30f, loss(9), 0.01f)
    }

    @Test
    fun `T-NAT-4 the nearest person is chosen, the lowest id if equal`() {
        val s = wild {
            addPerson(tile(17, 10))
            addPerson(tile(12, 10))
            addPerson(tile(8, 10))
            addPerson(tile(10, 14))
        }
        s.humans.remove(0) // the last one comes first now
        val ctx = makeContext(state = s)
        while (s.events.isEmpty()) {
            s.rest()
            assertTrue(Attacks(noArms).attack(s, ctx, ctx.rng(Stream.NATURE), 0))
        }
        assertEquals("Person 3", s.events.single().actorName)
    }

    @Test
    fun `T-NAT-4 some are never chosen`() {
        fun chosen(patch: SimState.() -> Unit): Boolean {
            val s = wild(patch = patch)
            val ctx = makeContext()
            return Attacks(noArms).attack(s, ctx, ctx.rng(Stream.NATURE), 0)
        }
        assertTrue(chosen { addPerson(tile(17, 10)) })
        assertFalse(chosen { addPerson(tile(18, 10)) })
        assertFalse(chosen { addPerson(tile(11, 10)) { bornTick[it] = tick - 700 } })
        assertTrue(chosen { addPerson(tile(11, 10)) { bornTick[it] = tick - 730 } })
        assertFalse(chosen { addPerson(tile(11, 10)) { awayUntil[it] = tick + 1 } })
        assertFalse(chosen { addPerson(tile(11, 4)) })
        val atHome: SimState.() -> Unit = {
            addPerson(tile(11, 10)) { home[it] = tile(11, 10) }
            world.siteType[tile(11, 10)] = SiteType.HUT.ordinal.toByte()
        }
        assertFalse(chosen(atHome))
        assertTrue(
            chosen {
                atHome()
                world.siteType[tile(11, 10)] = 0
            },
            "a home that is gone protects nobody",
        )
        assertTrue(
            chosen {
                atHome()
                humans.home[0] = tile(12, 10)
            },
            "a home of someone else does not either",
        )
    }

    @Test
    fun `T-NAT-4 only a hungry wild hunter without prey attacks`() {
        fun world(species: Int = CAT, patch: SimState.() -> Unit = {}) = wild(species) {
            addPerson(tile(13, 10)) { traits[it * 8] = 1f }
            patch()
        }
        // 0.01 x 9/5 in each update of three days
        assertEquals(0.018, world().attacks(12_000) / 12_000.0, 0.004)
        assertTrue(world(WOLF).attacks(6000) > 10)
        assertTrue(world(BEAR).attacks(6000) > 10)

        assertEquals(0, world().attacks(6000, energy = 90f), "well fed")
        assertEquals(0, world().attacks(6000, energy = 40f + 13.2f), "not hungry enough")
        val tame: SimState.() -> Unit = { animals.owner[0] = addSettlement(tile(10, 12)).id }
        assertEquals(0, world(patch = tame).attacks(6000), "tame")
        assertEquals(0, world { place(CATTLE, tile(16, 10)) }.attacks(3000), "prey in range")
        assertEquals(0, world(BEAR) { growAll(BERRY, 100) }.attacks(2000), "berries in range")
        assertEquals(0, world().attacks(6000, corpses = 10), "a corpse in range")
        assertEquals(0, world(DEER).attacks(6000), "eats no animals")
        assertEquals(0, world { animalSpecies[CAT].size = 3.9f }.attacks(6000), "small")
        val home: SimState.() -> Unit = {
            humans.home[0] = humans.tile[0]
            world.siteType[humans.tile[0]] = SiteType.HOUSE.ordinal.toByte()
        }
        assertEquals(0, world(patch = home).attacks(6000), "at home")
    }

    @Test
    fun `T-NAT-4 the same seed gives the same attacks`() {
        fun run(seed: Long): Pair<Long, List<Int>> {
            val s = wild {
                repeat(16) { addPerson(tile(4 + it % 4 * 7, 6 + it / 4 * 6)) }
                repeat(5) { place(WOLF, tile(12 + it, 12)) }
                animalSpecies.forEach { it.lifespanDays = 100_000 }
                animals.temper.fill(10f, 0, animals.count)
            }
            val ctx = makeContext(seed, s)
            s.live(3000, ctx, NatureSystem(noArms)) {
                s.animals.energy.fill(30f, 0, s.animals.count)
                s.animals.health.fill(100f, 0, s.animals.count)
                s.humans.health.fill(100f, 0, s.humans.count)
            }
            return stateHash(s) to s.events.filter { it.kind == EventKind.INJURY }.map { it.tick }
        }
        val first = run(1)
        assertTrue(first.second.isNotEmpty())
        assertEquals(first, run(1))
        assertNotEquals(first.second, run(2).second)
    }
}
