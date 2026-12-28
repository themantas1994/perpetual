package game.perpetual.core.knowledge

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Counter
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import java.util.BitSet

object TreeLoader {
    /** Throws [TreeError] if the file breaks a rule of spec 5.1. */
    fun load(json: String): TechTree {
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: SerializationException) {
            throw TreeError(FILE, "not JSON: ${e.message}")
        }.asObject(FILE, "the file")
        val rawNodes = root.objects(FILE, "nodes")
        val rawActions = root.objects(FILE, "actions")
        if (rawNodes.size < MIN_NODES) throw TreeError(FILE, "${rawNodes.size} nodes, under $MIN_NODES")

        val nodeIds = rawNodes.map { it.text(FILE, "id") }
        val actionIds = rawActions.map { it.text(FILE, "id") }
        val nodeIndex = index(nodeIds)
        val actionIndex = index(actionIds)

        val drafts = rawNodes.mapIndexed { i, raw -> draft(nodeIds[i], raw, nodeIndex, actionIndex) }
        val order = order(drafts, nodeIds)

        val givenBy = IntArray(actionIds.size) { -1 }
        drafts.forEachIndexed { node, draft ->
            for (action in draft.gives) {
                if (givenBy[action] >= 0) {
                    throw TreeError(nodeIds[node], "'${actionIds[action]}' is given by two nodes, also by ${nodeIds[givenBy[action]]}")
                }
                givenBy[action] = node
            }
        }
        val actions = rawActions.mapIndexed { i, raw ->
            val id = actionIds[i]
            if (givenBy[i] < 0) throw TreeError(id, "action is given by no node")
            val serves = raw.text(id, "serves")
            val mode = raw.text(id, "mode")
            ActionDef(
                index = i,
                id = id,
                serves = purposes[serves] ?: throw TreeError(id, "unknown purpose '$serves'"),
                mode = modes[mode] ?: throw TreeError(id, "unknown mode '$mode'"),
                tier = raw.whole(id, "tier"),
                givenBy = givenBy[i],
            )
        }
        checkDid(drafts, order, givenBy, nodeIds, actionIds)

        val nodes = rawNodes.mapIndexed { i, raw -> node(i, nodeIds[i], raw, drafts[i]) }
        return TechTree(nodes, actions, phenomenonNames, root.whole(FILE, "version"))
    }

    /** The parts of a node that refer to other entries, already turned into indexes. */
    private class Draft(
        val knowledge: IntArray,
        val knowledgeAny: List<IntArray>,
        val exposure: List<Exposure>,
        val gives: IntArray,
        val improves: IntArray,
    )

    private fun index(ids: List<String>): Map<String, Int> {
        val index = mutableMapOf<String, Int>()
        ids.forEachIndexed { i, id -> if (index.put(id, i) != null) throw TreeError(id, "ids repeat") }
        return index
    }

    private fun draft(id: String, raw: JsonObject, nodes: Map<String, Int>, actions: Map<String, Int>): Draft {
        fun node(name: String) = nodes[name] ?: throw TreeError(id, "no node '$name'")

        fun action(name: String) = actions[name] ?: throw TreeError(id, "no action '$name'")

        val allows = raw.texts(id, "allows")
        if (allows.isEmpty()) throw TreeError(id, "allows nothing")
        val (better, new) = allows.partition { it.startsWith("+") }
        val exposure = raw.objects(id, "exposure")
        if (exposure.isEmpty()) throw TreeError(id, "has no exposure")
        return Draft(
            knowledge = raw.texts(id, "knowledge").map(::node).toIntArray(),
            knowledgeAny = raw.groups(id, "knowledgeAny").map { group -> group.map(::node).toIntArray() },
            exposure = exposure.map { exposure(id, it, actions) },
            gives = new.map(::action).toIntArray(),
            improves = better.map { action(it.removePrefix("+")) }.toIntArray(),
        )
    }

    private fun exposure(id: String, raw: JsonObject, actions: Map<String, Int>): Exposure {
        fun handled() = when (val how = raw.text(id, "how")) {
            "handled" -> true
            "seen" -> false
            else -> throw TreeError(id, "unknown way of meeting '$how'")
        }
        return when (val kind = raw.text(id, "kind")) {
            "material" -> {
                val min = raw.field(id, "min").asObject(id, "min")
                val unknown = min.keys.firstOrNull { it !in materialProperties }
                if (unknown != null) throw TreeError(id, "unknown material property '$unknown'")
                Exposure.MaterialSeen(handled(), min.keys.associateWith { min.number(id, it) })
            }

            "deposit" -> {
                val anyOf = raw.texts(id, "anyOf").map { deposits[it] ?: throw TreeError(id, "unknown deposit '$it'") }
                Exposure.DepositSeen(handled(), anyOf, raw.number(id, "min"))
            }

            "phenomenon" -> {
                val name = raw.text(id, "id")
                Exposure.PhenomenonSeen(phenomena[name] ?: throw TreeError(id, "unknown phenomenon '$name'"))
            }

            "experience" -> {
                val name = raw.text(id, "id")
                val atLeast = raw.whole(id, "atLeast")
                if (name.startsWith("did:")) {
                    val done = name.removePrefix("did:")
                    val index = instincts[done] ?: actions[done]?.let { instincts.size + it }
                    Exposure.Did(index ?: throw TreeError(id, "no action '$done'"), atLeast)
                } else {
                    Exposure.Experience(counters[name] ?: throw TreeError(id, "unknown experience '$name'"), atLeast)
                }
            }

            else -> throw TreeError(id, "unknown exposure kind '$kind'")
        }
    }

    /** Node indexes with every earlier node, of all alternatives too, before the nodes that need it. */
    private fun order(drafts: List<Draft>, ids: List<String>): IntArray {
        val earlier = drafts.map { draft -> (draft.knowledge.asList() + draft.knowledgeAny.flatMap { it.asList() }).distinct() }
        val later = List(drafts.size) { mutableListOf<Int>() }
        earlier.forEachIndexed { node, list -> list.forEach { later[it].add(node) } }
        val waiting = IntArray(drafts.size) { earlier[it].size }
        val order = drafts.indices.filter { waiting[it] == 0 }.toMutableList()
        var next = 0
        while (next < order.size) {
            for (node in later[order[next++]]) if (--waiting[node] == 0) order.add(node)
        }
        if (order.size < drafts.size) {
            // Every node left over waits for another one left over, so walking back from any of them reaches the cycle
            var node = waiting.indexOfFirst { it > 0 }
            val walked = mutableSetOf<Int>()
            while (walked.add(node)) node = earlier[node].first { waiting[it] > 0 }
            throw TreeError(ids[node], "is part of a cycle")
        }
        return order.toIntArray()
    }

    /** A `did:` exposure may only name an instinct or an action that a certain earlier node gives (spec 5.1). */
    private fun checkDid(drafts: List<Draft>, order: IntArray, givenBy: IntArray, nodeIds: List<String>, actionIds: List<String>) {
        val certain = arrayOfNulls<BitSet>(drafts.size)

        fun withItself(node: Int) = (certain[node]!!.clone() as BitSet).apply { set(node) }

        for (node in order) {
            val draft = drafts[node]
            val sure = BitSet(drafts.size)
            for (earlier in draft.knowledge) sure.or(withItself(earlier))
            for (group in draft.knowledgeAny) {
                sure.or(group.map(::withItself).reduce { shared, other -> shared.apply { and(other) } })
            }
            certain[node] = sure
            for (exposure in draft.exposure) {
                if (exposure !is Exposure.Did || exposure.index < instincts.size) continue
                val action = exposure.index - instincts.size
                if (!sure[givenBy[action]]) {
                    throw TreeError(nodeIds[node], "no certain earlier node gives '${actionIds[action]}'")
                }
            }
        }
    }

    private fun node(index: Int, id: String, raw: JsonObject, draft: Draft): TechNode {
        val era = raw.text(id, "era")
        val needs = raw.groups(id, "needs").map { group ->
            group.fold(0) { mask, name -> mask or (1 shl (tags[name] ?: throw TreeError(id, "unknown tag '$name'"))) }
        }
        return TechNode(
            index = index,
            id = id,
            name = raw.text(id, "name"),
            era = eras[era] ?: throw TreeError(id, "unknown era '$era'"),
            knowledge = draft.knowledge,
            knowledgeAny = draft.knowledgeAny,
            exposure = draft.exposure,
            needs = needs.toIntArray(),
            gives = draft.gives,
            improves = draft.improves,
            visible = raw.primitive(id, "visible").takeUnless { it.isString }?.booleanOrNull
                ?: throw TreeError(id, "'visible' is not true or false"),
            minAge = raw.whole(id, "minAge"),
            dailyChance = raw.number(id, "dailyChance"),
        )
    }

    private fun JsonElement.asObject(id: String, what: String) = this as? JsonObject ?: throw TreeError(id, "'$what' is not an object")

    private fun JsonElement.asList(id: String, what: String) = this as? JsonArray ?: throw TreeError(id, "'$what' is not a list")

    private fun JsonElement.asText(id: String, what: String) =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw TreeError(id, "'$what' is not text")

    private fun JsonObject.field(id: String, key: String) = get(key) ?: throw TreeError(id, "'$key' is missing")

    private fun JsonObject.primitive(id: String, key: String) =
        field(id, key) as? JsonPrimitive ?: throw TreeError(id, "'$key' is not a single value")

    private fun JsonObject.text(id: String, key: String) = field(id, key).asText(id, key)

    private fun JsonObject.whole(id: String, key: String) =
        primitive(id, key).takeUnless { it.isString }?.intOrNull ?: throw TreeError(id, "'$key' is not a whole number")

    private fun JsonObject.number(id: String, key: String) =
        primitive(id, key).takeUnless { it.isString }?.floatOrNull ?: throw TreeError(id, "'$key' is not a number")

    private fun JsonObject.objects(id: String, key: String) = field(id, key).asList(id, key).map { it.asObject(id, key) }

    private fun JsonObject.texts(id: String, key: String) = field(id, key).asList(id, key).map { it.asText(id, key) }

    /** A list of lists, "from each inner list, any one": an empty inner list could never be met. */
    private fun JsonObject.groups(id: String, key: String) = field(id, key).asList(id, key).map { inner ->
        val group = inner.asList(id, key).map { it.asText(id, key) }
        if (group.isEmpty()) throw TreeError(id, "'$key' has an empty list")
        group
    }

    private const val MIN_NODES = 300

    /** Stands in [TreeError.nodeId] for a fault of the file as a whole. */
    private const val FILE = "tech-tree"

    /** `SHELTER_NATURAL` is written `shelterNatural` in the data file. */
    private fun camel(name: String) = name.lowercase().split('_').reduce { id, word -> id + word.replaceFirstChar(Char::uppercaseChar) }

    /** In this order an era is also the index into TIER of spec 4.8. */
    private val eras = listOf(
        "Stone",
        "Farming",
        "Early metal",
        "Iron and classical",
        "Medieval",
        "Early modern",
        "Industrial",
        "Electric",
        "Modern",
        "Frontier",
    ).withIndex().associate { it.value to it.index }

    private val phenomenonNames = Phenomenon.entries.map { camel(it.name) }
    private val phenomena = Phenomenon.entries.associate { camel(it.name) to it.ordinal }
    private val counters = Counter.entries.associate { camel(it.name) to it.ordinal }
    private val instincts = Instinct.entries.associate { camel(it.name) to it.ordinal }
    private val deposits = Deposit.entries.associateBy { camel(it.name) }
    private val purposes = Purpose.entries.associateBy { camel(it.name) }
    private val modes = Mode.entries.associateBy { it.name }
    private val tags = ResourceTag.entries.associate { it.key to it.ordinal }
    private val materialProperties = setOf("hardness", "edge", "fertility", "poison", "fuel")
}

class TreeError(val nodeId: String, val reason: String) : Exception("$nodeId: $reason")
