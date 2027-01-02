package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A map that supplies nothing: neither soil, sand nor stone. */
internal fun barrenState(side: Int = 16, patch: SimState.() -> Unit = {}): SimState = makeState(side) {
    fill(addMaterial(hardness = 3f, fertility = 2.5f))
    patch()
}

private fun tags(vararg tags: ResourceTag) = tags.toSet()

/** Which tags a tile supplies (the table of spec 2.13). */
class SupplyTest {
    private fun SimState.supplies(tile: TileIndex): Set<ResourceTag> {
        DistanceResourceIndex().rebuild(this)
        return ResourceTag.entries.filter { supply[tile] and (1 shl it.ordinal) != 0 }.toSet()
    }

    private val t = 8 * 16 + 8

    private fun ground(hardness: Float = 3f, edge: Float = 0f, fertility: Float = 3f, poison: Float = 0f, fuel: Float = 0f) =
        barrenState { paint(addMaterial(hardness, edge, fertility, poison, fuel), t) }.supplies(t)

    @Test
    fun `the ground of the test map supplies nothing`() {
        assertEquals(tags(), barrenState().supplies(t))
    }

    @Test
    fun `fire needs fuel 1, hot fire fuel 5, both oxygen 5`() {
        assertEquals(tags(), ground(fuel = 0.9f))
        assertEquals(tags(ResourceTag.FIRE), ground(fuel = 1f))
        assertEquals(tags(ResourceTag.FIRE), ground(fuel = 4.9f))
        assertEquals(tags(ResourceTag.FIRE, ResourceTag.HOT_FIRE), ground(fuel = 5f))
        val thin = barrenState {
            paint(addMaterial(hardness = 3f, fertility = 3f, fuel = 8f), t)
            setAir { copy(oxygen = 4.9f) }
        }
        assertEquals(tags(), thin.supplies(t))
    }

    @Test
    fun `each deposit supplies its tag from richness 3, uranium from 1`() {
        val expected = mapOf(
            Deposit.COPPER to ResourceTag.COPPER,
            Deposit.TIN to ResourceTag.TIN,
            Deposit.LEAD to ResourceTag.LEAD,
            Deposit.IRON to ResourceTag.IRON,
            Deposit.PRECIOUS_METAL to ResourceTag.PRECIOUS_METAL,
            Deposit.LODESTONE to ResourceTag.LODESTONE,
            Deposit.SULFUR to ResourceTag.SULFUR,
            Deposit.SALTPETRE to ResourceTag.SALTPETRE,
            Deposit.COAL to ResourceTag.COAL,
            Deposit.OIL to ResourceTag.OIL,
            Deposit.BAUXITE to ResourceTag.BAUXITE,
            Deposit.URANIUM to ResourceTag.URANIUM,
        )
        for ((deposit, tag) in expected) {
            val least = if (deposit == Deposit.URANIUM) 1f else 3f
            fun at(richness: Float, mined: Int = 0): Boolean {
                val s = barrenState { paint(addMaterial(hardness = 3f, fertility = 3f, deposits = arrayOf(deposit to richness)), t) }
                s.world.mined[t] = mined.toByte()
                return tag in s.supplies(t)
            }
            assertTrue(at(least), "$deposit at $least")
            assertTrue(!at(least - 0.1f), "$deposit below $least")
            assertTrue(!at(10f, mined = 100), "$deposit mined out")
        }
    }

    @Test
    fun `stone, sharp stone, sand and soil follow the ground`() {
        assertEquals(tags(), ground(hardness = 4.9f))
        assertEquals(tags(ResourceTag.STONE), ground(hardness = 5f, edge = 9f))
        assertEquals(tags(ResourceTag.STONE), ground(hardness = 6f, edge = 5.9f))
        assertEquals(tags(ResourceTag.STONE, ResourceTag.SHARP_STONE), ground(hardness = 6f, edge = 6f))
        assertEquals(tags(ResourceTag.SAND), ground(hardness = 2f, fertility = 2f))
        assertEquals(tags(), ground(hardness = 2.1f, fertility = 2f))
        assertEquals(tags(), ground(hardness = 2f, fertility = 2.1f))
        assertEquals(tags(ResourceTag.SOIL), ground(fertility = 4f, poison = 5f))
        assertEquals(tags(), ground(fertility = 3.9f))
        assertEquals(tags(), ground(fertility = 4f, poison = 5.1f))
    }

    @Test
    fun `clay is soft ground of middling fertility next to water`() {
        fun clay(hardness: Float, fertility: Float, water: Int): Boolean {
            val s = barrenState {
                paint(addMaterial(hardness = hardness, fertility = fertility), t)
                flow(addBody(WaterKind.SEA, salt = 8f), t + water)
            }
            return ResourceTag.CLAY in s.supplies(t)
        }
        assertTrue(clay(2f, 3f, 1))
        assertTrue(clay(3f, 6f, 17))
        assertTrue(!clay(3f, 4f, 2))
        assertTrue(!clay(1.9f, 4f, 1))
        assertTrue(!clay(3.1f, 4f, 1))
        assertTrue(!clay(3f, 2.9f, 1))
        assertTrue(!clay(3f, 6.1f, 1))
    }

    @Test
    fun `water is fresh, salt, neither or a river`() {
        fun water(salt: Float = 0f, poison: Float = 0f, kind: WaterKind = WaterKind.LAKE, rain: Float = 5f): Set<ResourceTag> =
            barrenState {
                setAir { copy(rain = rain) }
                flow(addBody(kind, salt = salt, poison = poison, nourishment = 0f), t)
            }.supplies(t)

        assertEquals(tags(ResourceTag.WATER, ResourceTag.FRESH_WATER), water(salt = 3f, poison = 2f))
        assertEquals(tags(ResourceTag.WATER), water(salt = 3.1f))
        assertEquals(tags(ResourceTag.WATER), water(poison = 2.1f))
        assertEquals(tags(ResourceTag.WATER), water(salt = 5.9f))
        assertEquals(tags(ResourceTag.WATER, ResourceTag.SALT_WATER), water(salt = 6f))
        assertEquals(tags(ResourceTag.WATER, ResourceTag.FRESH_WATER, ResourceTag.RIVER), water(kind = WaterKind.RIVER, rain = 3f))
        assertEquals(tags(ResourceTag.WATER, ResourceTag.FRESH_WATER), water(kind = WaterKind.RIVER, rain = 2.9f))
    }

    @Test
    fun `a well gives fresh water while the ground is moist`() {
        val s = barrenState { build(SiteType.WELL, t) }
        s.world.moisture[t] = 9
        assertEquals(tags(), s.supplies(t))
        s.world.moisture[t] = 10
        assertEquals(tags(ResourceTag.FRESH_WATER), s.supplies(t))
    }

    @Test
    fun `fish water has food, little acid and fish in the body`() {
        fun fishy(nourishment: Float = 3f, acid: Float = 3f, habitat: Habitat = Habitat.WATER, inBody: Boolean = true): Boolean {
            val s = barrenState {
                val lake = addBody(WaterKind.LAKE, acid = acid, nourishment = nourishment)
                flow(lake, t, t + 1)
                flow(addBody(WaterKind.LAKE), 0)
                addAnimal(addAnimalSpecies(habitat = habitat), if (inBody) t + 1 else 0)
            }
            return ResourceTag.FISH_WATER in s.supplies(t)
        }
        assertTrue(fishy())
        assertTrue(!fishy(nourishment = 2.9f))
        assertTrue(!fishy(acid = 3.1f))
        assertTrue(!fishy(habitat = Habitat.LAND))
        assertTrue(!fishy(inBody = false))
    }

    @Test
    fun `plants supply wood, fibre, food and sap from 20 of biomass`() {
        fun plant(woody: Float = 0f, fibre: Float = 0f, edible: Float = 0f, sap: Float = 0f, biomass: Int = 20): Set<ResourceTag> {
            val s = barrenState()
            s.addPlant()
            val kind = s.addPlant(woody, fibre, edible, sap, id = 23)
            s.grow(kind, t, biomass)
            return s.supplies(t) - ResourceTag.FIRE - ResourceTag.HOT_FIRE
        }
        assertEquals(tags(ResourceTag.WOOD), plant(woody = 5f))
        assertEquals(tags(), plant(woody = 4.9f))
        assertEquals(tags(ResourceTag.FIBRE), plant(fibre = 5f))
        assertEquals(tags(), plant(fibre = 4.9f))
        assertEquals(tags(ResourceTag.EDIBLE), plant(edible = 3f))
        assertEquals(tags(), plant(edible = 2.9f))
        assertEquals(tags(ResourceTag.SAP), plant(sap = 5f))
        assertEquals(tags(), plant(sap = 4.9f))
        assertEquals(tags(), plant(woody = 9f, fibre = 9f, edible = 9f, sap = 9f, biomass = 19))
    }

    @Test
    fun `a land animal is within reach in its whole block`() {
        fun beasts(size: Float = 3f, temper: Float = 5f, habitat: Habitat = Habitat.LAND, health: Float = 100f): Set<ResourceTag> {
            val s = barrenState { addAnimal(addAnimalSpecies(size, temper, habitat), tile(9, 9), health) }
            val found = s.supplies(s.tile(8, 8))
            assertEquals(found, s.supplies(s.tile(15, 15)))
            assertEquals(tags(), s.supplies(s.tile(7, 8)))
            return found
        }
        assertEquals(tags(ResourceTag.ANIMAL), beasts(size = 4.9f, temper = 3.1f))
        assertEquals(tags(ResourceTag.ANIMAL, ResourceTag.BIG_ANIMAL), beasts(size = 5f))
        assertEquals(tags(ResourceTag.ANIMAL, ResourceTag.TAME_ANIMAL), beasts(temper = 3f))
        assertEquals(tags(), beasts(size = 8f, temper = 1f, habitat = Habitat.WATER))
        assertEquals(tags(), beasts(health = 0f))
    }

    @Test
    fun `a power works supplies power while it has run lately`() {
        val s = barrenState { build(SiteType.POWER_WORKS, t) }
        assertEquals(tags(), s.supplies(t))
        s.world.powered[t] = 1
        assertEquals(tags(ResourceTag.POWER), s.supplies(t))
        s.world.siteType[t] = SiteType.WORKSHOP.ordinal.toByte()
        assertEquals(tags(), s.supplies(t))
    }

    @Test
    fun `a store supplies what it holds on the home tile, from 1 unit`() {
        fun store(good: Good, amount: Float = 1f, oxygen: Float = 7f): Set<ResourceTag> {
            val s = barrenState { setAir { copy(oxygen = oxygen) } }
            val town = s.addSettlement(t)
            town.stock[good.ordinal] = amount
            assertEquals(tags(), s.supplies(t + 1))
            return s.supplies(t)
        }
        assertEquals(tags(ResourceTag.WOOD, ResourceTag.FIRE), store(Good.WOOD))
        assertEquals(tags(ResourceTag.WOOD), store(Good.WOOD, oxygen = 4.9f))
        assertEquals(tags(), store(Good.WOOD, amount = 0.9f))
        assertEquals(tags(ResourceTag.COAL, ResourceTag.FIRE, ResourceTag.HOT_FIRE), store(Good.COAL))
        assertEquals(tags(ResourceTag.OIL, ResourceTag.FIRE, ResourceTag.HOT_FIRE), store(Good.OIL))
        assertEquals(tags(ResourceTag.OIL), store(Good.OIL, oxygen = 4.9f))
        val asTag = listOf(
            Good.FIBRE, Good.STONE, Good.CLAY, Good.SAND, Good.COPPER, Good.TIN, Good.LEAD, Good.IRON, Good.PRECIOUS_METAL,
            Good.LODESTONE, Good.SULFUR, Good.SALTPETRE, Good.BAUXITE, Good.URANIUM,
        )
        for (good in asTag) assertEquals(tags(ResourceTag.valueOf(good.name)), store(good), good.name)
        for (good in listOf(Good.FOOD, Good.WATER, Good.HIDE, Good.TOOLS, Good.MEDICINE)) {
            assertEquals(tags(), store(good, amount = 100f), good.name)
        }
    }

    @Test
    fun `the ground under water is out of reach`() {
        val s = barrenState {
            paint(addMaterial(9f, 9f, 9f, 0f, 9f, Deposit.IRON to 9f), t)
            flow(addBody(WaterKind.SEA, salt = 8f, nourishment = 0f), t)
        }
        assertEquals(tags(ResourceTag.WATER, ResourceTag.SALT_WATER), s.supplies(t))
    }
}
