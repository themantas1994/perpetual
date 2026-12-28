package game.perpetual.core.save

import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.TechTree

/**
 * Where the nodes and actions of a file are in the tree of this game. They are matched by id, so a save outlives changes of the
 * tree (spec 9.7). What the tree no longer has is dropped and named in [report].
 */
internal class IdMatch(fileNodes: List<String>, fileActions: List<String>, val tree: TechTree) {
    /** For each node of the file its index in the tree, -1 if the tree has no such node. */
    val nodes: IntArray = match(fileNodes, tree.nodes.associate { it.id to it.index })

    /** As [nodes], for actions. */
    val actions: IntArray = match(fileActions, tree.actions.associate { it.id to it.index })

    val report: List<String> =
        fileNodes.filterIndexed { i, _ -> nodes[i] < 0 }.map { "node:$it" } +
            fileActions.filterIndexed { i, _ -> actions[i] < 0 }.map { "action:$it" }

    private fun match(file: List<String>, now: Map<String, Int>): IntArray {
        if (file.toSet().size != file.size) damaged()
        return IntArray(file.size) { now[file[it]] ?: -1 }
    }

    /** An index in the file, -1 for none, as an index in the tree. */
    fun action(inFile: Int): Int = when (inFile) {
        -1 -> -1
        else -> actions.getOrNull(inFile) ?: damaged()
    }

    /** The same for an index into `did`: the instincts, then the actions. */
    fun deed(inFile: Int): Int {
        if (inFile < INSTINCTS) return if (inFile >= -1) inFile else damaged()
        val now = action(inFile - INSTINCTS)
        return if (now < 0) -1 else INSTINCTS + now
    }

    /** A set of nodes, written as [KNOWN_LONGS] numbers, into those from [start] in [into]. */
    fun readSet(source: ChunkSource, into: LongArray, start: Int) {
        for (word in 0 until KNOWN_LONGS) {
            var bits = source.long()
            while (bits != 0L) {
                val node = nodes.getOrElse(word * Long.SIZE_BITS + bits.countTrailingZeroBits()) { -1 }
                if (node >= 0) into[start + node / Long.SIZE_BITS] = into[start + node / Long.SIZE_BITS] or (1L shl (node % Long.SIZE_BITS))
                bits = bits and (bits - 1)
            }
        }
    }

    /** One byte for each node of the file, into the nodes from [start] in [into]. */
    fun readPerNode(source: ChunkSource, into: ByteArray, start: Int) {
        for (node in nodes) {
            val value = source.byte()
            if (node >= 0) into[start + node] = value
        }
    }

    /** One short for each node of the file. */
    fun readPerNode(source: ChunkSource, into: ShortArray, start: Int) {
        for (node in nodes) {
            val value = source.short()
            if (node >= 0) into[start + node] = value
        }
    }

    /** One short for each instinct and then for each action of the file. */
    fun readPerDeed(source: ChunkSource, into: ShortArray, start: Int) {
        for (i in 0 until INSTINCTS) into[start + i] = source.short()
        for (action in actions) {
            val value = source.short()
            if (action >= 0) into[start + INSTINCTS + action] = value
        }
    }

    companion object {
        val INSTINCTS = Instinct.entries.size

        /** Numbers in a set of nodes: `Humans.known` and `Soul.known`. */
        const val KNOWN_LONGS = 6
    }
}
