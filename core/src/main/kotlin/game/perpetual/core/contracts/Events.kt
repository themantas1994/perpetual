package game.perpetual.core.contracts

enum class EventKind {
    BIRTH,
    DEATH,
    REBIRTH,
    INJURY,
    DISCOVERY,
    LESSON,
    GIFT,
    FIRST_SIGHT,
    JOURNEY,
    DISASTER,
    PARTNERED,
    RECORD_LOST,
    KNOWLEDGE_LOST,
    KNOWLEDGE_DORMANT,
    SETTLEMENT_FOUNDED,
    SETTLEMENT_ENDED,
    EPIDEMIC,
    EXTINCTION,
    WORLD_EMPTY,
}

/** Something that happened (spec 13.4). The names are there because they outlive the people. [keep] sends it to the chronicle. */
class SimEvent(
    val tick: Tick,
    val kind: EventKind,
    val actor: Int = -1,
    val other: Int = -1,
    val tile: TileIndex = -1,
    val tag: String? = null,
    val actorName: String? = null,
    val otherName: String? = null,
    val keep: Boolean = false,
)

/** Births, and deaths by [DeathCause] ordinal, in one year. */
class YearCount(var births: Int = 0, val deaths: IntArray = IntArray(DeathCause.entries.size))
