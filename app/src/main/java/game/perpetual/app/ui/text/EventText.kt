package game.perpetual.app.ui.text

import android.annotation.SuppressLint
import android.content.res.Resources
import androidx.annotation.StringRes
import game.perpetual.app.R
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.DisasterKind
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.SimEvent

// The sentences of the chronicle and of memories (spec 10.13). `:core` sends kinds, keys and names; the words are here

/** A chronicle entry as a sentence. */
fun eventText(res: Resources, e: SimEvent): String {
    val who = e.actorName ?: res.getString(R.string.event_someone)
    val other = e.otherName ?: res.getString(R.string.event_someone)
    val text = when (e.kind) {
        EventKind.BIRTH -> res.getString(R.string.event_birth, who)

        EventKind.DEATH -> causeText(res, e.tag)?.let { res.getString(R.string.event_death, who, it) }
            ?: res.getString(R.string.event_death_plain, who)

        EventKind.REBIRTH -> e.otherName?.let { res.getString(R.string.event_rebirth, who, it) }
            ?: res.getString(R.string.event_rebirth_plain, who)

        EventKind.INJURY -> when {
            e.other >= 0 -> res.getString(R.string.event_injury_by, who, other)
            e.otherName != null -> res.getString(R.string.event_injury_animal, who, lowerFirst(e.otherName!!))
            e.tag == DeathCause.ACCIDENT.name -> res.getString(R.string.event_injury_accident, who)
            else -> res.getString(R.string.event_injury, who)
        }

        EventKind.DISCOVERY -> res.getString(R.string.event_discovery, who, knowledge(res, e.tag))

        EventKind.LESSON -> if (e.other >= 0) {
            res.getString(R.string.event_lesson, who, knowledge(res, e.tag), other)
        } else {
            res.getString(R.string.event_lesson_alone, who, knowledge(res, e.tag))
        }

        EventKind.GIFT -> res.getString(R.string.event_gift, who, knowledge(res, e.tag))

        EventKind.FIRST_SIGHT -> res.getString(R.string.event_first_sight, who, sight(res, e.tag))

        EventKind.JOURNEY -> res.getString(if (e.tag == null) R.string.event_journey else R.string.event_journey_voyage, who)

        EventKind.DISASTER -> res.getString(disasterText(e.tag))

        EventKind.PARTNERED -> res.getString(R.string.event_partnered, who, other)

        EventKind.RECORD_LOST -> res.getString(R.string.event_record_lost, knowledge(res, e.tag))

        EventKind.KNOWLEDGE_LOST -> res.getString(R.string.event_knowledge_lost, knowledge(res, e.tag))

        EventKind.KNOWLEDGE_DORMANT -> res.getString(R.string.event_knowledge_dormant, knowledge(res, e.tag))

        EventKind.SETTLEMENT_FOUNDED ->
            res.getString(R.string.event_founded, who, e.otherName ?: res.getString(R.string.event_a_settlement))

        EventKind.SETTLEMENT_ENDED -> res.getString(R.string.event_ended, e.otherName ?: res.getString(R.string.event_a_settlement))

        EventKind.EPIDEMIC -> res.getString(
            R.string.event_epidemic,
            e.tag ?: res.getString(R.string.event_a_sickness),
            e.otherName ?: res.getString(R.string.event_a_settlement),
        )

        EventKind.EXTINCTION -> res.getString(
            R.string.event_extinction,
            (e.otherName ?: e.tag)?.let(::lowerFirst) ?: res.getString(R.string.event_something),
        )

        EventKind.WORLD_EMPTY -> res.getString(R.string.event_world_empty)
    }
    return upperFirst(text)
}

/**
 * A memory as a sentence, in the words of the one who remembers, who is the actor. `other` and `otherName` are the other one in it.
 * A kind that makes no memory reads as its chronicle entry.
 */
fun memoryText(res: Resources, e: SimEvent): String {
    val other = e.otherName ?: res.getString(R.string.event_someone)
    val text = when (e.kind) {
        EventKind.BIRTH -> e.otherName?.let { res.getString(R.string.memory_birth, it) } ?: res.getString(R.string.memory_birth_plain)

        EventKind.DEATH -> deathMemory(res, e.tag, other)

        EventKind.REBIRTH -> res.getString(R.string.memory_rebirth)

        EventKind.INJURY -> when {
            e.other >= 0 -> res.getString(R.string.memory_injury_by, other)
            e.otherName != null -> res.getString(R.string.memory_injury_animal, lowerFirst(e.otherName!!))
            e.tag == DeathCause.ACCIDENT.name -> res.getString(R.string.memory_injury_accident)
            else -> res.getString(R.string.memory_injury)
        }

        EventKind.DISCOVERY -> res.getString(R.string.memory_discovery, knowledge(res, e.tag))

        EventKind.LESSON -> if (e.other >= 0) {
            res.getString(R.string.memory_lesson, knowledge(res, e.tag), other)
        } else {
            res.getString(R.string.memory_lesson_alone, knowledge(res, e.tag))
        }

        EventKind.GIFT -> res.getString(R.string.memory_gift, knowledge(res, e.tag))

        EventKind.FIRST_SIGHT -> res.getString(R.string.memory_first_sight, sight(res, e.tag))

        EventKind.JOURNEY -> res.getString(if (e.tag == null) R.string.memory_journey else R.string.memory_journey_voyage)

        EventKind.DISASTER -> res.getString(disasterMemory(e.tag))

        EventKind.PARTNERED -> res.getString(R.string.memory_partnered, other)

        EventKind.RECORD_LOST -> res.getString(R.string.memory_record_lost, knowledge(res, e.tag))

        EventKind.KNOWLEDGE_LOST -> res.getString(R.string.memory_knowledge_lost, knowledge(res, e.tag))

        EventKind.KNOWLEDGE_DORMANT, EventKind.SETTLEMENT_FOUNDED, EventKind.SETTLEMENT_ENDED, EventKind.EPIDEMIC,
        EventKind.EXTINCTION, EventKind.WORLD_EMPTY,
        -> eventText(res, e)
    }
    return upperFirst(text)
}

/** The tag is the cause, or `<BondKind>:<DeathCause>` for one who was close (spec 4.15). */
private fun deathMemory(res: Resources, tag: String?, who: String): String {
    val bond = tag?.substringBefore(':', "")?.let { name -> BondKind.entries.firstOrNull { it.name == name } }
    val cause = causeText(res, tag?.substringAfter(':'))
    if (cause == null) return res.getString(R.string.memory_death_plain, who)
    val sentence = when (bond) {
        BondKind.PARTNER -> R.string.memory_death_partner
        BondKind.CHILD -> R.string.memory_death_child
        BondKind.PARENT -> R.string.memory_death_parent
        BondKind.FRIEND -> R.string.memory_death_friend
        BondKind.RIVAL -> R.string.memory_death_rival
        null -> R.string.memory_death
    }
    return res.getString(sentence, who, cause)
}

/** "of hunger" and the like, or null for a tag that is no cause. */
private fun causeText(res: Resources, tag: String?): String? {
    val cause = DeathCause.entries.firstOrNull { it.name == tag } ?: return null
    return res.getString(
        when (cause) {
            DeathCause.HUNGER -> R.string.event_cause_hunger
            DeathCause.THIRST -> R.string.event_cause_thirst
            DeathCause.COLD -> R.string.event_cause_cold
            DeathCause.HEAT -> R.string.event_cause_heat
            DeathCause.POISON -> R.string.event_cause_poison
            DeathCause.SUFFOCATION -> R.string.event_cause_suffocation
            DeathCause.DISEASE -> R.string.event_cause_disease
            DeathCause.ACCIDENT -> R.string.event_cause_accident
            DeathCause.VIOLENCE -> R.string.event_cause_violence
            DeathCause.CHILDBIRTH -> R.string.event_cause_childbirth
            DeathCause.AGE -> R.string.event_cause_age
            DeathCause.GOD -> R.string.event_cause_god
        },
    )
}

@StringRes
private fun disasterText(tag: String?): Int = when (DisasterKind.entries.firstOrNull { it.name == tag }) {
    DisasterKind.STORM -> R.string.event_disaster_storm
    DisasterKind.DROUGHT -> R.string.event_disaster_drought
    DisasterKind.FLOOD -> R.string.event_disaster_flood
    DisasterKind.FIRE -> R.string.event_disaster_fire
    DisasterKind.DISEASE -> R.string.event_disaster_disease
    DisasterKind.CALM -> R.string.event_disaster_calm
    null -> R.string.event_disaster
}

@StringRes
private fun disasterMemory(tag: String?): Int = when (DisasterKind.entries.firstOrNull { it.name == tag }) {
    DisasterKind.STORM -> R.string.memory_disaster_storm
    DisasterKind.DROUGHT -> R.string.memory_disaster_drought
    DisasterKind.FLOOD -> R.string.memory_disaster_flood
    DisasterKind.FIRE -> R.string.memory_disaster_fire
    DisasterKind.DISEASE -> R.string.memory_disaster_disease
    DisasterKind.CALM -> R.string.memory_disaster_calm
    null -> R.string.memory_disaster
}

/** The name of a node of the tech tree. [fallback] is the data file's name, for one that `tree.xml` does not hold yet. */
fun nodeName(res: Resources, id: String, fallback: String = id.replace('-', ' ')): String =
    named(res, "node_" + id.replace('-', '_'), fallback)

/** What somebody who does this action does. */
fun actionName(res: Resources, id: String): String = named(res, "action_$id", id)

/** What somebody who saw this phenomenon saw. */
fun phenomenonName(res: Resources, id: String): String = named(res, "phenomenon_$id", id)

// `res/raw/keep.xml` keeps these strings, which nothing refers to by their R id
@SuppressLint("DiscouragedApi")
private fun named(res: Resources, name: String, fallback: String): String {
    val id = res.getIdentifier(name, "string", res.getResourcePackageName(R.string.app_name))
    return if (id == 0) fallback else res.getString(id)
}

/** A node's name inside a sentence: "make fire", but "DNA structure" and "X-rays" as they are. */
private fun knowledge(res: Resources, tag: String?): String =
    if (tag == null) res.getString(R.string.event_something) else lowerFirst(nodeName(res, tag))

private fun sight(res: Resources, tag: String?): String =
    if (tag == null) res.getString(R.string.event_something) else phenomenonName(res, tag)

private fun lowerFirst(name: String): String =
    if (name.length > 1 && name[1].isLowerCase()) name.replaceFirstChar(Char::lowercaseChar) else name

private fun upperFirst(text: String): String = text.replaceFirstChar(Char::uppercaseChar)
