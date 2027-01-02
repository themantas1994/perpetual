package game.perpetual.core.consequences

import game.perpetual.core.consequences.SmallWorld.Companion.GRASS
import game.perpetual.core.consequences.SmallWorld.Companion.RABBIT
import game.perpetual.core.consequences.SmallWorld.Companion.SIDE
import game.perpetual.core.consequences.SmallWorld.Companion.YEAR
import game.perpetual.core.consequences.SmallWorld.Companion.freshLake
import game.perpetual.core.consequences.SmallWorld.Companion.world
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SettlementPatch
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.fill
import game.perpetual.core.world.ignite
import game.perpetual.core.world.paint
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-CON-1 to T-CON-5 (spec 12.3): the five properties of land. */
class LandConsequencesTest {
    private val middle = 10 * SIDE + 16

    @Test
    fun `T-CON-1 hardness - digging takes longer`() {
        // Copper under the whole of a village that knows how to mine it, with food, water and nothing else to make
        fun workPerUnit(hardness: Float): Float = world {
            fill(addMaterial(hardness = hardness, deposits = arrayOf(Deposit.COPPER to 7f)))
            freshLake()
        }.run {
            food()
            settlers(6, middle)
            for (id in people) ok(Command.GrantNode(id, node("mining").index))
            days(1)
            ok(Command.EditSettlement(s.settlements.single().id, SettlementPatch(stock = mapOf(Good.FOOD to 2_000f))))
            val copper = Good.COPPER.ordinal
            checkNotNull(daysUntil(2 * YEAR) { s.settlements.single().stock[copper] >= 25f }) { "never dug at hardness $hardness" }
            // The days of work that the village has put into bringing copper up, for each unit in its store
            val mining = listOf("mine", "prospect").map { Instinct.entries.size + s.tree.action(it).index }
            val deeds = Instinct.entries.size + s.tree.actions.size
            val days = living().sumOf { slot -> mining.sumOf { s.humans.did[slot * deeds + it].toInt() } }
            days / s.settlements.single().stock[copper]
        }
        val soft = workPerUnit(2f)
        val hard = workPerUnit(6f)
        // 2.6 says 1 + hardness/2 days a unit: twice as long at 6 as at 2. Skill, which grows with the work, blurs it a little
        assertTrue(hard > 1.5f * soft, "$soft days of work a unit on soft ground, $hard on hard")
    }

    @Test
    fun `T-CON-2 edge - the sharpStone tag appears, and with it sharp stone`() {
        fun stone(edge: Float) = world {
            fill(addMaterial(hardness = 7f, edge = edge, fertility = 5f))
            freshLake()
        }.apply {
            food()
            settlers(6, middle)
        }
        val blunt = stone(3f)
        val sharp = stone(7f)
        assertFalse(blunt.supplies(ResourceTag.SHARP_STONE, middle))
        assertTrue(sharp.supplies(ResourceTag.SHARP_STONE, middle))
        // Nothing is given to them: they handle the ground they stand on
        assertNull(blunt.discovery("sharp-stone", 2 * YEAR))
        assertNotNull(sharp.discovery("sharp-stone", 2 * YEAR))
        assertTrue(blunt.living().isNotEmpty(), "nobody was left to find it out")
    }

    @Test
    fun `T-CON-3 fertility - more biomass`() {
        fun grass(fertility: Float) = world { fill(addMaterial(fertility = fertility)) }.run {
            plant(GRASS, biomass = 30)
            days(YEAR)
            biomass(GRASS)
        }
        val poor = grass(4f)
        val rich = grass(9f)
        assertTrue(rich > 1.5 * poor, "$poor and $rich")
    }

    @Test
    fun `T-CON-4 land poison - less biomass and lower health`() {
        class After(val grass: Int, val rabbits: Double, val people: Double)

        fun after(poison: Float): After {
            val grass = world { fill(addMaterial(poison = poison)) }.run {
                plant(GRASS, biomass = 30)
                days(YEAR)
                biomass(GRASS)
            }
            val rabbits = world { fill(addMaterial(poison = poison)) }.run {
                plant(GRASS, biomass = 30)
                animals(RABBIT, middle)
                days(6)
                animalHealth()
            }
            val people = world {
                fill(addMaterial(poison = poison))
                freshLake()
            }.run {
                food()
                settlers(6, middle)
                days(60)
                humanHealth()
            }
            return After(grass, rabbits, people)
        }
        val clean = after(0f)
        val poisoned = after(5f)
        assertTrue(poisoned.grass < clean.grass, "grass ${poisoned.grass} and ${clean.grass}")
        assertTrue(poisoned.rabbits < clean.rabbits, "rabbits ${poisoned.rabbits} and ${clean.rabbits}")
        assertTrue(poisoned.people < clean.people - 10, "people ${poisoned.people} and ${clean.people}")
    }

    @Test
    fun `T-CON-5 fuel - longer fires`() {
        fun burns(fuel: Float): Int = world { paint(addMaterial(fuel = fuel), tile(16, 10)) }.run {
            assertTrue(ignite(s, middle, byPerson = false))
            var burning = 0
            days(30) { if (s.world.fireDays[middle] > 0) burning++ }
            burning
        }
        val little = burns(3f)
        val much = burns(9f)
        assertTrue(much > little, "$little and $much days")
        assertTrue(world { paint(addMaterial(fuel = 0f), tile(16, 10)) }.run { !ignite(s, middle, byPerson = false) })
    }
}
