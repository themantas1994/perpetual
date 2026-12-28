package game.perpetual.core.world

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.defaultAir
import game.perpetual.core.fixtures.makeState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val EPSILON = 0.001f

/** The formulas of spec 2.2 to 2.9, with the values of the spec. */
class WorldRulesTest {
    @Test
    fun `breathing needs oxygen 3`() {
        assertFalse(canBreathe(defaultAir.copy(oxygen = 2.9f)))
        assertTrue(canBreathe(defaultAir.copy(oxygen = 3f)))
    }

    @Test
    fun `burning needs oxygen 5, fuel 1, dry land and no fire or flood in the way`() {
        val s = makeState()
        s.fill(s.addMaterial(fuel = 1f))
        s.setAir { copy(oxygen = 4.9f) }
        assertFalse(canBurn(s, 0))
        s.setAir { copy(oxygen = 5f) }
        assertTrue(canBurn(s, 0))
        s.world.floodDays[0] = 1
        assertFalse(canBurn(s, 0))
        s.world.floodDays[0] = 0
        s.flow(s.addBody(), 0)
        assertFalse(canBurn(s, 0))
        s.paint(s.addMaterial(fuel = 0.9f), 1)
        assertFalse(canBurn(s, 1))
    }

    @Test
    fun `fuel is the best of material, half the coal or oil, and a tenth of the wood`() {
        val s = makeState()
        assertEquals(0f, fuelAt(s, 0))
        s.paint(s.addMaterial(fuel = 6f, deposits = arrayOf(Deposit.COAL to 8f)), 0)
        assertEquals(6f, fuelAt(s, 0), EPSILON)
        s.paint(s.addMaterial(deposits = arrayOf(Deposit.COAL to 8f)), 1)
        assertEquals(4f, fuelAt(s, 1), EPSILON)
        s.world.mined[1] = 50
        assertEquals(2f, fuelAt(s, 1), EPSILON)
        s.paint(s.addMaterial(deposits = arrayOf(Deposit.OIL to 6f)), 2)
        assertEquals(3f, fuelAt(s, 2), EPSILON)

        val oak = s.addPlant(woody = 9f)
        val pine = s.addPlant(woody = 9f)
        s.grow(oak, 3, 40)
        s.grow(pine, 3, 40)
        assertEquals(7.2f, fuelAt(s, 3), EPSILON)
        s.grow(oak, 3, 100)
        s.grow(pine, 3, 100)
        assertEquals(10f, fuelAt(s, 3), EPSILON)

        s.flow(s.addBody(), 0)
        assertEquals(0f, fuelAt(s, 0))
    }

    @Test
    fun `poison adds the ground, the taint, uranium and lead, up to 10`() {
        val s = makeState()
        s.paint(s.addMaterial(poison = 2f, deposits = arrayOf(Deposit.URANIUM to 5f, Deposit.LEAD to 7f)), 0)
        s.world.taint[0] = 30
        assertEquals(2f + 3f + 1.5f + 1.4f, poisonAt(s, 0), EPSILON)
        s.world.mined[0] = 100
        assertEquals(5f, poisonAt(s, 0), EPSILON)
        s.world.taint[0] = 100
        assertEquals(10f, poisonAt(s, 0), EPSILON)
    }

    @Test
    fun `growth is fertility times poison, air, wetness, carbon dioxide and tiredness`() {
        val s = makeState()
        s.world.moisture.fill(50)
        assertEquals(0.7f, growthFactor(s, 0), EPSILON)
        s.world.moisture[0] = 25
        assertEquals(0.35f, growthFactor(s, 0), EPSILON)
        s.world.moisture[0] = 90
        s.world.fatigue[0] = 50
        assertEquals(0.7f * 0.65f, growthFactor(s, 0), EPSILON)
        s.world.fatigue[0] = 0
        s.world.taint[0] = 20
        assertEquals(0.7f * 0.8f, growthFactor(s, 0), EPSILON)
        s.world.taint[0] = 100
        assertEquals(0f, growthFactor(s, 0))
        s.world.taint[0] = 0
        s.setAir { copy(poison = 5f) }
        assertEquals(0.35f, growthFactor(s, 0), EPSILON)
        s.setAir { copy(poison = 0f, carbonDioxide = 0.4f) }
        assertEquals(0f, growthFactor(s, 0))
        s.setAir { copy(carbonDioxide = 0.5f) }
        assertEquals(0.7f * 0.475f, growthFactor(s, 0), EPSILON)
        s.setAir { copy(carbonDioxide = 10f) }
        assertEquals(0.7f * 1.6f, growthFactor(s, 0), EPSILON)
    }

    @Test
    fun `water plants grow on nourishment and need no rain`() {
        val s = makeState()
        s.flow(s.addBody(nourishment = 5f), 0)
        assertEquals(0.5f, growthFactor(s, 0), EPSILON)
    }

    @Test
    fun `salt water halves growth on the land beside it`() {
        val s = makeState()
        s.world.moisture.fill(50)
        val sea = s.addBody(WaterKind.SEA, salt = 5.9f)
        s.flow(sea, s.tile(5, 5))
        assertEquals(0.7f, growthFactor(s, s.tile(6, 6)), EPSILON)
        sea.salt = 6f
        assertEquals(0.35f, growthFactor(s, s.tile(6, 6)), EPSILON)
        assertEquals(0.35f, growthFactor(s, s.tile(4, 5)), EPSILON)
        assertEquals(0.7f, growthFactor(s, s.tile(7, 5)), EPSILON)
        assertEquals(0.5f, growthFactor(s, s.tile(5, 5)), EPSILON, "the sea's own plants")
    }

    @Test
    fun `warmth is highest in the middle and follows carbon dioxide and the season`() {
        val s = makeState()
        s.setAir { copy(warmth = 5f) }
        s.tick = 80
        assertEquals(4f, effectiveWarmth(s, s.tile(3, 0)), EPSILON)
        assertEquals(5f, effectiveWarmth(s, s.tile(3, 4)), EPSILON)
        assertEquals(6f, effectiveWarmth(s, s.tile(3, 8)), EPSILON)
        s.setAir { copy(carbonDioxide = 9f) }
        assertEquals(6.2f, effectiveWarmth(s, s.tile(3, 4)), EPSILON)
        s.setAir { copy(carbonDioxide = 4f) }

        s.tick = 2 * 365 + 171 // a quarter of a year after day 80
        assertEquals(6.5f, effectiveWarmth(s, s.tile(3, 4)), 0.01f, "summer in the north")
        assertEquals(3.5f, effectiveWarmth(s, s.tile(3, 12)), 0.01f, "winter in the south")

        s.setAir { copy(warmth = 10f) }
        assertEquals(10f, effectiveWarmth(s, s.tile(3, 4)))
        s.setAir { copy(warmth = 0f) }
        assertEquals(0f, effectiveWarmth(s, s.tile(3, 12)))
    }

    @Test
    fun `water harms by poison, acid above 3 and salt above 3`() {
        fun body(salt: Float, poison: Float, acid: Float) = WaterBody(1, "Pond", WaterKind.LAKE, salt, poison, acid, 5f)
        assertEquals(0f, waterHarm(body(salt = 3f, poison = 0f, acid = 3f)))
        assertEquals(0.7f, waterHarm(body(salt = 8f, poison = 5f, acid = 5f)), EPSILON)
        assertEquals(1f, waterHarm(body(salt = 10f, poison = 10f, acid = 10f)))
    }

    @Test
    fun `lighting a tile burns it for one day and half its fuel, and says who lit it`() {
        val s = makeState()
        assertFalse(ignite(s, 0, byPerson = true))
        assertEquals(0, s.world.fireDays[0].toInt())

        s.paint(s.addMaterial(fuel = 6f), 0, 1)
        assertTrue(ignite(s, 0, byPerson = true))
        assertEquals(4, s.world.fireDays[0].toInt())
        assertEquals(1, s.world.litByPerson[0].toInt())
        assertTrue(ignite(s, 1, byPerson = false))
        assertEquals(0, s.world.litByPerson[1].toInt())

        s.paint(s.addMaterial(fuel = 10f), 2)
        s.paint(s.addMaterial(fuel = 1f), 3)
        assertTrue(ignite(s, 2, byPerson = false))
        assertTrue(ignite(s, 3, byPerson = false))
        assertEquals(6, s.world.fireDays[2].toInt())
        assertEquals(1, s.world.fireDays[3].toInt())
    }

    @Test
    fun `lighting a tile that burns already changes nothing`() {
        val s = makeState()
        s.fill(s.addMaterial(fuel = 6f))
        ignite(s, 0, byPerson = false)
        s.world.fireDays[0] = 2
        assertFalse(ignite(s, 0, byPerson = true))
        assertEquals(2, s.world.fireDays[0].toInt())
        assertEquals(0, s.world.litByPerson[0].toInt())
    }
}
