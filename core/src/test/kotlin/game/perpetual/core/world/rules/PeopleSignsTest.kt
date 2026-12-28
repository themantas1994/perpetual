package game.perpetual.core.world

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.fixtures.FakeContext
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.fixtures.phenomenonIds
import game.perpetual.core.fixtures.tagMask
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val ACTIONS = listOf("cook", "fireClay", "sew", "weave")

private val craftTree = TechTree(
    nodes = emptyList(),
    actions = ACTIONS.mapIndexed { index, id -> ActionDef(index, id, Purpose.MAKE, Mode.CRAFT, tier = 0, givenBy = 0) },
    phenomena = phenomenonIds,
    version = 2,
)

/** What `doing` holds for a day of this action. */
private fun day(action: String): Short = (Instinct.entries.size + ACTIONS.indexOf(action)).toShort()

/** The signs of spec 5.3 that only the world raises and that come from hearths and from people's work. */
class PeopleSignsTest {
    /** Rain 0: no storm strikes. Tick 1 recomputes the moisture of rows 1 and 11 only, so the middle row keeps what a test sets. */
    private fun state(patch: SimState.() -> Unit = {}) = makeState(tree = craftTree) {
        setAir { copy(rain = 0f) }
        tick = 1
        patch()
    }

    private fun FakeContext.raised(p: Phenomenon) = signs.raised.filter { it.second == p.ordinal }.map { it.first }

    private fun SimState.people(many: Int, tile: TileIndex = tile(8, 8), doing: Short = -1, clothing: Float = 0f) {
        repeat(many) {
            makeHuman { slot ->
                this.tile[slot] = tile
                this.doing[slot] = doing
                this.clothing[slot] = clothing
            }
        }
    }

    /** One day with a reach of [reach] tiles, sand 3 tiles away and hot fire 5 tiles away. */
    private fun firing(s: SimState, reach: Int = 5, sand: Boolean = true, hot: Boolean = true): List<TileIndex> {
        val ctx = makeContext(state = s)
        if (sand) ctx.resources.distances[ResourceTag.SAND] = 3
        if (hot) ctx.resources.distances[ResourceTag.HOT_FIRE] = 5
        EnvironmentSystem { _, _ -> reach }.update(s, ctx)
        return ctx.raised(Phenomenon.MELTED_SAND)
    }

    @Test
    fun `a tended hearth leaves charred wood 1 day in 100`() {
        val s = state()
        val lit = (0 until 100).map { s.addSettlement(it).also { town -> town.hearthLit = true }.home }
        val cold = s.addSettlement(s.tile(8, 8)).home
        val ctx = makeContext(state = s)
        s.pass(100, ctx)
        val charred = ctx.raised(Phenomenon.CHARRED_WOOD)
        assertTrue(charred.size in 70..130, "about 100 of 10,000, not ${charred.size}")
        assertTrue(charred.all { it in lit && it != cold })
    }

    @Test
    fun `firing clay with sand and hot fire within reach melts sand 1 time in 100`() {
        val s = state { people(4000, doing = day("fireClay")) }
        val melted = firing(s)
        assertTrue(melted.size in 20..60, "about 40, not ${melted.size}")
        assertTrue(melted.all { it == s.tile(8, 8) })
    }

    @Test
    fun `sand melts only with both within reach, and only where clay is fired`() {
        fun fired(reach: Int = 5, sand: Boolean = true, hot: Boolean = true, doing: Short = day("fireClay")) =
            firing(state { people(4000, doing = doing) }, reach, sand, hot).size
        assertEquals(0, fired(reach = 4), "hot fire is 5 away")
        assertEquals(0, fired(sand = false))
        assertEquals(0, fired(hot = false))
        assertEquals(0, fired(doing = day("cook")))
        assertEquals(0, fired(doing = -1))
        assertEquals(0, fired(doing = Instinct.EAT.ordinal.toShort()))
    }

    @Test
    fun `sand and hot fire may also be within reach of a home 5 tiles away or less`() {
        fun melted(from: Int): Int {
            val s = state()
            val town = s.addSettlement(s.tile(2, 8))
            s.people(4000, tile = s.tile(2 + from, 8), doing = day("fireClay"))
            for (slot in 0 until s.humans.count) s.humans.settlement[slot] = town.id
            val fake = makeContext(state = s)
            val atHomeOnly = object : ResourceIndex by fake.resources {
                override fun mask(tile: TileIndex, reach: Int): Int =
                    if (tile == town.home) tagMask(ResourceTag.SAND, ResourceTag.HOT_FIRE) else 0
            }
            val ctx = object : SimContext by fake {
                override val resources: ResourceIndex = atHomeOnly
            }
            EnvironmentSystem { _, _ -> 5 }.update(s, ctx)
            return fake.raised(Phenomenon.MELTED_SAND).size
        }
        assertTrue(melted(from = 5) > 0)
        assertEquals(0, melted(from = 6))
    }

    private fun sparks(s: SimState): Int {
        val ctx = makeContext(state = s)
        EnvironmentSystem().update(s, ctx)
        return ctx.raised(Phenomenon.STATIC_SPARK).size
    }

    @Test
    fun `clothes on dry ground spark 1 day in 200, once a person`() {
        val s = state { people(8000, clothing = 1f) }
        val count = sparks(s)
        assertTrue(count in 20..62, "about 40, not $count")

        // Sewing in those clothes is still one chance a day
        val sewing = state { people(8000, doing = day("sew"), clothing = 1f) }
        assertTrue(sparks(sewing) in 20..62)
    }

    @Test
    fun `sewing and weaving spark without clothes, other work does not`() {
        for (work in listOf("sew", "weave")) {
            val count = sparks(state { people(8000, doing = day(work)) })
            assertTrue(count in 20..62, "$work: about 40, not $count")
        }
        assertEquals(0, sparks(state { people(8000, doing = day("cook")) }))
        assertEquals(0, sparks(state { people(8000) }))
    }

    @Test
    fun `sparks need ground moisture under 30, and someone there to see to it`() {
        fun dressed(patch: SimState.() -> Unit) = sparks(
            state {
                people(8000, clothing = 1f)
                patch()
            },
        )
        val t = 8 * 16 + 8
        assertTrue(dressed { world.moisture[t] = 29 } > 0)
        assertEquals(0, dressed { world.moisture[t] = 30 })
        assertEquals(0, dressed { flow(addBody(), t) }, "on the water")
        assertEquals(0, dressed { for (slot in 0 until humans.count) humans.health[slot] = 0f }, "the dead")
        assertEquals(0, dressed { for (slot in 0 until humans.count) humans.awayUntil[slot] = 100 }, "off the world")
    }

    @Test
    fun `a tree without these actions is fine, and nobody's reach is asked for`() {
        // The real reach is not built yet, so the system would throw if it asked
        val s = makeState {
            setAir { copy(rain = 0f) }
            tick = 1
        }
        s.people(200, doing = day("fireClay"))
        EnvironmentSystem().update(s, makeContext(state = s))
        val empty = makeState(tree = TechTree(emptyList(), emptyList(), phenomenonIds, 2))
        empty.people(200, clothing = 1f)
        EnvironmentSystem().update(empty, makeContext(state = empty))
        val idle = state { people(200, doing = day("cook")) }
        EnvironmentSystem().update(idle, makeContext(state = idle))
    }
}
