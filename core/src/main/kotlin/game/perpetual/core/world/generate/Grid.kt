package game.perpetual.core.world

/** Calls [action] for each of the up to 8 tiles around [tile]. */
internal inline fun forEachNeighbour(side: Int, tile: Int, action: (Int) -> Unit) {
    val x = tile % side
    val y = tile / side
    for (ny in maxOf(0, y - 1)..minOf(side - 1, y + 1)) {
        for (nx in maxOf(0, x - 1)..minOf(side - 1, x + 1)) {
            if (nx != x || ny != y) action(ny * side + nx)
        }
    }
}

internal fun onEdge(side: Int, tile: Int): Boolean =
    tile % side == 0 || tile % side == side - 1 || tile / side == 0 || tile / side == side - 1

/** For each tile the distance to the nearest tile for which [from] holds, `Int.MAX_VALUE` if there is none. */
internal fun distances(side: Int, from: (Int) -> Boolean): IntArray {
    val distance = IntArray(side * side) { Int.MAX_VALUE }
    val queue = IntArray(side * side)
    var tail = 0
    for (t in distance.indices) {
        if (from(t)) {
            distance[t] = 0
            queue[tail++] = t
        }
    }
    var head = 0
    while (head < tail) {
        val t = queue[head++]
        forEachNeighbour(side, t) { n ->
            if (distance[n] == Int.MAX_VALUE) {
                distance[n] = distance[t] + 1
                queue[tail++] = n
            }
        }
    }
    return distance
}
