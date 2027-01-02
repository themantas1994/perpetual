package game.perpetual.core.behaviour.craft

import game.perpetual.core.behaviour.landSpeedFactor
import game.perpetual.core.behaviour.waterRange
import game.perpetual.core.behaviour.waterSpeed
import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TileIndex
import game.perpetual.core.engine.createRng
import game.perpetual.core.fixtures.FakeSigns
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The three travel functions look at what is in reach themselves: they must answer as `canDo` would, action by action. */
class TravelReachTest {
    /** Resources at a distance of its own from every tile, and a count of the looks. */
    private class Scattered(tiles: Int, rng: Rng) : ResourceIndex {
        private val away = Array(ResourceTag.entries.size) { IntArray(tiles) { if (rng.chance(0.5f)) rng.int(8) else 8 + rng.int(200) } }
        var looks = 0

        override fun distance(tag: ResourceTag, tile: TileIndex): Int = away[tag.ordinal][tile]

        override fun mask(tile: TileIndex, reach: Int): Int {
            looks++
            var mask = 0
            for (tag in away.indices) if (away[tag][tile] <= reach) mask = mask or (1 shl tag)
            return mask
        }

        override fun rebuild(state: SimState) = Unit

        override fun rebuildNear(state: SimState, tiles: IntArray) = Unit

        override fun restore(state: SimState) = Unit
    }

    /** `canDo` as spec 4.7 and 5.5 give it, worked out tag by tag. */
    private class BySpec(val base: FakeCraftParts = FakeCraftParts()) : CraftParts by base {
        var reach = 5
        var asked = 0
        var reaches = 0

        override fun reachOf(s: SimState, slot: Int): Int {
            reaches++
            return reach
        }

        override fun canDo(s: SimState, slot: Int, a: ActionDef, ctx: SimContext): Boolean {
            asked++
            val h = s.humans
            val node = s.tree.nodes[a.givenBy]
            if (!s.knowsNode(slot, a.givenBy) || h.health[slot] <= 0f || h.awayUntil[slot] > s.tick) return false
            if (s.tick - h.bornTick[slot] < node.minAge * 365) return false
            val side = s.world.side
            val here = h.tile[slot]
            val home = s.settlement(h.settlement[slot])?.home
            val near = home != null && maxOf(Math.abs(here % side - home % side), Math.abs(here / side - home / side)) <= 5
            return node.needs.all { group ->
                ResourceTag.entries.any { tag ->
                    group and (1 shl tag.ordinal) != 0 &&
                        (ctx.resources.distance(tag, here) <= reach || (near && ctx.resources.distance(tag, home!!) <= reach))
                }
            }
        }
    }

    @Test
    fun `travel answers as canDo would, looking the tags up once a call`() {
        val kit = CraftKit()
        val rng = createRng(7, Stream.WORLD_GEN)
        val scattered = Scattered(kit.s.world.tiles, rng)
        val ctx = object : SimContext {
            override val signs = FakeSigns()
            override val resources = scattered
            override val events = kit.s.events

            override fun rng(stream: Stream) = rng
        }
        val parts = BySpec()
        val travel = kit.s.tree.actions.filter { it.mode == Mode.MOVE_FAST || it.mode == Mode.CROSS_WATER }
        val faster = travel.filter { it.mode == Mode.MOVE_FAST && it.id != "navigate" && it.id != "map" }
        val vessels = travel.filter { it.mode == Mode.CROSS_WATER }
        travel.forEachIndexed { i, a -> parts.base.effects[a.id] = 1f + i }
        val far = mapOf("raft" to 3, "paddle" to 3, "sail" to 15, "buildBoat" to 15, "buildShip" to 60)
        val reaches = intArrayOf(5, 10, 25, 60)
        val slot = kit.person()
        val h = kit.s.humans
        var riding = 0
        var sailing = 0
        var walking = 0
        repeat(4000) {
            h.tile[slot] = rng.int(kit.s.world.tiles)
            h.settlement[slot] = if (rng.chance(0.7f)) kit.town.id else -1
            if (rng.chance(0.5f)) h.tile[slot] = kit.tile(16 + rng.int(13) - 6, 16 + rng.int(13) - 6)
            h.bornTick[slot] = kit.s.tick - rng.int(30 * 365)
            h.health[slot] = if (rng.chance(0.05f)) 0f else 100f
            h.awayUntil[slot] = if (rng.chance(0.05f)) kit.s.tick + 5 else 0
            parts.reach = reaches[rng.int(reaches.size)]
            for (word in 0 until 6) h.known[slot * 6 + word] = 0L
            for (a in travel) if (rng.chance(0.15f)) kit.s.learnNode(slot, a.givenBy)

            var best = 0f
            var speed = 0f
            var range = 0
            for (a in faster) if (parts.canDo(kit.s, slot, a, ctx)) best = maxOf(best, parts.effect(kit.s, slot, a))
            for (a in vessels) {
                if (!parts.canDo(kit.s, slot, a, ctx)) continue
                speed = maxOf(speed, parts.effect(kit.s, slot, a))
                range = maxOf(range, far[a.id] ?: kit.s.world.side)
            }

            fun <T> once(call: () -> T): T {
                parts.asked = 0
                parts.reaches = 0
                scattered.looks = 0
                return call().also {
                    assertEquals(0, parts.asked, "canDo asked")
                    assertTrue(parts.reaches <= 1 && scattered.looks <= 2) { "${parts.reaches} reaches, ${scattered.looks} looks" }
                }
            }
            assertEquals(1 + 0.5f * best, once { landSpeedFactor(kit.s, slot, ctx, parts) }, 1e-4f)
            assertEquals(6f * Math.sqrt(speed.toDouble()).toFloat(), once { waterSpeed(kit.s, slot, ctx, parts) }, 1e-4f)
            assertEquals(range, once { waterRange(kit.s, slot, ctx, parts) })
            if (best > 0f) riding++
            if (range > 0) sailing++
            if (best == 0f && range == 0) walking++
        }
        assertTrue(riding > 100 && sailing > 100 && walking > 100) { "$riding ride, $sailing sail, $walking walk" }
    }

    @Test
    fun `who knows no vehicle or vessel looks nothing up`() {
        val kit = CraftKit()
        val parts = BySpec()
        val walker = kit.person()
        assertEquals(1f, landSpeedFactor(kit.s, walker, kit.ctx, parts))
        assertEquals(0f, waterSpeed(kit.s, walker, kit.ctx, parts))
        assertEquals(0, waterRange(kit.s, walker, kit.ctx, parts))
        assertEquals(0, parts.reaches + parts.asked)
    }
}
