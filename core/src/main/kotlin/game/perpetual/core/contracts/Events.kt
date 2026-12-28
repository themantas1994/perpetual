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

/** Something that happened. The names are kept because they outlive the people. */
class SimEvent(
    val tick: Tick,
    val kind: EventKind,
    val actor: Int = -1,
    val other: Int = -1,
    val tile: TileIndex = -1,
    val tag: String? = null,
    val actorName: String? = null,
    val otherName: String? = null,
)
