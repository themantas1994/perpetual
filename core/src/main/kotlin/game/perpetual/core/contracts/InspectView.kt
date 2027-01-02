package game.perpetual.core.contracts

/** Something that can be inspected. */
sealed interface Ref {
    data class Tile(val index: TileIndex) : Ref

    data class Animal(val id: Int) : Ref

    data class Human(val id: Int) : Ref

    data class Settlement(val id: Int) : Ref

    data class Record(val id: Int) : Ref

    data class Soul(val id: Int) : Ref
}

/** One line in the inspector. Labels are string keys, which the app turns into words. */
sealed interface Row {
    data class Value(val label: String, val value: String) : Row

    data class Bar(val label: String, val value: Float, val max: Float) : Row

    /** Shows the label, and [name] after it if there is one. A name comes from the world and is shown as it is, never looked up. */
    data class Link(val label: String, val ref: Ref, val name: String? = null) : Row

    /** A memory or an event, which the app puts into words. [index] is the one that `EditMemory` takes. */
    data class Story(val event: SimEvent, val index: Int = -1) : Row
}

class InspectView(val ref: Ref, val title: String, val sections: List<Pair<String, List<Row>>>, val gone: Boolean)
