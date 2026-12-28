package game.perpetual.core.contracts

/** Which phenomena happened near a tile in the current and the previous 30 days. Only `Simulation.step()` calls [roll]. */
interface Signs {
    /** [phenomenon] is a [Phenomenon] ordinal. */
    fun raise(tile: TileIndex, phenomenon: Int)

    fun near(tile: TileIndex): Long

    fun roll(tick: Tick)
}

/** How far each resource tag is from a tile. [rebuild] and [rebuildNear] also write [SimState.supply]. */
interface ResourceIndex {
    fun rebuild(state: SimState)

    fun rebuildNear(state: SimState, tiles: IntArray)

    fun distance(tag: ResourceTag, tile: TileIndex): Int

    /** A bit per [ResourceTag] that is within [reach]. */
    fun mask(tile: TileIndex, reach: Int): Int

    /** Works out the distances from [SimState.supply]. */
    fun restore(state: SimState)
}

interface SimContext {
    val signs: Signs
    val resources: ResourceIndex

    /** [SimState.events] itself. */
    val events: MutableList<SimEvent>

    fun rng(stream: Stream): Rng
}

/** Keeps nothing between ticks that cannot be worked out again from [SimState]. */
interface SimSystem {
    val name: String

    fun update(state: SimState, ctx: SimContext)
}

interface CommandHandler {
    /** Null means that this handler does not take the command. */
    fun handle(state: SimState, command: Command, ctx: SimContext): CommandResult?
}

interface Log {
    fun error(message: String, cause: Throwable? = null)

    fun warn(message: String)

    fun info(message: String)

    fun debug(message: String)
}
