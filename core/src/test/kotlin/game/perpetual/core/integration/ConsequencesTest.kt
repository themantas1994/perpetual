package game.perpetual.core.integration

import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.engine.Simulation
import game.perpetual.core.engine.newSimulation
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.nature.alive
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.canBurn
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.fill
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.fuelAt
import game.perpetual.core.world.ignite
import game.perpetual.core.world.paint
import game.perpetual.core.world.poisonAt
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * T-CON (spec 12.3) for land, water and air as far as it shows without people: two copies of a small world that differ in one
 * property, run by the real simulation. What needs people waits for them: that digging takes longer, that a deposit opens its
 * knowledge, that records wear and that poisoned air makes lungs ill (C1).
 */
class ConsequencesTest {
    /** A world and its simulation, with the default species and no life but what the test puts there. */
    private class Small(val s: SimState) {
        val simulation: Simulation = newSimulation(s, strict = true)
        private val all = IntArray(s.world.tiles) { it }
        val health get() = (0 until s.animals.count).map { s.animals.health[it] }.average()

        fun plant(vararg species: Int, biomass: Int = 30) = species.forEach { ok(Command.SetPlants(all, it, biomass)) }

        fun place(species: Int, tile: TileIndex, count: Int = 20) = ok(Command.SpawnAnimals(species, tile, count))

        fun days(n: Int, each: () -> Unit = {}) = repeat(n) {
            simulation.step()
            each()
        }

        fun biomass(species: Int) = (0 until s.world.tiles).sumOf { s.plants[it * 24 + species].toInt() }

        fun supplies(tag: ResourceTag, tile: TileIndex) = simulation.context.resources.distance(tag, tile) == 0

        private fun ok(command: Command) = assertEquals(CommandResult.Ok::class, simulation.apply(command)::class)
    }

    /** Loam without water, or with [material] everywhere. */
    private fun small(patch: SimState.() -> Unit = {}) = Small(
        makeState(SIDE) {
            world.moisture.fill(60)
            patch()
        },
    )

    private fun ground(hardness: Float = 2f, edge: Float = 0f, fertility: Float = 7f, poison: Float = 0f, fuel: Float = 0f) =
        small { fill(addMaterial(hardness, edge, fertility, poison, fuel)) }

    private fun lake(kind: WaterKind = WaterKind.LAKE, salt: Float = 0f, poison: Float = 0f, acid: Float = 1f, nourishment: Float = 6f) =
        small { for (y in 14..19) flowRow(body(kind, salt, poison, acid, nourishment), y) }

    private fun SimState.body(kind: WaterKind, salt: Float, poison: Float, acid: Float, nourishment: Float) =
        world.bodies.firstOrNull() ?: addBody(kind, salt, poison, acid, nourishment)

    // ---- Land

    @Test
    fun `hardness and edge - hard ground is stone, and sharp stone where it also breaks sharp`() {
        fun tags(w: Small) = listOf(ResourceTag.STONE, ResourceTag.SHARP_STONE).filter { w.supplies(it, MIDDLE) }
        assertEquals(emptyList<ResourceTag>(), tags(ground(hardness = 4f, edge = 7f)))
        assertEquals(listOf(ResourceTag.STONE), tags(ground(hardness = 7f, edge = 3f)))
        assertEquals(listOf(ResourceTag.STONE, ResourceTag.SHARP_STONE), tags(ground(hardness = 7f, edge = 7f)))
    }

    @Test
    fun `fertility - more of it gives more plants`() {
        fun grass(fertility: Float) = ground(fertility = fertility).run {
            plant(GRASS)
            days(365)
            biomass(GRASS)
        }
        assertTrue(grass(9f) > 1.5 * grass(4f))
    }

    @Test
    fun `land poison - fewer plants and weaker animals`() {
        fun after(poison: Float) = ground(poison = poison).run {
            plant(GRASS)
            place(RABBIT, MIDDLE)
            days(6)
            val health = health
            days(360)
            health to biomass(GRASS)
        }
        val (well, much) = after(0f)
        val (ill, little) = after(5f)
        assertTrue(ill < well, "$ill and $well")
        assertTrue(little < much, "$little and $much")
    }

    @Test
    fun `fuel - a fire burns longer`() {
        fun burns(fuel: Float): Int = small { paint(addMaterial(fuel = fuel), MIDDLE) }.run {
            assertTrue(ignite(s, MIDDLE, byPerson = false))
            var burning = 0
            days(30) { if (s.world.fireDays[MIDDLE] > 0) burning++ }
            burning
        }
        assertTrue(burns(9f) > burns(3f))
    }

    @Test
    fun `each of the 12 deposits - its tag appears, coal and oil burn, lead and uranium poison`() {
        for (deposit in Deposit.entries) {
            fun with(richness: Float) = small { paint(addMaterial(hardness = 4f, deposits = arrayOf(deposit to richness)), MIDDLE) }
            val none = with(0f)
            val rich = with(8f)
            val tag = ResourceTag.valueOf(deposit.name)
            assertFalse(none.supplies(tag, MIDDLE), deposit.name)
            assertTrue(rich.supplies(tag, MIDDLE), deposit.name)
            val fuel = deposit == Deposit.COAL || deposit == Deposit.OIL
            assertEquals(fuel, fuelAt(rich.s, MIDDLE) > fuelAt(none.s, MIDDLE), deposit.name)
            val poison = deposit == Deposit.LEAD || deposit == Deposit.URANIUM
            assertEquals(poison, poisonAt(rich.s, MIDDLE) > poisonAt(none.s, MIDDLE), deposit.name)
        }
    }

    // ---- Water

    @Test
    fun `water salt - it cannot be drunk, and animals beside it die of thirst`() {
        fun deer(salt: Float) = lake(salt = salt).run {
            plant(GRASS, biomass = 60)
            place(DEER, tile(16, 10))
            days(30)
            s.alive(DEER) to supplies(ResourceTag.FRESH_WATER, tile(16, 16))
        }
        assertEquals(20 to true, deer(0f))
        assertEquals(0 to false, deer(8f))
    }

    @Test
    fun `water poison - whoever drinks it sickens`() {
        fun health(poison: Float) = lake(poison = poison).run {
            plant(GRASS, biomass = 60)
            place(DEER, tile(16, 10))
            days(9)
            health
        }
        assertEquals(100.0, health(0f), 0.01)
        assertTrue(health(3f) < 95)
    }

    @Test
    fun `water acid - fish die`() {
        fun fish(acid: Float) = lake(acid = acid).run {
            plant(WEED, biomass = 60)
            place(SMALL_FISH, tile(16, 16))
            days(60)
            s.alive(SMALL_FISH)
        }
        assertTrue(fish(1f) > 0)
        assertEquals(0, fish(8f))
    }

    @Test
    fun `water nourishment - more weed and more fish`() {
        fun life(nourishment: Float) = lake(nourishment = nourishment).run {
            plant(WEED)
            place(SMALL_FISH, tile(16, 16))
            days(2 * 365)
            s.alive(SMALL_FISH) to biomass(WEED)
        }
        val (few, little) = life(3f)
        val (many, much) = life(10f)
        assertTrue(many > few, "$few and $many fish")
        assertTrue(much + many > little + few, "$little and $much weed")
    }

    @Test
    fun `water kind - a river floods and supplies its tag, the sea does neither`() {
        fun floods(kind: WaterKind) = lake(kind).run {
            s.setAir { copy(rain = 9f) }
            var floods = 0
            days(365) { floods += s.world.floodDays.count { it > 0 } }
            (floods > 0) to supplies(ResourceTag.RIVER, tile(16, 16))
        }
        assertEquals(true to true, floods(WaterKind.RIVER))
        assertEquals(false to false, floods(WaterKind.SEA))
    }

    // ---- Air

    private fun under(oxygen: Float = 7f, carbon: Float = 4f, poison: Float = 0f, warmth: Float = 6.5f, rain: Float = 5f) = small {
        setAir { copy(oxygen = oxygen, carbonDioxide = carbon, poison = poison, warmth = warmth, rain = rain) }
        fill(addMaterial(fuel = 5f))
        flowRow(addBody(WaterKind.RIVER), 16)
    }

    private fun Small.tile(x: Int, y: Int) = s.tile(x, y)

    @Test
    fun `oxygen - fire becomes possible`() {
        assertFalse(under(oxygen = 4f).let { canBurn(it.s, MIDDLE) || ignite(it.s, MIDDLE, byPerson = false) })
        assertTrue(under(oxygen = 6f).let { canBurn(it.s, MIDDLE) && ignite(it.s, MIDDLE, byPerson = false) })
    }

    @Test
    fun `carbon dioxide - more growth and more warmth`() {
        fun after(carbon: Float) = under(carbon = carbon, oxygen = 4f).run {
            plant(GRASS)
            days(365)
            biomass(GRASS) to effectiveWarmth(s, MIDDLE)
        }
        val (little, cool) = after(2f)
        val (much, warm) = after(6f)
        assertTrue(much > little, "$little and $much")
        assertTrue(warm > cool, "$cool and $warm")
    }

    @Test
    fun `air poison - less growth and weaker animals`() {
        fun after(poison: Float) = under(poison = poison, oxygen = 4f).run {
            plant(GRASS)
            place(RABBIT, MIDDLE)
            days(6)
            health to biomass(GRASS)
        }
        val (well, much) = after(0f)
        val (ill, little) = after(6f)
        assertTrue(ill < well, "$ill and $well")
        assertTrue(little < much, "$little and $much")
    }

    @Test
    fun `warmth - other species survive`() {
        fun trees(warmth: Float) = under(warmth = warmth, oxygen = 4f).run {
            plant(CONIFER, PALM)
            days(10 * 365)
            listOf(CONIFER, PALM).filter { biomass(it) > 0 }
        }
        assertEquals(listOf(CONIFER), trees(3.5f))
        assertEquals(listOf(PALM), trees(9.5f))
    }

    @Test
    fun `rain - wetter ground, storms and floods`() {
        fun year(rain: Float) = under(rain = rain, oxygen = 4f).run {
            var floods = 0
            var wind = 0
            days(365) {
                floods += s.world.floodDays.count { it > 0 }
                if (s.world.windy) wind++
            }
            Triple(s.world.moisture.sumOf { it.toInt() }, wind, floods)
        }
        val dry = year(1f)
        val wet = year(9f)
        assertTrue(wet.first > dry.first && wet.second > dry.second, "$dry and $wet")
        assertEquals(0, dry.third)
        assertTrue(wet.third > 0)
    }

    private companion object {
        const val SIDE = 32
        const val MIDDLE: TileIndex = 10 * SIDE + 16
        const val GRASS = 0
        const val CONIFER = 6
        const val PALM = 7
        const val WEED = 12
        const val DEER = 0
        const val RABBIT = 5
        const val SMALL_FISH = 11
    }
}
