package game.perpetual.core.humans

import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Sex
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.Trait
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** T-HUM-5: fifty years of as much growth as there can be. Everyone is fed, fertile and paired, and some die each month. */
class CapTest {
    @Test
    fun `T-HUM-5 living and unborn stay at 10,000 or less for 50 years of growth, twins included`() {
        val life = Life(calmState(side = 64))
        val s = life.s
        val town = s.addSettlement()
        repeat(4000) { s.person(if (it % 2 == 0) Sex.F else Sex.M, 18 + it % 20, town.id) }
        val h = s.humans
        var most = 0
        var twins = 0
        var births = 0
        repeat(50 * 365) { day ->
            for (i in 0 until h.count) {
                h.needs.fill(0f, i * 5, i * 5 + 5)
                h.health[i] = 100f
                h.settlement[i] = town.id
                h.traits[i * 8 + Trait.FERTILITY.ordinal] = 1f
            }
            if (day % 30 == 0) {
                pairUp(life)
                repeat(10) { kill(s, h.id[(day + it * 97) % h.count], DeathCause.GOD, life.ctx, life.calls) }
                s.events.clear()
            }
            life.day()
            val all = h.count + s.unborn
            assertTrue(all <= Limits.MAX_HUMANS) { "day $day: ${h.count} living and ${s.unborn} unborn" }
            most = maxOf(most, all)
            if (day % 100 == 0) {
                assertEquals(s.carried(), s.unborn)
                twins += (0 until h.count).count { h.unborn[it].toInt() == 2 }
            }
            births += life.births().size
            life.events.clear()
        }
        assertTrue(most >= 9_900) { "only $most" }
        assertTrue(twins > 0)
        assertTrue(births > 10_000) { "$births births" }
    }

    /** Gives every adult without a partner one, if there is one to be had. */
    private fun pairUp(life: Life) {
        val s = life.s
        val h = s.humans
        val free = Array(2) { ArrayList<Int>() }
        for (i in 0 until h.count) {
            if (s.tick - h.bornTick[i] < 18 * 365) continue
            val bonds = s.minds.getValue(h.id[i]).bonds
            bonds.removeIf { h.slotOf(it.other) < 0 }
            if (bonds.isEmpty()) free[h.sex[i].toInt()] += h.id[i]
        }
        for ((a, b) in free[0].zip(free[1])) {
            s.minds.getValue(a).bonds += Bond(b, BondKind.PARTNER, 60f)
            s.minds.getValue(b).bonds += Bond(a, BondKind.PARTNER, 60f)
        }
    }

    /** Every draw succeeds, so that a conception that can have twins has them. */
    private class Lucky(private val context: SimContext) : SimContext by context {
        override fun rng(stream: Stream): Rng = object : Rng by context.rng(stream) {
            override fun float() = 0f

            override fun chance(p: Float) = p > 0
        }
    }

    @Test
    fun `at 9,999 only one child can be conceived, twins count as two`() {
        for ((unborn, expected) in listOf(9_997 to 1, 9_996 to 2)) {
            val life = Life()
            val s = life.s
            s.unborn = unborn
            val woman = s.person(Sex.F)
            val man = s.person(Sex.M)
            conceive(s, s.slot(woman), man, Lucky(life.ctx), life.calls)
            assertEquals(expected, s.humans.unborn[s.slot(woman)].toInt())
            assertEquals(unborn + expected, s.unborn)
        }
    }
}
