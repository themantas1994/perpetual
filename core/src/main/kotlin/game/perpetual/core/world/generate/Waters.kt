package game.perpetual.core.world

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.World

/** A new body with the chemistry that its kind has by default (spec 2.3), named after its kind and number. */
private fun World.newBody(kind: WaterKind): WaterBody {
    val name = kind.name.lowercase().replaceFirstChar { it.uppercase() } + " " + (bodies.count { it.kind == kind } + 1)
    val salt = if (kind == WaterKind.SEA) 8f else 0f
    val nourishment = if (kind == WaterKind.RIVER) 5f else 6f
    val body = WaterBody(bodies.size + 1, name, kind, salt, poison = 0f, acid = 1f, nourishment = nourishment, emptyDays = 0)
    bodies += body
    return body
}

private class Area(val tiles: IntArray, val first: Int, val atEdge: Boolean)

/**
 * Step 2 of spec 2.11: the lowest [seaLevel] share of the tiles is water, and each connected area of it is one body. If there
 * are more areas than [maxBodies], the smallest stay land.
 */
internal fun fillSeas(world: World, height: FloatArray, seaLevel: Float, maxBodies: Int) {
    val side = world.side
    val order = (0 until world.tiles).sortedWith { a, b -> if (height[a] != height[b]) height[a].compareTo(height[b]) else a - b }
    val low = BooleanArray(world.tiles)
    for (i in 0 until (seaLevel * world.tiles + 0.5f).toInt()) low[order[i]] = true

    val areas = ArrayList<Area>()
    val queue = IntArray(world.tiles)
    for (start in 0 until world.tiles) {
        if (!low[start]) continue
        low[start] = false
        queue[0] = start
        var head = 0
        var tail = 1
        var atEdge = false
        while (head < tail) {
            val t = queue[head++]
            if (onEdge(side, t)) atEdge = true
            forEachNeighbour(side, t) { n ->
                if (low[n]) {
                    low[n] = false
                    queue[tail++] = n
                }
            }
        }
        areas += Area(queue.copyOf(tail), start, atEdge)
    }

    val kept = areas.sortedWith { a, b -> if (a.tiles.size != b.tiles.size) b.tiles.size - a.tiles.size else a.first - b.first }
        .take(maxBodies)
        .sortedBy { it.first }
    for (area in kept) {
        val sea = area.atEdge && area.tiles.size >= GenerationRates.SEA_AT_LEAST
        val id = world.newBody(if (sea) WaterKind.SEA else WaterKind.LAKE).id.toByte()
        for (t in area.tiles) world.water[t] = id
    }
}

/** The sources of step 3 of spec 2.11: high land tiles, apart from each other. */
internal fun riverSources(world: World, height: FloatArray, rng: Rng): IntArray {
    val side = world.side
    val sorted = height.copyOf().apply { sort() }
    val bar = sorted[(world.tiles * (1 - GenerationRates.SOURCE_SHARE)).toInt()]
    val high = IntArray(world.tiles)
    var count = 0
    for (t in 0 until world.tiles) if (height[t] >= bar && world.water[t] == 0.toByte()) high[count++] = t

    val sources = IntArray(side / GenerationRates.SIDE_PER_RIVER)
    var found = 0
    while (found < sources.size && count > 0) {
        val pick = rng.int(count)
        val t = high[pick]
        high[pick] = high[--count]
        val apart = (0 until found).all { i ->
            val dx = t % side - sources[i] % side
            val dy = t / side - sources[i] / side
            maxOf(dx, -dx, dy, -dy) >= GenerationRates.SOURCE_SPACING
        }
        if (apart) sources[found++] = t
    }
    return sources.copyOf(found)
}

/**
 * One river of step 3 of spec 2.11. It moves to the lowest neighbour it has not been on until it is beside water or on the edge.
 * After 30 steps without getting lower than before, or with nowhere left to go, it ends as a lake of 9 tiles.
 */
internal fun riverFrom(world: World, height: FloatArray, source: Int) {
    if (world.water[source] != 0.toByte()) return
    val side = world.side
    val path = ArrayList<Int>()
    val visited = BooleanArray(world.tiles)
    var tile = source
    var lowest = height[source]
    var stuck = 0
    var joins: WaterBody? = null
    var endsInLake = false
    while (true) {
        path += tile
        visited[tile] = true
        var met = false
        var next = -1
        forEachNeighbour(side, tile) { n ->
            val id = world.water[n].toInt() and 0xFF
            if (id != 0) {
                met = true
                if (joins == null) joins = world.body(id)?.takeIf { it.kind == WaterKind.RIVER }
            } else if (!visited[n] && (next < 0 || height[n] < height[next])) {
                next = n
            }
        }
        if (met || onEdge(side, tile)) break
        if (next < 0 || stuck >= GenerationRates.STUCK_STEPS) {
            endsInLake = true
            break
        }
        if (height[next] < lowest) {
            lowest = height[next]
            stuck = 0
        } else {
            stuck++
        }
        tile = next
    }

    if (endsInLake && world.bodies.size < Limits.MAX_WATER_BODIES) {
        val lake = world.newBody(WaterKind.LAKE).id.toByte()
        val x = (tile % side).coerceIn(1, side - 2)
        val y = (tile / side).coerceIn(1, side - 2)
        for (ly in y - 1..y + 1) for (lx in x - 1..x + 1) if (world.water[ly * side + lx] == 0.toByte()) world.water[ly * side + lx] = lake
        path.removeAll { world.water[it] != 0.toByte() }
    }
    if (path.isEmpty()) return
    val river = joins ?: if (world.bodies.size < Limits.MAX_WATER_BODIES) world.newBody(WaterKind.RIVER) else return
    for (t in path) world.water[t] = river.id.toByte()
}
