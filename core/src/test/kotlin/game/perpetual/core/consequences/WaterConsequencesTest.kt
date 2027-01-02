package game.perpetual.core.consequences

import game.perpetual.core.consequences.SmallWorld.Companion.DEER
import game.perpetual.core.consequences.SmallWorld.Companion.GRASS
import game.perpetual.core.consequences.SmallWorld.Companion.SIDE
import game.perpetual.core.consequences.SmallWorld.Companion.SMALL_FISH
import game.perpetual.core.consequences.SmallWorld.Companion.WEED
import game.perpetual.core.consequences.SmallWorld.Companion.YEAR
import game.perpetual.core.consequences.SmallWorld.Companion.world
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.world.addBody
import game.perpetual.core.world.flowRow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-CON-18 to T-CON-22 (spec 12.3): the five properties of water. All the water of a world is one body, six rows wide. */
class WaterConsequencesTest {
    private val shore = 10 * SIDE + 16
    private val inWater = 16 * SIDE + 16

    private fun water(
        kind: WaterKind = WaterKind.LAKE,
        salt: Float = 0f,
        poison: Float = 0f,
        acid: Float = 1f,
        nourishment: Float = 6f,
    ) = world {
        val body = addBody(kind, salt, poison, acid, nourishment)
        for (y in 14..19) flowRow(body, y)
    }

    @Test
    fun `T-CON-18 salt - it cannot be drunk, and who lives beside it dies of thirst`() {
        class After(val fresh: Boolean, val thirsted: Int, val people: Int, val deer: Int)

        fun after(salt: Float): After {
            val deer = water(salt = salt).run {
                plant(GRASS, biomass = 60)
                animals(DEER, shore)
                days(30)
                alive(DEER)
            }
            return water(salt = salt).run {
                food()
                settlers(6, shore)
                days(30)
                After(supplies(ResourceTag.FRESH_WATER, inWater), deaths(DeathCause.THIRST), living().size, deer)
            }
        }
        val sweet = after(0f)
        val salty = after(8f)
        assertTrue(sweet.fresh)
        assertFalse(salty.fresh)
        assertEquals(listOf(0, 6, 20), listOf(sweet.thirsted, sweet.people, sweet.deer))
        assertEquals(listOf(6, 0, 0), listOf(salty.thirsted, salty.people, salty.deer))
    }

    @Test
    fun `T-CON-19 poison - who drinks it sickens`() {
        fun health(poison: Float): Pair<Double, Double> {
            val deer = water(poison = poison).run {
                plant(GRASS, biomass = 60)
                animals(DEER, shore)
                days(9)
                animalHealth()
            }
            // Poison 2 still counts as fresh water, so people go on drinking it
            val people = water(poison = poison).run {
                food()
                settlers(6, shore)
                days(30)
                humanHealth()
            }
            return people to deer
        }
        val (well, fit) = health(0f)
        val (ill, sick) = health(2f)
        assertTrue(ill < well - 5, "people $ill and $well")
        assertTrue(sick < fit - 2, "deer $sick and $fit")
    }

    @Test
    fun `T-CON-20 acid - fish die and records wear`() {
        class After(val fish: Int, val record: Float, val lost: Int)

        fun after(acid: Float): After {
            val fish = water(acid = acid).run {
                plant(WEED, biomass = 60)
                animals(SMALL_FISH, inWater)
                days(60)
                alive(SMALL_FISH)
            }
            // A stone on the shore, on which someone once scratched how to keep a fire
            return water(acid = acid).run {
                val record = Record(s.nextId++, node("keep-fire").index, s.tile(16, 13), 0, RecordMaterial.STONE, -1, 0, 100f)
                s.records += record
                days(YEAR)
                After(fish, record.condition, s.chronicle.count { it.kind == EventKind.RECORD_LOST })
            }
        }
        val mild = after(1f)
        val sour = after(8f)
        assertTrue(mild.fish > 0)
        assertEquals(0, sour.fish)
        assertTrue(sour.record < mild.record, "condition ${sour.record} and ${mild.record}")
        assertEquals(listOf(0, 1), listOf(mild.lost, sour.lost))
    }

    @Test
    fun `T-CON-21 nourishment - more fish`() {
        fun fish(nourishment: Float) = water(nourishment = nourishment).run {
            plant(WEED)
            animals(SMALL_FISH, inWater)
            days(2 * YEAR)
            alive(SMALL_FISH)
        }
        val few = fish(3f)
        val many = fish(10f)
        assertTrue(many > few, "$few and $many")
    }

    @Test
    fun `T-CON-22 kind - a river floods and gives the river tag, a sea does neither`() {
        fun year(kind: WaterKind) = water(kind = kind).run {
            s.setAir { copy(rain = 9f) }
            var floods = 0
            days(YEAR) { floods += s.world.floodDays.count { it > 0 } }
            floods to supplies(ResourceTag.RIVER, inWater)
        }
        val (river, flows) = year(WaterKind.RIVER)
        val (sea, stands) = year(WaterKind.SEA)
        assertTrue(river > 0)
        assertEquals(0, sea)
        assertTrue(flows)
        assertFalse(stands)
    }
}
