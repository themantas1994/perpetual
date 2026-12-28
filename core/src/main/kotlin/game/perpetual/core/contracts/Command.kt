package game.perpetual.core.contracts

/** Why a command was not carried out. */
enum class Refusal {
    UNKNOWN_MATERIAL,
    UNKNOWN_BODY,
    UNKNOWN_SPECIES,
    UNKNOWN_NODE,
    NOT_FOUND,
    OUT_OF_MAP,
    EMPTY_SELECTION,
    LIMIT_REACHED,
    HUMAN_LIMIT,
    ANIMAL_LIMIT,
    VALUE_OUT_OF_RANGE,
    NAME_TAKEN,
    NAME_EMPTY,
    NO_FOOD_GIVEN,
    WRONG_HABITAT,
    ON_WATER,
    ALREADY_KNOWN,
    NOT_KNOWN,
    ALREADY_SET,
    SOUL_NOT_WAITING,
    NOTHING_TO_AFFECT,
    NO_OXYGEN_FOR_FIRE,
    NOTHING_TO_UNDO,
}

sealed interface CommandResult {
    data class Ok(val newId: Int = -1) : CommandResult

    data class Refused(val reason: Refusal) : CommandResult
}

/** In every patch, null or an empty map leaves the value as it is. */
class HumanPatch(
    val name: String? = null,
    val tile: TileIndex? = null,
    val health: Float? = null,
    val needs: Map<Need, Float> = emptyMap(),
    val traits: Map<Trait, Float> = emptyMap(),
    val tolerance: Map<Tol, Float> = emptyMap(),
    val maxAgeYears: Float? = null,
    val ageYears: Float? = null,
    val wound: Float? = null,
)

class AnimalPatch(
    val health: Float? = null,
    val energy: Float? = null,
    val ageDays: Int? = null,
    val tile: TileIndex? = null,
    val tameOwner: Int? = null,
    val tolerance: Map<Tol, Float> = emptyMap(),
)

class SettlementPatch(val name: String? = null, val stock: Map<Good, Float> = emptyMap(), val order: Float? = null)

class AirPatch(
    val oxygen: Float? = null,
    val carbonDioxide: Float? = null,
    val poison: Float? = null,
    val warmth: Float? = null,
    val rain: Float? = null,
)

/**
 * A change made by the player (spec 8). In [CreateWater], [DefineMaterial], [DefinePlant] and [DefineAnimal] an id of -1 means
 * new, and the new id comes back in [CommandResult.Ok.newId].
 */
sealed interface Command {
    class Paint(val tiles: IntArray, val material: Int) : Command

    class PaintWater(val tiles: IntArray, val body: Int) : Command

    class CreateWater(val body: WaterBody) : Command

    class EditWater(val body: WaterBody) : Command

    class SetAir(val patch: AirPatch) : Command

    class DefineMaterial(val material: Material) : Command

    /** Together with [DefineAnimal] this is "DefineSpecies" in spec 8. */
    class DefinePlant(val species: PlantSpecies) : Command

    class DefineAnimal(val species: AnimalSpecies) : Command

    class SpawnAnimals(val species: Int, val tile: TileIndex, val count: Int) : Command

    class SetPlants(val tiles: IntArray, val species: Int, val biomass: Int) : Command

    class EditAnimal(val id: Int, val patch: AnimalPatch) : Command

    class RemoveAnimal(val id: Int) : Command

    class PlaceHuman(val tile: TileIndex, val sex: Sex, val ageYears: Float, val perpetual: Boolean) : Command

    class EditHuman(val id: Int, val patch: HumanPatch) : Command

    class GrantNode(val human: Int, val node: Int) : Command

    class ForgetNode(val human: Int, val node: Int) : Command

    class EditMemory(val human: Int, val index: Int) : Command

    class Heal(val id: Int) : Command

    class Kill(val id: Int) : Command

    class SetPerpetual(val id: Int, val value: Boolean) : Command

    class RemoveSoul(val soul: Int) : Command

    class RemoveRecord(val id: Int) : Command

    class EditSite(val tile: TileIndex, val type: SiteType, val level: Int, val condition: Int) : Command

    class EditSettlement(val id: Int, val patch: SettlementPatch) : Command

    class Disaster(val kind: DisasterKind, val tile: TileIndex, val radius: Int) : Command

    class EditTile(
        val tile: TileIndex,
        val moisture: Int? = null,
        val fatigue: Int? = null,
        val taint: Int? = null,
        val hold: Boolean = false,
    ) : Command

    object UndoPaint : Command
}
