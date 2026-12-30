package game.perpetual.core.behaviour.life

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Strain
import game.perpetual.core.fixtures.stateHash
import game.perpetual.core.world.DistanceResourceIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Keeping answers for the day changes nothing: a month in which every rule is at work goes the same with and without. Nothing hurts
 * anybody in the middle of a day here, as the order of the patients is taken once a day on purpose.
 */
class SameAnswersTest {
    /** Effects and reaches that differ from person to person. */
    private class Varied : LifeParts {
        override fun effect(s: SimState, slot: Int, a: ActionDef): Float = 0.6f + (slot % 5) * 0.9f

        override fun reachOf(s: SimState, slot: Int): Int = when (slot % 7) {
            0 -> 10
            1 -> 25
            else -> 5
        }

        override fun learn(s: SimState, slot: Int, node: Int, ctx: SimContext): Boolean {
            val at = slot * KNOWN_WORDS + node / Long.SIZE_BITS
            s.humans.known[at] = s.humans.known[at] or (1L shl (node % Long.SIZE_BITS))
            return true
        }

        override fun handle(s: SimState, slot: Int, tile: Int) = Unit

        override fun meet(s: SimState, a: Int, b: Int) = Unit

        override fun changeBond(s: SimState, a: Int, b: Int, by: Float) = game.perpetual.core.humans.changeBond(s, a, b, by)
    }

    private class Village(keeps: Boolean) {
        val kit = Kit(side = 48, seed = 3, keeps = keeps, others = Varied())
        val s = kit.s
        private val actions = s.tree.actions.filter { it.mode in kit.rules }
        private val resources = DistanceResourceIndex()

        /** What was answered, folded into one number. */
        var answers = 0L
            private set
        val useful = IntArray(Mode.entries.size)

        init {
            s.tick = 225
            val side = s.world.side
            val river = kit.water(kit.tile(4, 0))
            for (y in 0 until side) s.world.water[kit.tile(30, y)] = river.toByte()
            val sea = kit.water(kit.tile(2, 2), salt = 8f)
            for (t in listOf(kit.tile(17, 33), kit.tile(18, 33))) s.world.water[t] = sea.toByte()
            val grain = kit.plant(edible = 8f)
            val tree = kit.plant(woody = 9f, fibre = 7f)
            for (t in 0 until s.world.tiles) {
                if (s.world.water[t].toInt() != 0) continue
                if (t % 7 == 0) kit.grow(t, grain, 26)
                if (t % 11 == 3) kit.grow(t, tree, 14)
                if (t % 97 == 5) s.world.carrion[t] = 3
            }
            kit.ground(2f, 6f, kit.tile(20, 20), kit.tile(33, 26))
            kit.ground(1f, 1f, kit.tile(27, 27), kit.tile(21, 28), kit.tile(40, 40))
            kit.ground(4f, 2.5f, kit.tile(29, 21))
            s.world.taint[kit.tile(26, 22)] = 60
            s.world.taint[kit.tile(22, 26)] = 80
            s.world.fireDays[kit.tile(19, 19)] = 3

            val towns = listOf(kit.town, kit.town(kit.tile(33, 26)), kit.town(kit.tile(40, 6)))
            for (town in towns) {
                for (good in Good.entries) town.stock[good.ordinal] = if (good == Good.FOOD) 3000f else 30f
            }
            towns[1].stock[Good.TIN.ordinal] = 90f

            val deer = kit.animalSpecies(size = 5f, temper = 0f)
            val trout = kit.animalSpecies(size = 2f, temper = 0f, habitat = Habitat.WATER)
            for (i in 0 until 60) kit.animal(deer, kit.tile(14 + i % 23, 14 + i * 5 % 23))
            for (i in 0 until 20) kit.animal(trout, kit.tile(30, 10 + i))

            for (i in 0 until 90) {
                val town = towns[
                    if (i < 40) {
                        0
                    } else if (i < 70) {
                        1
                    } else {
                        2
                    },
                ]
                val slot = kit.person(of = town)
                s.humans.tile[slot] = town.home + (i % 5 - 2) + (i / 5 % 5 - 2) * side
                s.humans.soul[slot] = -1
                s.humans.bornTick[slot] = s.tick - (10 + i % 50) * 365
                for (a in actions) if (i % 9 != 0 || a.index % 2 == 0) kit.teachNode(slot, a.givenBy)
            }
            s.strains[0] = Strain(0, "Pox", Route.CONTACT, 0.1f, 0.1f, 10, 700, 0)
            resources.rebuild(s)
            night()
        }

        private fun night() {
            val h = s.humans
            for (slot in 0 until h.count) {
                if ((slot + s.tick) % 6 == 0) h.health[slot] = 55f + slot % 20
                if ((slot + s.tick) % 13 == 0) h.infection[slot] = 0
                if ((slot + s.tick) % 17 == 0) h.dueTick[slot] = s.tick + 12
                if ((slot + s.tick) % 4 == 0) h.clothing[slot] = 0f
            }
            s.world.taint[kit.tile(26, 22)] = 60
            s.world.air = s.world.airBase.copy(poison = 0.001f)
            resources.rebuild(s)
        }

        private fun ask(slot: Int, a: ActionDef): Boolean {
            val rule = checkNotNull(kit.rules[a.mode])
            val can = rule.canStart(s, slot, a, context)
            val target = rule.target(s, slot, a, context)
            answers = answers * 31 + (if (can) 1 else 0)
            answers = answers * 31 + target
            return can
        }

        /** The kit's streams and signs, with real distances. */
        private val context = object : SimContext by kit.ctx {
            override val resources: DistanceResourceIndex = this@Village.resources
        }

        fun day() {
            val count = s.humans.count
            for (slot in 0 until count) {
                if (slot % 3 == s.tick % 3) for (i in actions.indices) ask(slot, actions[i])
                for (turn in 0..1) {
                    val a = actions[(slot * 7 + s.tick * (turn + 1) + turn * 41) % actions.size]
                    if (ask(slot, a)) {
                        useful[a.mode.ordinal]++
                        checkNotNull(kit.rules[a.mode]).work(s, slot, a, Varied().effect(s, slot, a), context)
                    }
                }
            }
            kit.nextDay()
            night()
        }
    }

    @Test
    fun `30 days are the same with and without kept answers`() {
        val kept = Village(keeps = true)
        val fresh = Village(keeps = false)
        for (day in 1..30) {
            kept.day()
            fresh.day()
            assertEquals(fresh.answers, kept.answers, "answers of day $day")
            assertEquals(stateHash(fresh.s), stateHash(kept.s), "the world after day $day")
        }
        // Or the test would say little
        val idle = Mode.entries.subList(0, Mode.FORESEE.ordinal + 1).filter { kept.useful[it.ordinal] == 0 }
        assertTrue(idle.isEmpty(), "no work in $idle")
        val sites = SiteType.entries.filter { type -> kept.s.world.siteType.any { it.toInt() == type.ordinal } }
        val built = listOf(SiteType.FIELD, SiteType.HUT, SiteType.WELL, SiteType.CHANNEL, SiteType.STORE, SiteType.WALL, SiteType.HOSPITAL)
        assertTrue(sites.containsAll(built), "only $sites")
    }
}
