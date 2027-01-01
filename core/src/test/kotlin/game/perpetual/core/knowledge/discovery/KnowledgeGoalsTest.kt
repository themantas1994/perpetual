package game.perpetual.core.knowledge

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.grow
import game.perpetual.core.world.paint
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * T-KNO-3 to T-KNO-6 on the shipped tree, with the real signs and resource index. Only the reach (5 tiles) and the needs come from a
 * stand-in, because B2 builds them.
 */
class KnowledgeGoalsTest {
    private val answers = Answers(reach = 5)

    /** Ten years of checks: over 99.9% find a node of 0.004 a day in that time. */
    private val tenYears = 122

    /** Someone of 20 with some land around them that neither burns nor is hard. */
    private fun world(patch: SimState.() -> Unit = {}) = makeState(tree = gameTree) {
        setAir { copy(warmth = 9f) }
        world.moisture.fill(50)
        makeHuman()
        patch()
    }

    private fun SimState.hasSeen(vararg signs: Phenomenon) {
        for (sign in signs) humans.phenomena[0] = humans.phenomena[0] or (1L shl sign.ordinal)
    }

    /** Whether they find the node out within so many checks. Checks for no other node are needed, so they learn nothing else. */
    private fun SimState.finds(node: String, checks: Int = tenYears, seed: Long = 1): Boolean {
        val ctx = RealContext(this, seed)
        val system = DiscoverySystem(answers)
        val known = humans.known.copyOf(6)
        repeat(checks) {
            check(system, ctx)
            if (knows(0, node)) return true
            known.copyInto(humans.known)
        }
        return false
    }

    private fun SimState.meets(node: String) = meetsNeeds(this, 0, tree.node(node), RealContext(this), answers)

    private fun SimState.sawFire() {
        hasSeen(Phenomenon.NATURAL_FIRE, Phenomenon.SPARKS)
        teach(0, "keep-fire")
    }

    // ---- T-KNO-3

    @Test
    fun `T-KNO-3 who has seen fire and sparks never finds make-fire without fuel, and does once there is some`() {
        val s = world { sawFire() }
        assertFalse(s.finds("make-fire", checks = 1_200))
        s.addPlant(woody = 9f)
        // Just out of reach, then within it
        s.grow(0, s.tile(14, 8), 60)
        assertFalse(s.finds("make-fire", checks = 1_200))
        s.grow(0, s.tile(13, 8), 60)
        assertTrue(s.finds("make-fire"))
    }

    @Test
    fun `T-KNO-3 without fuel make-fire cannot be taught, and a gift of it cannot be used`() {
        // Teaching, records and doing the action all ask meetsNeeds (5.5)
        val s = world { sawFire() }
        assertFalse(s.meets("make-fire"))
        s.teach(0, "make-fire")
        assertTrue(s.knows(0, "make-fire"))
        assertFalse(s.meets("make-fire"))
        s.addPlant(woody = 9f)
        s.grow(0, s.tile(9, 8), 60)
        assertTrue(s.meets("make-fire"))
    }

    // ---- T-KNO-4

    private fun SimState.wood() = grow(addPlant(woody = 9f), tile(9, 8), 60)

    private fun SimState.hardStoneAndCoal() {
        paint(addMaterial(hardness = 8f, fertility = 0f), tile(9, 8))
        paint(addMaterial(hardness = 3f, fertility = 0f, fuel = 6f, deposits = arrayOf(Deposit.COAL to 8f)), tile(10, 8))
    }

    @Test
    fun `T-KNO-4 make-fire opens with wood and no hard stone`() {
        assertTrue(
            world {
                sawFire()
                wood()
            }.finds("make-fire"),
        )
    }

    @Test
    fun `T-KNO-4 make-fire opens with hard stone and coal and no wood`() {
        assertTrue(
            world {
                sawFire()
                hardStoneAndCoal()
            }.finds("make-fire"),
        )
    }

    @Test
    fun `T-KNO-4 coal alone gives nothing to make fire with`() {
        val s = world {
            sawFire()
            paint(addMaterial(hardness = 3f, fertility = 0f, fuel = 6f, deposits = arrayOf(Deposit.COAL to 8f)), tile(10, 8))
        }
        assertFalse(s.finds("make-fire", checks = 1_200))
    }

    @Test
    fun `T-KNO-4 make-fire does not open at oxygen 4`() {
        for (land in listOf<SimState.() -> Unit>({ wood() }, { hardStoneAndCoal() })) {
            val s = world {
                setAir { copy(oxygen = 4f) }
                sawFire()
                land()
            }
            assertFalse(s.finds("make-fire", checks = 1_200))
            s.setAir { copy(oxygen = 5f) }
            assertTrue(s.finds("make-fire"))
        }
    }

    // ---- T-KNO-5

    @Test
    fun `T-KNO-5 exposures 50 years apart both count`() {
        // sharp-stone, and then make-fire: a fire at 10, sparks at 60, by way of the signs themselves
        val s = world {
            humans.bornTick[0] = -10 * 365
            humans.maxAgeYears[0] = 130f
            wood()
        }
        val ctx = RealContext(s)
        val system = DiscoverySystem(answers)
        ctx.signs.raise(s.humans.tile[0], Phenomenon.NATURAL_FIRE.ordinal)
        s.check(system, ctx)
        ctx.signs.roll(s.tick)
        ctx.signs.roll(s.tick)
        assertFalse(s.finds("make-fire", checks = 50 * 365 / 30))
        ctx.signs.raise(s.humans.tile[0], Phenomenon.SPARKS.ordinal)
        s.teach(0, "keep-fire")
        assertTrue(s.finds("make-fire"))
        assertTrue(s.tick >= 50 * 365)
        val seen = s.events.filter { it.kind == EventKind.FIRST_SIGHT }.associate { it.tag to it.tick }
        assertTrue(seen.getValue("sparks") - seen.getValue("naturalFire") >= 49 * 365)
    }

    @Test
    fun `T-KNO-5 a sign seen 50 years before the other still counts`() {
        // airflow-theory asks for two signs and no needs, so it is found only if the first sign has lasted
        val s = world {
            humans.bornTick[0] = -10 * 365
            humans.maxAgeYears[0] = 130f
            teach(0, "mechanics-laws")
        }
        val ctx = RealContext(s)
        ctx.signs.raise(s.humans.tile[0], Phenomenon.WIND_PUSH.ordinal)
        s.check(DiscoverySystem(answers), ctx)
        ctx.signs.roll(s.tick)
        ctx.signs.roll(s.tick)
        assertFalse(s.finds("airflow-theory", checks = 50 * 365 / 30))
        assertTrue(s.tick >= 50 * 365)
        ctx.signs.raise(s.humans.tile[0], Phenomenon.BIRD_FLIGHT.ordinal)
        assertTrue(s.finds("airflow-theory"))
    }

    @Test
    fun `T-KNO-5 two exposures of one node may be 50 years apart`() {
        // deep-mining asks for something seen and something done
        val node = gameTree.nodes.first { n ->
            n.exposure.size == 2 &&
                n.exposure.any { it is Exposure.PhenomenonSeen }
        }
        val rules = NodeRules(gameTree)
        val s = world()
        val sight = node.exposure.filterIsInstance<Exposure.PhenomenonSeen>().first()
        val other = node.exposure.first { it != sight }
        s.humans.phenomena[0] = 1L shl sight.index
        assertFalse(rules.isExposed(s.humans, 0, node.index))
        s.tick += 50 * 365
        when (other) {
            is Exposure.Did -> s.humans.did[other.index] = other.atLeast.toShort()

            is Exposure.PhenomenonSeen -> s.humans.phenomena[0] =
                s.humans.phenomena[0] or (1L shl other.index)

            else -> error("choose another node than ${node.id}")
        }
        assertTrue(rules.isExposed(s.humans, 0, node.index))
    }

    @Test
    fun `T-KNO-5 curiosity 0,9 finds out sooner than 0,1 over 200 trials`() {
        fun meanDays(curiosity: Float): Double = (1L..200L).map { seed ->
            val s = world {
                sawFire()
                wood()
                humans.traits[Trait.CURIOSITY.ordinal] = curiosity
            }
            assertTrue(s.finds("make-fire", checks = 1_000, seed = seed))
            s.tick
        }.average()
        val curious = meanDays(0.9f)
        val dull = meanDays(0.1f)
        // By the formula 194 against 432 days
        assertTrue(curious < 0.7 * dull, "$curious days against $dull")
    }

    // ---- T-KNO-6

    @Test
    fun `T-KNO-6 alloying needs copper and tin, and tin in the store by trade is enough`() {
        fun smith(patch: SimState.() -> Unit) = world {
            teach(0, "smelting")
            did(0, "smelt", 60)
            paint(addMaterial(fuel = 6f), tile(7, 8))
            val town = addSettlement(tile(8, 8))
            humans.settlement[0] = town.id
            patch()
        }

        fun SimState.copperRock() = paint(addMaterial(deposits = arrayOf(Deposit.COPPER to 7f)), tile(9, 8))
        assertFalse(smith { copperRock() }.finds("alloying", checks = 1_200))
        assertFalse(smith { settlements.single().stock[Good.TIN.ordinal] = 5f }.finds("alloying", checks = 1_200))
        val traded = smith {
            copperRock()
            settlements.single().stock[Good.TIN.ordinal] = 1f
        }
        assertTrue(traded.finds("alloying", checks = 400))
        val mined = smith {
            copperRock()
            paint(addMaterial(deposits = arrayOf(Deposit.TIN to 6f)), tile(10, 8))
        }
        assertTrue(mined.finds("alloying", checks = 400))
    }

    // ---- The rest of the tree

    @Test
    fun `a node of every kind of exposure can be found in the shipped tree`() {
        val s = world { paint(addMaterial(hardness = 6f, edge = 6f), tile(8, 8)) }
        assertTrue(s.finds("sharp-stone"), "land under their feet")
        assertFalse(world { paint(addMaterial(hardness = 6f, edge = 6f), tile(9, 8)) }.finds("sharp-stone", checks = 1_200), "only seen")
        val group = world { repeat(3) { makeHuman() } }
        assertFalse(group.finds("gestures", checks = 12), "not a year yet")
        assertTrue(group.finds("gestures"))
    }
}
