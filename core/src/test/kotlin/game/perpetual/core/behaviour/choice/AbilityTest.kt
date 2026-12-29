package game.perpetual.core.behaviour

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.tagMask
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-KNO-1 (actions), and spec 4.5 (reach), 4.7 (age) and 5.5 (resources). */
class AbilityTest {
    /** A context in which every resource is on every tile. */
    private fun plenty(): FakeContext = makeContext().also { ctx -> ResourceTag.entries.forEach { ctx.resources.distances[it] = 0 } }

    @Test
    fun `T-KNO-1 none of the 241 actions can be done until its node is known`() {
        assertEquals(241, shippedTree.actions.size)
        val ctx = plenty()
        for (a in shippedTree.actions) {
            val s = peopleState(side = 16)
            val slot = s.person(100)
            assertFalse(canDo(s, slot, a, ctx), "${a.id} with nothing known")

            // Everything but the node that gives it
            for (node in shippedTree.nodes) if (node.index != a.givenBy) s.humans.learn(slot, node.id)
            assertFalse(canDo(s, slot, a, ctx), "${a.id} without its node")

            s.humans.learn(slot, shippedTree.nodes[a.givenBy].id)
            assertTrue(canDo(s, slot, a, ctx), "${a.id} with its node")
        }
    }

    @Test
    fun `an action needs the age of its node`() {
        val ctx = plenty()
        for (id in listOf("talk", "cut", "buildShip")) {
            val a = action(id)
            val least = shippedTree.nodes[a.givenBy].minAge
            val s = peopleState(side = 16)
            s.tick = 50 * YEAR
            val slot = s.person(100) { learnTo(it, id) }
            s.humans.bornTick[slot] = s.tick - least * YEAR + 1
            assertFalse(canDo(s, slot, a, ctx), "$id a day before $least")
            s.humans.bornTick[slot] = s.tick - least * YEAR
            assertTrue(canDo(s, slot, a, ctx), "$id at $least")
        }
    }

    @Test
    fun `each group of needs must have a tag within reach, every time`() {
        val s = peopleState(side = 16)
        val slot = s.person(100) { learnTo(it, "lightFire") }
        val ctx = makeContext()
        fun can(vararg near: Pair<ResourceTag, Int>): Boolean {
            ctx.resources.distances.clear()
            ctx.resources.distances.putAll(near)
            return canDo(s, slot, action("lightFire"), ctx)
        }
        assertFalse(can())
        assertFalse(can(ResourceTag.FIRE to 0))
        assertFalse(can(ResourceTag.WOOD to 0))
        assertTrue(can(ResourceTag.FIRE to 5, ResourceTag.WOOD to 5))
        assertFalse(can(ResourceTag.FIRE to 5, ResourceTag.WOOD to 6))
    }

    @Test
    fun `what is within reach of home counts too, up to 5 tiles from it`() {
        fun can(from: Int): Boolean {
            val s = peopleState()
            val town = s.town(s.tile(4, 8))
            val slot = s.person(s.tile(4 + from, 8), town) { learnTo(it, "cut") }
            val fake = makeContext()
            val atHome = object : ResourceIndex by fake.resources {
                override fun mask(tile: TileIndex, reach: Int): Int = if (tile == town.home) tagMask(ResourceTag.SHARP_STONE) else 0
            }
            val ctx = object : SimContext by fake {
                override val resources: ResourceIndex = atHome
            }
            return canDo(s, slot, action("cut"), ctx)
        }
        assertTrue(can(from = 0))
        assertTrue(can(from = 5))
        assertFalse(can(from = 6))
    }

    @Test
    fun `the dead and those off the world can do nothing here`() {
        val s = peopleState(side = 16)
        val slot = s.person(100) { learnTo(it, "talk") }
        assertTrue(canDo(s, slot, action("talk"), plenty()))
        s.humans.awayUntil[slot] = s.tick + 1
        assertFalse(canDo(s, slot, action("talk"), plenty()))
        s.humans.awayUntil[slot] = s.tick
        s.humans.health[slot] = 0f
        assertFalse(canDo(s, slot, action("talk"), plenty()))
    }

    @Test
    fun `reach is 5 on foot and grows with the best way of carrying they know`() {
        val s = peopleState()
        val slot = s.person(100)
        assertEquals(5, reachOf(s, slot))
        for ((node, reach) in listOf("wheel" to 10, "keel-ship" to 25, "railway" to 60, "jet-engine" to s.world.side)) {
            val alone = s.person(100) { learn(it, node) }
            assertEquals(reach, reachOf(s, alone), node)
        }
        s.humans.learn(slot, "wheel", "railway", "keel-ship")
        assertEquals(60, reachOf(s, slot))
    }

    @Test
    fun `a tree without those nodes gives the reach of someone on foot`() {
        val s = game.perpetual.core.fixtures.makeState()
        assertEquals(5, reachOf(s, s.person(100)))
    }

    @Test
    fun `the best effect of a mode is that of the best action they can do now`() {
        val s = peopleState(side = 16)
        val slot = s.person(100) {
            learnTo(it, "bind", skill = 50)
            learnTo(it, "operate", skill = 10)
        }
        val ctx = plenty()
        val treat = action("bind").mode
        val best = maxOf(effect(s, slot, action("bind")), effect(s, slot, action("operate")))
        assertTrue(best > 0)
        assertEquals(best, bestEffect(s, slot, treat, ctx))
        assertEquals(0f, bestEffect(s, slot, action("throw").mode, ctx))
        assertEquals(0f, bestEffect(s, s.person(100), treat, ctx))

        // Without what surgery needs only the bandage is left
        ctx.resources.distances.clear()
        val can = listOf("bind", "operate").filter { canDo(s, slot, action(it), ctx) }
        assertEquals(can.maxOfOrNull { effect(s, slot, action(it)) } ?: 0f, bestEffect(s, slot, treat, ctx))
    }

    private fun effectOf(patch: SimState.(Int) -> Unit, a: ActionDef): Float {
        val s = peopleState(side = 16)
        val slot = s.person(100)
        s.patch(slot)
        return effect(s, slot, a)
    }

    @Test
    fun `unknown and unskilled work has the plain effect of its tier`() {
        val tiers = floatArrayOf(1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4.5f, 6f, 8f, 10f)
        for (a in shippedTree.actions.filter { it.mode.name in setOf("RECORD", "TALK", "STUDY", "ORDER", "LINK", "COMPUTE") }) {
            assertEquals(tiers[a.tier] * 0.5f, effectOf({}, a), 1e-5f, a.id)
        }
    }
}
