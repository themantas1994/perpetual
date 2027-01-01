package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Stream
import game.perpetual.core.engine.createRng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The walk over blocks that looks for every good at once finds the same tile as a look at each one. */
class SourceSearchTest {
    @Test
    fun `the source found is the nearest tile of each good, the first in rows of the equally near`() {
        val rng = createRng(7, Stream.WORLD_GEN)
        repeat(40) { round ->
            val kit = CraftKit(side = 64)
            val goods = listOf(Good.IRON to Deposit.IRON, Good.TIN to Deposit.TIN, Good.COAL to Deposit.COAL)
            val places = goods.map { (_, deposit) ->
                val tiles = IntArray(1 + rng.int(6)) { rng.int(64 * 64) }
                kit.ground(0f, 2f, *tiles, deposits = mapOf(deposit to 5f))
                tiles
            }
            val home = kit.s.settlements[0].home
            val day = CraftDay()
            day.today(kit.s)
            for (reach in listOf(3, 9, 25, 64)) {
                for (g in goods.indices) {
                    val good = goods[g].first
                    val nearest = places[g]
                        // A later material may have been painted over this one
                        .filter { kit.s.world.materials[kit.s.world.material[it].toInt()].deposits[goods[g].second.ordinal] > 0f }
                        .filter { tilesBetween(64, home, it) <= reach }
                        .minWithOrNull(compareBy<Int> { tilesBetween(64, home, it) }.thenBy { it }) ?: -1
                    assertEquals(nearest, day.source(kit.s, 0, good.ordinal, reach), "round $round, $good within $reach")
                }
            }
        }
    }
}
