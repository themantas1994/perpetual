package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Trait
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.build
import game.perpetual.core.world.grow
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Choosing one purpose, one action and one target (spec 4.5). */
class ChoiceTest {
    /** A context with fresh water beside everyone and nothing else. */
    private fun wet(s: SimState) = makeContext(state = s).also { it.resources.distances[ResourceTag.FRESH_WATER] = 1 }

    /** A warm place with a full store, a home for everyone and tools for all: whoever lives here has no pressing need. */
    private fun calm(patch: SimState.(Settlement) -> Unit): SimState = peopleState {
        setAir { copy(warmth = 7f) }
        patch(contentTown(tile(16, 16)))
    }

    private fun SimState.settler(town: Settlement, vararg actions: String, patch: Humans.(Int) -> Unit = {}) = person(town.home, town) {
        home[it] = town.home
        trait(it, Trait.CURIOSITY, 0f)
        learnTo(it, *actions)
        patch(it)
    }

    private fun SimState.purpose(slot: Int) = Purpose.entries.getOrNull(humans.purpose[slot].toInt())

    private fun SimState.actionOf(slot: Int) = shippedTree.actions.getOrNull(humans.action[slot].toInt())?.id

    @Test
    fun `each person plans every third day, by their slot`() {
        val s = calm { town -> repeat(3) { settler(town, "calculate") { slot -> trait(slot, Trait.CURIOSITY, 1f) } } }
        val v = Village(s, Mode.STUDY to FakeRule(), ctx = wet(s))
        v.days(1)
        assertTrue((0..2).all { s.purpose(it) == Purpose.STUDY }, "without a plan they make one at once")
        val planned = List(3) { ArrayList<Int>() }
        repeat(12) {
            // A plan that makes no sense lasts until they plan again
            for (slot in 0..2) s.humans.busy(slot, Purpose.POWER, "calculate", s.tile(16, 16))
            v.days(1)
            for (slot in 0..2) if (s.purpose(slot) == Purpose.STUDY) planned[slot] += s.tick - 1
        }
        assertEquals(listOf(listOf(3, 6, 9, 12), listOf(1, 4, 7, 10), listOf(2, 5, 8, 11)), planned)
    }

    @Test
    fun `a need that passes 70 makes them plan at once`() {
        fun purposeWith(need: Need, value: Float): Purpose? {
            val s = calm { town -> settler(town) }
            s.grow(s.addPlant(edible = 8f), s.tile(16, 16), 80)
            s.settlements[0].stock.fill(0f)
            s.tick = 1
            s.humans.busy(0, Purpose.POWER, target = s.tile(16, 16))
            s.humans.need(0, need, value)
            Village(s, ctx = makeContext(state = s)).days(1)
            return s.purpose(0)
        }
        assertEquals(Purpose.POWER, purposeWith(Need.HUNGER, 69f))
        assertEquals(Purpose.FOOD, purposeWith(Need.HUNGER, 70f))
    }

    @Test
    fun `whoever is hurt plans at once`() {
        val s = calm { town -> settler(town, "calculate") { slot -> trait(slot, Trait.CURIOSITY, 1f) } }
        s.tick = 1
        s.humans.busy(0, Purpose.POWER, "calculate", s.tile(16, 16))
        s.humans.hurt(0, DeathCause.ACCIDENT, 5f)
        Village(s, Mode.STUDY to FakeRule(), ctx = wet(s)).days(1)
        assertEquals(Purpose.STUDY, s.purpose(0))
    }

    @Test
    fun `an action that cannot go on ends, and they plan at once`() {
        val s = calm { town -> settler(town, "calculate", "cut") { slot -> trait(slot, Trait.CURIOSITY, 0.1f) } }
        s.tick = 1
        val study = FakeRule()
        val craft = FakeRule()
        val ctx = wet(s)
        ctx.resources.distances[ResourceTag.SHARP_STONE] = 1
        val v = Village(s, Mode.STUDY to study, Mode.CRAFT to craft, ctx = ctx)
        s.humans.busy(0, Purpose.STUDY, "calculate", s.tile(16, 16))
        v.days(1)
        assertEquals(1, study.worked.size)
        study.can = { _, _ -> false }
        v.days(1)
        assertEquals("cut", craft.worked.single().action)
        assertEquals(1, study.worked.size)

        s.tick = 4
        ctx.resources.distances.remove(ResourceTag.SHARP_STONE)
        v.days(1)
        assertEquals(1, craft.worked.size, "no stone within reach any more")
    }

    @Test
    fun `utility is need times worth, so food comes before shelter and shelter before study`() {
        fun first(vararg given: String, food: Float, home: Boolean): String? {
            val s = calm { town ->
                settler(town, *given) { slot ->
                    trait(slot, Trait.CURIOSITY, 1f)
                    if (!home) this.home[slot] = -1
                }
                town.stock[Good.FOOD.ordinal] = food
            }
            val ctx = wet(s)
            ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
            val rules = listOf(Mode.HARVEST_ANIMAL, Mode.BUILD_HOME, Mode.STUDY).map { it to FakeRule() }.toTypedArray()
            Village(s, *rules, ctx = ctx).days(1)
            return s.actionOf(0)
        }
        val all = arrayOf("hunt", "buildHut", "calculate")
        assertEquals("hunt", first(*all, food = 5f, home = false))
        assertEquals("buildHut", first(*all, food = 1000f, home = false))
        assertEquals("calculate", first(*all, food = 1000f, home = true))
        assertEquals("calculate", first("calculate", food = 1000f, home = true))
    }

    @Test
    fun `of the actions for a purpose they take the one with the highest effect that can be done`() {
        val s = calm { town ->
            settler(town, "calculate", "observeSmall", "reason") { slot -> trait(slot, Trait.CURIOSITY, 1f) }
        }
        // Tiers 2, 5 and 3
        val ctx = wet(s)
        fun choice(rule: FakeRule): String? {
            s.humans.purpose[0] = -1
            Village(s, Mode.STUDY to rule, ctx = ctx).days(1)
            return s.actionOf(0)
        }
        val able = listOf("observeSmall", "reason", "calculate").filter { canDo(s, 0, action(it), ctx) }
        assertEquals(able.maxBy { effect(s, 0, action(it)) }, choice(FakeRule()))

        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        assertEquals("observeSmall", choice(FakeRule()))
        s.humans.learnTo(0, "calculate", skill = 100)
        s.humans.learnTo(0, "observeSmall", skill = 0)
        assertEquals("calculate", choice(FakeRule()), "2 x 1.5 against 3.5 x 0.5")
    }

    @Test
    fun `people of equal skill do not all choose the same work`() {
        val s =
            calm { town ->
                repeat(60) { settler(town, "calculate", "measure", "survey", "watchSky") { slot -> trait(slot, Trait.CURIOSITY, 1f) } }
            }
        val ctx = wet(s)
        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        Village(s, Mode.STUDY to FakeRule(), ctx = ctx).days(1)
        val chosen = (0 until 60).groupingBy { s.actionOf(it) }.eachCount()
        assertEquals(4, chosen.size, "$chosen")
        assertTrue(chosen.values.all { it >= 5 }, "$chosen")
    }

    @Test
    fun `the skilled stay with their trade`() {
        fun studies(skill: Int): Int {
            val s = calm { town ->
                repeat(300) {
                    settler(town) { slot ->
                        trait(slot, Trait.CURIOSITY, 0.6f)
                        learnTo(slot, "calculate", skill = skill)
                        learnTo(slot, "write", skill = 0)
                    }
                }
            }
            val ctx = wet(s)
            ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
            Village(s, Mode.STUDY to FakeRule(), Mode.RECORD to FakeRule(), ctx = ctx).days(1)
            return (0 until 300).count { s.purpose(it) == Purpose.STUDY }
        }
        // Study 24 x 0.5 = 12, writing 30 x 0.4 = 12 and watching others make things 25 x 0.5 = 12.5, each with up to 5 more
        val unskilled = studies(0)
        assertTrue(unskilled in 60..130, "about a third, not $unskilled")
        assertEquals(300, studies(100), "12 x 1.5 is more than 12.5 + 5")
    }

    @Test
    fun `a purpose for which there is nothing to do is passed over`() {
        val s = calm { town -> settler(town, "calculate", "hunt") }
        s.settlements[0].stock[Good.FOOD.ordinal] = 5f
        s.humans.trait(0, Trait.CURIOSITY, 0.5f)
        val hunt = FakeRule(can = { _, _ -> false })
        val v = Village(s, Mode.STUDY to FakeRule(), Mode.HARVEST_ANIMAL to hunt, ctx = wet(s))
        v.days(1)
        assertEquals("calculate", s.actionOf(0), "no game, and nothing to gather")
        hunt.can = { _, _ -> true }
        hunt.where = { _, _ -> -1 }
        s.humans.purpose[0] = -1
        v.days(1)
        assertEquals("calculate", s.actionOf(0))
    }

    @Test
    fun `a place with memories below -100 is no target`() {
        val s = calm { town -> settler(town, "calculate") { slot -> trait(slot, Trait.CURIOSITY, 1f) } }
        val place = s.tile(18, 16)
        val rule = FakeRule(where = { _, _ -> place })
        val v = Village(s, Mode.STUDY to rule, ctx = wet(s))
        v.parts.feelings[place] = -101f
        v.days(1)
        assertEquals(0, rule.worked.size)
        v.parts.feelings[place] = -100f
        s.humans.purpose[0] = -1
        s.humans.tile[0] = s.tile(16, 16)
        v.days(1)
        assertTrue(rule.worked.isNotEmpty())
    }

    @Test
    fun `a pregnant woman and the mother of a child under 5 stay within 5 tiles of home`() {
        fun works(away: Int, patch: SimState.(Settlement) -> Unit): Boolean {
            val s = calm { town ->
                settler(town, "calculate") { slot -> trait(slot, Trait.CURIOSITY, 1f) }
                patch(town)
            }
            val rule = FakeRule(where = { state, _ -> state.tile(16 + away, 16) })
            Village(s, Mode.STUDY to rule, ctx = wet(s)).days(4) { it.humans.needs.fill(0f) }
            return rule.worked.any { it.slot == 0 }
        }
        fun SimState.child(town: Settlement, years: Float) = settler(town) { slot ->
            age(slot, years)
            mother[slot] = id[0]
        }
        assertTrue(works(6) { })
        assertTrue(works(5) { child(it, 4.9f) })
        assertTrue(!works(6) { child(it, 4.9f) })
        assertTrue(works(6) { child(it, 5f + 10f / YEAR) })
        assertTrue(!works(6) { humans.dueTick[0] = 100 })
    }

    @Test
    fun `a day of work counts, practises, and gets the effect times what the body can do`() {
        val s = calm { town ->
            settler(town, "cut", "calculate")
            // Two nodes that improve cutting
            humans.learn(0, "metal-tools", "iron-tools")
        }
        s.tick = 1
        s.humans.busy(0, Purpose.MAKE, "cut", s.tile(16, 16))
        val rule = FakeRule()
        val ctx = wet(s)
        ctx.resources.distances[ResourceTag.SHARP_STONE] = 1
        val v = Village(s, Mode.CRAFT to rule, ctx = ctx)
        v.days(1)
        assertEquals(effect(s, 0, action("cut")), rule.worked.single().e, 1e-4f)
        assertEquals(1, s.humans.did(0, day("cut")))
        assertEquals(day("cut"), s.humans.doing[0].toInt())
        val nodes = listOf("sharp-stone" to 1f, "metal-tools" to 0.5f, "iron-tools" to 0.5f).map {
            shippedTree.node(it.first).index to
                it.second
        }
        assertEquals(nodes.toSet(), v.parts.practised.map { it.second to it.third }.toSet())
    }

    private fun output(id: String, patch: SimState.(Settlement) -> Unit): Float {
        val a = action(id)
        val s = calm { town ->
            settler(town, id)
            patch(town)
        }
        s.tick = 1
        s.humans.busy(0, a.serves, id, s.tile(16, 16))
        val ctx = wet(s)
        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        val rule = FakeRule()
        Village(s, a.mode to rule, ctx = ctx).days(1)
        return rule.worked.single().e / effect(s, 0, a)
    }

    @Test
    fun `output falls with age for the body's work only, and by half when worn out or sick`() {
        assertEquals(1f, output("cut") { }, 1e-4f)
        assertEquals(0.5f, output("cut") { humans.age(0, 9f, 1) }, 1e-3f)
        assertEquals(0.75f, output("cut") { humans.age(0, 65f, 1) }, 1e-3f)
        assertEquals(0.5f, output("cut") { humans.age(0, 90f, 1) }, 1e-3f)
        assertEquals(0.3f, output("cut") { humans.age(0, 115f, 1) }, 1e-3f)
        assertEquals(1f, output("cut") { humans.age(0, 300f, 1).also { humans.soul[0] = 1 } }, 1e-3f)
        assertEquals(1f, output("calculate") { humans.age(0, 90f, 1) }, 1e-4f)
        assertEquals(0.5f, output("calculate") { humans.need(0, Need.FATIGUE, 100f) }, 1e-4f)
        assertEquals(1f, output("calculate") { humans.need(0, Need.FATIGUE, 99f) }, 1e-4f)
        assertEquals(0.5f, output("calculate") { humans.infection[0] = 2 }, 1e-4f)
        assertEquals(1.1f, output("calculate") { it.aid[Aid.LIGHT.ordinal] = 0.1f }, 1e-4f)
    }

    @Test
    fun `clothes count as wearing hides, once a day and for everyone`() {
        val s = calm { town ->
            settler(town) { slot -> clothing[slot] = 1f }
            settler(town)
            settler(town, "wearHides") { slot -> clothing[slot] = 1f }
        }
        s.tick = 1
        s.humans.busy(2, Purpose.WARMTH, "wearHides", s.tile(16, 16))
        val ctx = wet(s)
        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        val rule = FakeRule()
        Village(s, Mode.INSULATE to rule, ctx = ctx).days(1)
        assertEquals(listOf(1, 0, 1), List(3) { s.humans.did(it, day("wearHides")) })
        assertEquals(1, rule.worked.size)
        assertEquals(day("wearHides"), s.humans.doing[2].toInt())
    }

    @Test
    fun `making and sheltering work mends the most worn home or wall`() {
        val s = calm { town -> settler(town, "cut") { slot -> home[slot] = -1 } }
        s.world.siteCondition[s.tile(16, 16)] = 90
        s.build(SiteType.WALL, s.tile(18, 16), condition = 40)
        s.build(SiteType.FIELD, s.tile(19, 16), condition = 10)
        s.tick = 1
        s.humans.busy(0, Purpose.MAKE, "cut", s.tile(16, 16))
        val ctx = wet(s)
        ctx.resources.distances[ResourceTag.SHARP_STONE] = 1
        Village(s, Mode.CRAFT to FakeRule(), ctx = ctx).days(1)
        val e = effect(s, 0, action("cut"))
        assertTrue(s.world.siteCondition[s.tile(18, 16)] - 40 in (5 * e).toInt()..(5 * e).toInt() + 1)
        assertEquals(90, s.world.siteCondition[s.tile(16, 16)].toInt())
        assertEquals(10, s.world.siteCondition[s.tile(19, 16)].toInt())
    }

    @Test
    fun `did stops at 32,767`() {
        val s = calm { town -> settler(town, "cut") }
        s.tick = 1
        s.humans.busy(0, Purpose.MAKE, "cut", s.tile(16, 16))
        val width = 11 + shippedTree.actions.size
        s.humans.did[day("cut") % width] = Short.MAX_VALUE
        val ctx = wet(s)
        ctx.resources.distances[ResourceTag.SHARP_STONE] = 1
        Village(s, Mode.CRAFT to FakeRule(), ctx = ctx).days(1)
        assertEquals(32_767, s.humans.did(0, day("cut")))
    }

    @Test
    fun `a small child who could teach goes with its mother when the band leaves`() {
        val s = peopleState(64)
        val town = s.contentTown(s.tile(40, 10))
        val left = s.tile(10, 10)
        val mother = s.person(left, town)
        val child = s.person(left, town) {
            age(it, 3f)
            this.mother[it] = id[mother]
            learnTo(it, "signal")
        }
        // Someone to teach, who belongs to nobody and stays
        s.person(left)
        s.humans.busy(mother, Purpose.TRAVEL, target = town.home)
        val ctx = wet(s)
        ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
        val talk = FakeRule()
        val v = Village(s, Mode.TALK to talk, ctx = ctx)

        v.days(1) { it.humans.needs.fill(0f) }
        assertEquals(s.tile(14, 10), s.humans.tile[mother])
        assertEquals(s.humans.tile[mother], s.humans.tile[child])
        assertEquals(0, talk.worked.count { it.slot == child })
    }

    @Test
    fun `a child under 6 does no work but may teach what it can say`() {
        fun act(years: Float, vararg given: String): List<String> {
            val s = calm { town ->
                settler(town, *given) { slot -> age(slot, years) }
                settler(town)
            }
            val ctx = wet(s)
            ResourceTag.entries.forEach { ctx.resources.distances[it] = 1 }
            val talk = FakeRule()
            val craft = FakeRule()
            Village(s, Mode.TALK to talk, Mode.CRAFT to craft, ctx = ctx).days(3) { it.humans.needs.fill(0f) }
            return (talk.worked + craft.worked).filter { it.slot == 0 }.map { it.action }.distinct()
        }
        assertEquals(emptyList<String>(), act(4f))
        assertEquals(listOf("signal"), act(4f, "signal", "cut"))
        assertEquals(emptyList<String>(), act(1.5f, "talk", "signal", "cut"))
        assertEquals(listOf("cut"), act(7f, "cut"))
    }

    @Test
    fun `a Perpetual of 12 dreams of an old home within 40 tiles and goes there`() {
        fun goes(away: Int, soul: Int = 5, years: Float = 20f): Boolean {
            val s = peopleState(64) { setAir { copy(warmth = 7f) } }
            val town = s.contentTown(s.tile(5, 5))
            val slot = s.person(town.home, town) {
                home[it] = town.home
                this.soul[it] = soul
                age(it, years)
                trait(it, Trait.CURIOSITY, 0f)
            }
            val v = Village(s, ctx = wet(s))
            v.parts.dream = s.tile(5 + away, 5)
            v.days(1)
            return s.humans.target[slot] == s.tile(5 + away, 5)
        }
        assertTrue(goes(40))
        assertTrue(!goes(41))
        assertTrue(!goes(40, soul = -1))
        assertTrue(!goes(40, years = 11f))
    }

    @Test
    fun `the doing of yesterday stays until a person's turn, and nobody is left out`() {
        val s = calm { town -> repeat(5) { settler(town) } }
        s.humans.doing.fill(Instinct.EAT.ordinal.toShort())
        s.humans.awayUntil[3] = 100
        s.humans.health[4] = 0f
        val v = Village(s, ctx = wet(s))
        v.days(1)
        assertEquals(-1, s.humans.doing[3].toInt())
        assertEquals(-1, s.humans.doing[4].toInt())
        assertEquals("behaviour", v.behaviour.name)
    }
}
