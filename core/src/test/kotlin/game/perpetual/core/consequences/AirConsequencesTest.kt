package game.perpetual.core.consequences

import game.perpetual.core.consequences.SmallWorld.Companion.CONIFER
import game.perpetual.core.consequences.SmallWorld.Companion.GRASS
import game.perpetual.core.consequences.SmallWorld.Companion.PALM
import game.perpetual.core.consequences.SmallWorld.Companion.SIDE
import game.perpetual.core.consequences.SmallWorld.Companion.TEN_YEARS
import game.perpetual.core.consequences.SmallWorld.Companion.YEAR
import game.perpetual.core.consequences.SmallWorld.Companion.freshLake
import game.perpetual.core.consequences.SmallWorld.Companion.world
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.canBurn
import game.perpetual.core.world.effectiveWarmth
import game.perpetual.core.world.fill
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.setAir
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-CON-23 to T-CON-27 (spec 12.3): the five properties of the air. */
class AirConsequencesTest {
    private val middle = 10 * SIDE + 16

    private fun under(change: Air.() -> Air) = world { setAir(change) }

    @Test
    fun `T-CON-23 oxygen - fire becomes possible`() {
        fun fire(oxygen: Float) = world {
            setAir { copy(oxygen = oxygen) }
            fill(addMaterial(fuel = 5f))
        }.run {
            // The world's own rules, before the god command, which has a guard of its own (2.8)
            simulation.context.resources.rebuild(s)
            val canBurnThere = canBurn(s, middle)
            val fireThere = simulation.context.resources.distance(ResourceTag.FIRE, middle) == 0
            assertEquals(oxygen >= 5f, canBurnThere, "can burn at oxygen $oxygen")
            assertEquals(oxygen >= 5f, fireThere, "fire supplied at oxygen $oxygen")
            val result = simulation.apply(Command.Disaster(DisasterKind.FIRE, middle, 2))
            var burning = 0
            days(10) { burning += s.world.fireDays.count { it > 0 } }
            result to burning
        }
        val (refused, none) = fire(4f)
        val (lit, burning) = fire(6f)
        assertEquals(CommandResult.Refused(Refusal.NO_OXYGEN_FOR_FIRE), refused)
        assertEquals(0, none)
        assertTrue(lit is CommandResult.Ok, "$lit")
        assertTrue(burning > 0)
    }

    @Test
    fun `T-CON-24 carbon dioxide - more growth and warmth`() {
        fun after(carbon: Float) = under { copy(carbonDioxide = carbon) }.run {
            plant(GRASS, biomass = 30)
            days(YEAR)
            biomass(GRASS) to effectiveWarmth(s, middle)
        }
        val (little, cool) = after(2f)
        val (much, warm) = after(8f)
        assertTrue(much > little, "grass $little and $much")
        assertTrue(warm > cool, "warmth $cool and $warm")
    }

    @Test
    fun `T-CON-25 air poison - lung illness`() {
        // Poison 2 is below what a body stands, so all the health it takes is from the lungs (4.13)
        fun illnesses(poison: Float) = world {
            setAir { copy(poison = poison) }
            freshLake()
        }.run {
            food()
            settlers(20, middle)
            var times = 0
            val taken = HashMap<Int, Float>()
            days(2 * YEAR) {
                val harm = s.humans.harm
                for (slot in 0 until s.humans.count) {
                    val id = s.humans.id[slot]
                    val now = harm[slot * DeathCause.entries.size + DeathCause.POISON.ordinal]
                    if (now > (taken[id] ?: 0f) + 5f) times++
                    taken[id] = now
                }
            }
            times
        }
        assertEquals(0, illnesses(0f))
        assertTrue(illnesses(2f) > 3)
    }

    @Test
    fun `T-CON-26 warmth - different species survive`() {
        fun trees(warmth: Float) = under { copy(warmth = warmth) }.run {
            plant(CONIFER, PALM, biomass = 30)
            days(TEN_YEARS)
            listOf(CONIFER, PALM).filter { biomass(it) > 0 }
        }
        assertEquals(listOf(CONIFER), trees(3.5f))
        assertEquals(listOf(PALM), trees(9.5f))
    }

    @Test
    fun `T-CON-27 rain - more moisture, storms and floods`() {
        class Year(val moisture: Int, val lightning: Int, val floods: Int)

        fun year(rain: Float) = under { copy(rain = rain) }.run {
            s.flowRow(s.addBody(), 16)
            simulation.context.resources.rebuild(s)
            // Only a storm's lightning raises a static spark where nobody lives (5.3)
            val spark = 1L shl Phenomenon.STATIC_SPARK.ordinal
            val struck = BooleanArray(s.signs.size / 2)
            var lightning = 0
            var floods = 0
            days(YEAR) {
                for (block in struck.indices) {
                    val now = s.signs[block * 2] and spark != 0L
                    if (now && !struck[block]) lightning++
                    struck[block] = now
                }
                floods += s.world.floodDays.count { it > 0 }
            }
            Year(s.world.moisture.sumOf { it.toInt() }, lightning, floods)
        }
        val dry = year(1f)
        val wet = year(9f)
        assertTrue(wet.moisture > dry.moisture, "moisture ${dry.moisture} and ${wet.moisture}")
        assertTrue(wet.lightning > 3 * dry.lightning, "lightning ${dry.lightning} and ${wet.lightning}")
        assertEquals(0, dry.floods)
        assertTrue(wet.floods > 0)
    }
}
