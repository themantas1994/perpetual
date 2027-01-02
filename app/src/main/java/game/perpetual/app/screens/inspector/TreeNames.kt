package game.perpetual.app.screens.inspector

import android.annotation.SuppressLint
import android.content.Context
import game.perpetual.core.contracts.SimState

/** The nodes of the world's tree, in its order. */
internal class Nodes(val ids: List<String>, val names: List<String>) {
    fun index(id: String): Int = ids.indexOf(id)

    companion object {
        val NONE = Nodes(emptyList(), emptyList())

        fun of(s: SimState) = Nodes(s.tree.nodes.map { it.id }, s.tree.nodes.map { it.name })
    }
}

/**
 * The strings `node_<id>`, `action_<id>` and `phenomenon_<id>` (spec 10.13), hyphens as underscores. A node without one keeps
 * its name in the data, the others their id as words. Looked up by name, because there are several hundred.
 */
internal class TreeNames(private val context: Context, private val nodes: Nodes) : Names {
    @SuppressLint("DiscouragedApi")
    private fun find(name: String): String? {
        val id = context.resources.getIdentifier(name.replace('-', '_'), "string", context.packageName)
        return if (id == 0) null else context.getString(id)
    }

    override fun node(id: String): String = find("node_$id") ?: nodes.names.getOrNull(nodes.index(id)) ?: Names.plain(id)

    override fun action(id: String): String = find("action_$id") ?: Names.plain(id)

    override fun phenomenon(id: String): String = find("phenomenon_$id") ?: Names.plain(id)
}
