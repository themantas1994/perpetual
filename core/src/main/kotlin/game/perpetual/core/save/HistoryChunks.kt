package game.perpetual.core.save

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.YearCount

// The chunks `SETL`, `CHRN` and `RAND` of spec 9.7.

/** Numbers in the state of one random stream (spec 11.1). */
private const val RNG_NUMBERS = 4

/** `SETL`: settlements, languages, jobs, records, strains. A job or record of something that the tree lost is left out. */
internal fun ByteSink.writeSettlements(s: SimState) {
    count(s.settlements.size, Limits.MAX_SETTLEMENTS)
    for (settlement in s.settlements) settlement(settlement)
    count(s.languages.size)
    for (language in s.languages) {
        int(language.id)
        int(language.parent)
        int(language.splitTick)
    }
    count(s.jobs.size)
    for (job in s.jobs) {
        int(job.tile)
        int(job.action)
        int(job.settlement)
        float(job.workLeft)
    }
    count(s.records.size, Limits.MAX_RECORDS)
    for (record in s.records) record(record)
    count(s.strains.count { it != null })
    for (strain in s.strains) if (strain != null) strain(strain)
}

internal fun ChunkSource.readSettlements(s: SimState, ids: IdMatch) {
    repeat(count(Limits.MAX_SETTLEMENTS)) { s.settlements += settlement() }
    repeat(count()) { s.languages += Language(int(), int(), int()) }
    repeat(count()) {
        val tile = int()
        val action = ids.action(int())
        val settlement = int()
        val workLeft = float()
        if (action >= 0) s.jobs += Job(tile, action, settlement, workLeft)
    }
    repeat(count(Limits.MAX_RECORDS)) {
        val id = int()
        val node = ids.nodes.getOrNull(int()) ?: damaged()
        val record = Record(id, node, int(), int(), pick(RecordMaterial.entries), int(), int(), float())
        if (node >= 0) s.records += record
    }
    repeat(count(s.strains.size)) {
        val strain = Strain(int(), text(), pick(Route.entries), float(), float(), int(), int(), int())
        if (strain.slot !in s.strains.indices || s.strains[strain.slot] != null) damaged()
        s.strains[strain.slot] = strain
    }
}

private fun ByteSink.settlement(s: Settlement) {
    int(s.id)
    text(s.name)
    int(s.home)
    int(s.language)
    int(s.parentLanguage)
    int(s.splitTick)
    int(s.foundedTick)
    fixed(s.stock, Good.entries.size)
    bool(s.hearthLit)
    float(s.toolLevel)
    float(s.order)
    idList(s.founders)
    int(s.hungryDays)
    float(s.edibleAverage)
    float(s.violenceRate)
    int(s.epidemicSince)
    float(s.keptFood)
    float(s.keptRate)
    float(s.spoiledFood)
    int(s.foodDays)
    count(s.trust.size)
    for (other in s.trust.keys.sorted()) {
        int(other)
        float(s.trust.getValue(other))
    }
    fixed(s.aid, Aid.entries.size)
    fixed(s.aidToday, Aid.entries.size)
    require(s.aidUntil.size == Aid.entries.size) { "${s.aidUntil.size} days of help where ${Aid.entries.size} belong" }
    ints(s.aidUntil)
}

private fun ChunkSource.settlement(): Settlement {
    val settlement = Settlement(
        id = int(),
        name = text(),
        home = int(),
        language = int(),
        parentLanguage = int(),
        splitTick = int(),
        foundedTick = int(),
        stock = fixedFloats(Good.entries.size),
        hearthLit = bool(),
        toolLevel = float(),
        order = float(),
        founders = idList(),
        hungryDays = int(),
        edibleAverage = float(),
        violenceRate = float(),
        epidemicSince = int(),
        keptFood = float(),
        keptRate = float(),
        spoiledFood = float(),
        foodDays = int(),
    )
    repeat(count(atLeast = 8)) { settlement.trust[int()] = float() }
    floats(settlement.aid)
    floats(settlement.aidToday)
    ints(settlement.aidUntil)
    return settlement
}

private fun ByteSink.record(r: Record) {
    int(r.id)
    int(r.node)
    int(r.tile)
    int(r.language)
    byte(r.material.ordinal)
    int(r.author)
    int(r.tick)
    float(r.condition)
}

private fun ByteSink.strain(s: Strain) {
    int(s.slot)
    text(s.name)
    byte(s.route.ordinal)
    float(s.spread)
    float(s.lethality)
    int(s.days)
    int(s.immunityDays)
    int(s.bornTick)
}

/** `CHRN`: chronicle, events, years, `nodeState`, pins. */
internal fun ByteSink.writeChronicle(s: SimState) {
    count(s.chronicle.size)
    for (e in s.chronicle) event(e)
    count(s.events.size)
    for (e in s.events) {
        event(e)
        bool(e.keep)
    }
    count(s.years.size)
    for (year in s.years) {
        require(year.deaths.size == DeathCause.entries.size) { "a year with ${year.deaths.size} causes of death" }
        int(year.births)
        ints(year.deaths)
    }
    bytes(s.nodeState)
    count(s.pins.size, MAX_LIST)
    for (id in s.pins) int(id)
}

internal fun ChunkSource.readChronicle(s: SimState, ids: IdMatch) {
    // Only events with `keep` reach the chronicle, so the file does not say it there
    repeat(count()) { s.chronicle += event { true } }
    repeat(count()) { s.events += event { bool() } }
    repeat(count()) { s.years += YearCount(int(), IntArray(DeathCause.entries.size).also { ints(it) }) }
    ids.readPerNode(this, s.nodeState, 0)
    repeat(count(MAX_LIST, atLeast = 4)) { s.pins += int() }
}

private fun ByteSink.event(e: SimEvent) {
    int(e.tick)
    byte(e.kind.ordinal)
    int(e.actor)
    int(e.other)
    int(e.tile)
    text(e.tag)
    text(e.actorName)
    text(e.otherName)
}

private inline fun ChunkSource.event(keep: () -> Boolean): SimEvent =
    SimEvent(int(), pick(EventKind.entries), int(), int(), int(), textOrNull(), textOrNull(), textOrNull(), keep())

/** `RAND`: the state of each stream that was given, in the order of [Stream]. */
internal fun ByteSink.writeRandom(rng: Map<Stream, LongArray>) {
    count(rng.size)
    for (stream in Stream.entries) {
        val numbers = rng[stream] ?: continue
        require(numbers.size == RNG_NUMBERS) { "a state of $stream with ${numbers.size} numbers" }
        byte(stream.ordinal)
        longs(numbers)
    }
}

internal fun ChunkSource.readRandom(): Map<Stream, LongArray> {
    val rng = LinkedHashMap<Stream, LongArray>()
    repeat(count(Stream.entries.size)) {
        val stream = pick(Stream.entries)
        val numbers = LongArray(RNG_NUMBERS).also { longs(it) }
        // A state of zeros only ever gives zeros, and no Rng takes it
        if (numbers.all { it == 0L } || rng.put(stream, numbers) != null) damaged()
    }
    return rng
}
