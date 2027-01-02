package game.perpetual.core.consequences

import game.perpetual.core.consequences.SmallWorld.Companion.GRASS
import game.perpetual.core.consequences.SmallWorld.Companion.SIDE
import game.perpetual.core.consequences.SmallWorld.Companion.YEAR
import game.perpetual.core.consequences.SmallWorld.Companion.freshLake
import game.perpetual.core.consequences.SmallWorld.Companion.square
import game.perpetual.core.consequences.SmallWorld.Companion.world
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimState
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.fill
import game.perpetual.core.world.fuelAt
import game.perpetual.core.world.ignite
import game.perpetual.core.world.paint
import game.perpetual.core.world.poisonAt
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * T-CON-6 to T-CON-17 (spec 12.3): each of the 12 deposits. Two villages of the same people, who know all that comes before one node
 * and have met all it asks but its resources, beside a patch of ground that holds the deposit or does not. Its tag appears, the needs
 * of the node are met, and someone finds the node out within 10 years. Without it none of that happens.
 */
class DepositConsequencesTest {
    private val middle = 10 * SIDE + 16

    /** A tile north of the village. */
    private val ore = 7 * SIDE + 16

    /**
     * The village. The ground holds the deposit of the test, or not, and in both worlds the [beside] ones that the node needs too. The
     * other resources that a node may ask for stand every few tiles, so that they are within reach wherever people walk: burning
     * stuff for a hot fire, sand, and a tree and a fibre plant that nobody eats, so that they are not foraged away.
     */
    private fun village(deposit: Deposit, richness: Float, beside: List<Deposit>) = world {
        fill(addMaterial(deposits = (listOf(deposit to richness) + beside.map { it to 8f }).toTypedArray()))
        paint(addMaterial(fuel = 6f), *everyFew(0))
        paint(addMaterial(hardness = 1f, fertility = 1f), *everyFew(2))
        freshLake()
    }.apply {
        food()
        plant(uneaten(woody = 9f), tiles = s.everyFew(4))
        plant(uneaten(fibre = 9f), tiles = s.everyFew(1))
        settlers(8, middle)
    }

    /** A new plant of no food value that lives anywhere. */
    private fun SmallWorld.uneaten(woody: Float = 0f, fibre: Float = 0f): Int = ok(
        Command.DefinePlant(
            PlantSpecies(-1, "Wood $woody fibre $fibre", 0, 0.1f, woody, fibre, 0f, 0f, Habitat.LAND, floatArrayOf(0f, 10f, 0f, 10f, 10f)),
        ),
    )

    /** One tile in every six each way, [shift] east of the first. */
    private fun SimState.everyFew(shift: Int): IntArray =
        (0 until SIDE step 6).flatMap { y -> (shift until SIDE step 6).map { x -> tile(x, y) } }.toIntArray()

    private fun opens(deposit: Deposit, node: String, vararg beside: Deposit) {
        fun prepared(richness: Float) = village(deposit, richness, beside.toList()).apply { prepare(node) }
        val without = prepared(0f)
        val with = prepared(8f)
        val tag = ResourceTag.valueOf(deposit.name)
        assertFalse(without.supplies(tag, ore), "$tag without the deposit")
        assertTrue(with.supplies(tag, ore), "$tag with the deposit")
        assertFalse(without.needsMet(node), "$node can be had without $deposit")
        assertTrue(with.needsMet(node), "$node cannot be had with $deposit")
        assertNotNull(with.tendedDiscovery(node), "nobody found $node out in 10 years")
        assertNull(without.tendedDiscovery(node), "$node was found out without $deposit")
        // An accident or a childbirth takes one now and then, which healing cannot help
        assertTrue(without.living().size >= without.people.size / 2, "too few were left to find it out")
    }

    /** The patch of the deposit on poor or rich fuel: how many days a fire on it burns. */
    private fun burns(deposit: Deposit, richness: Float): Int =
        world { paint(addMaterial(fuel = 2f, deposits = arrayOf(deposit to richness)), *square(16, 7, 1)) }.run {
            assertTrue(ignite(s, ore, byPerson = false))
            var burning = 0
            days(30) { if (s.world.fireDays[ore] > 0) burning++ }
            burning
        }

    private fun raisesFuel(deposit: Deposit) {
        fun fuel(richness: Float) = world { paint(addMaterial(deposits = arrayOf(deposit to richness)), ore) }.run { fuelAt(s, ore) }
        assertTrue(fuel(8f) > fuel(0f), "$deposit gives no fuel")
        assertTrue(burns(deposit, 8f) > burns(deposit, 0f), "$deposit makes a fire no longer")
    }

    /** More poison at the patch, and so less grows there in a year. */
    private fun raisesPoison(deposit: Deposit) {
        fun after(richness: Float) = world { paint(addMaterial(deposits = arrayOf(deposit to richness)), *square(16, 7, 2)) }.run {
            val patch = s.square(16, 7, 2)
            plant(GRASS, biomass = 30, tiles = patch)
            days(YEAR)
            poisonAt(s, ore) to biomass(GRASS, patch)
        }
        val (clean, much) = after(0f)
        val (foul, little) = after(8f)
        assertTrue(foul > clean, "$deposit: poison $clean and $foul")
        assertTrue(little < much, "$deposit: grass $much and $little")
    }

    @Test
    fun `T-CON-6 copper - its tag appears and metal tools can be found out`() = opens(Deposit.COPPER, "metal-tools")

    @Test
    fun `T-CON-7 tin - its tag appears and alloying can be found out`() = opens(Deposit.TIN, "alloying", Deposit.COPPER)

    @Test
    fun `T-CON-8 lead - its tag appears, lead pipes can be found out and it poisons`() {
        opens(Deposit.LEAD, "lead-pipes")
        raisesPoison(Deposit.LEAD)
    }

    @Test
    fun `T-CON-9 iron - its tag appears and iron tools can be found out`() = opens(Deposit.IRON, "iron-tools")

    @Test
    fun `T-CON-10 precious metal - its tag appears and photography can be found out`() = opens(Deposit.PRECIOUS_METAL, "photography")

    @Test
    fun `T-CON-11 lodestone - its tag appears and the compass can be found out`() = opens(Deposit.LODESTONE, "compass")

    @Test
    fun `T-CON-12 sulfur - its tag appears and gunpowder can be found out`() = opens(Deposit.SULFUR, "gunpowder", Deposit.SALTPETRE)

    @Test
    fun `T-CON-13 saltpetre - its tag appears and gunpowder can be found out`() = opens(Deposit.SALTPETRE, "gunpowder", Deposit.SULFUR)

    @Test
    fun `T-CON-14 coal - its tag appears, coke can be found out and it burns`() {
        opens(Deposit.COAL, "coke")
        raisesFuel(Deposit.COAL)
    }

    @Test
    fun `T-CON-15 oil - its tag appears, refining can be found out and it burns`() {
        opens(Deposit.OIL, "petroleum-refining")
        raisesFuel(Deposit.OIL)
    }

    @Test
    fun `T-CON-16 bauxite - its tag appears and satellites can be found out`() = opens(Deposit.BAUXITE, "satellites", Deposit.OIL)

    @Test
    fun `T-CON-17 uranium - its tag appears, radioactivity can be found out and it poisons`() {
        opens(Deposit.URANIUM, "radioactivity")
        raisesPoison(Deposit.URANIUM)
    }
}
