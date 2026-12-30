package game.perpetual.core.nature

/** The tunable numbers of plants and animals (spec 3), except those of each species, which are in `species.json`. */
object NatureRates {
    /** Days between two updates of an animal, and what each update makes up for (3.4). */
    const val ANIMAL_EVERY = 3

    // Stress (3.1)
    const val STRESS_PER_OXYGEN = 2f

    /** Points of stress at which a plant no longer grows (3.3). */
    const val PLANT_STRESS = 2f

    // Plants (3.3)
    const val PLANTS_EVERY = 10
    const val CROWDED_LOSS = 0.05f
    const val SEEDING_BIOMASS = 30
    const val SEEDING_CHANCE = 0.1f
    const val SEEDLING = 2

    /** The species with roots that need little water, and the moisture that is enough for it. */
    const val DRY_SCRUB = 11
    const val SCRUB_WET = 20f

    /** Tiles along one side of a region, how often it is looked at, and how fast its plants get used to it. */
    const val REGION = 16
    const val ADAPT_EVERY = 30
    const val ADAPT_PER_YEAR = 0.02f
    const val MAX_SHIFT = 2f
    const val COUNT_PLANTS_EVERY = 30

    // Seeding a new world (3.3, 2.11)
    const val SEEDED_SHARE = 0.25f
    const val SEEDED_LEAST = 10
    const val SEEDED_MOST = 60

    /** The side of the world for which the numbers of animals in `species.json` are meant. */
    const val START_SIDE = 192

    /** Animals of a new world stand in groups, so that they find mates. */
    const val GROUP = 10
    const val GROUP_RADIUS = 3

    /** Hunters stand in smaller ones, so that not all of them have to live on the same prey. */
    const val HUNTER_GROUP = 4

    /** Stress above that of the best places, in the worst season, at which animals of a new world still begin. */
    const val SEEDED_STRESS = 0.1f

    // Energy, health and water (3.4, 2.5), per day
    const val FULL = 100f
    const val ENERGY_USE = 2f
    const val ENERGY_USE_PER_SIZE = 0.4f
    const val STARVING = 10f
    const val HARM_PER_STRESS = 4f
    const val HEALING = 3f
    const val DRINK_RANGE = 6
    const val THIRST = 8f
    const val HARM_OF_WATER = 20f
    const val CHOKING = 10f
    const val CHOKING_PER_OXYGEN = 10f

    /** Water sourer than this stresses what lives in it (2.3). */
    const val FISH_ACID = 3f

    // Flight (3.4)
    const val FEAR_RANGE = 2

    /** Tiles a day that a person on foot walks (4.5). */
    const val WALKING = 4

    // Eating (3.4)
    const val HUNGRY = 70f
    const val BITE_PER_SIZE = 0.2f
    const val ENERGY_PER_BIOMASS = 8f

    /** Biomass of a plant that grazers cannot get at, so that it grows again. */
    const val STUBBLE = 5

    /** Energy that a hunter gets from one unit of the food that the dead leave. */
    const val ENERGY_PER_CARRION = 5f
    const val KILL_CHANCE = 0.25f
    const val KILL_CHANCE_LOW = 0.05f
    const val KILL_CHANCE_HIGH = 0.6f
    const val KILL_ENERGY = 60f
    const val WANDER_TRIES = 4

    /** Energy of food that an animal gives up for each point of health a day that a place saves it. */
    const val ENERGY_PER_HEALTH = 50f

    /** The species that eats from stores, how near it has to be, how much it takes a day, and what a unit of food gives it. */
    const val RAT = 7
    const val STORE_RANGE = 2
    const val RAT_FOOD = 0.1f
    const val RAT_ENERGY_PER_FOOD = 100f

    // Breeding and the caps (3.4)
    const val BREEDING_ENERGY = 60f
    const val MATE_RANGE = 4
    const val CONCEPTION = 0.01f
    const val TAME_CONCEPTION = 1.5f
    const val BIRTH_ENERGY = 30f
    const val NEWBORN_ENERGY = 60f
    const val CEILING_TAPER = 0.2f
    const val TOTAL_TAPER = 2_000f

    /** With this many prey for each of them hunters no longer breed, and with twice as many they breed freely. */
    const val PREY_PER_HUNTER = 50f

    /** The same in the water, where prey breeds faster and hunters have to be many to meet at all. */
    const val PREY_PER_HUNTER_IN_WATER = 10f

    /** How far the young of animals that cannot move settle from their mother. */
    const val DRIFT_OF_YOUNG = 4
    const val INHERITED_SPREAD = 0.05f
    const val INHERITED_LIMIT = 0.2f

    // Death (3.4)
    const val LIFESPAN_LOW = 0.9f
    const val LIFESPAN_SPREAD = 0.2f
    const val CARRION_PER_SIZE = 8f
    const val CARRION_DAYS = 30

    /** How far an animal in the wrong element can still save itself, as when water is painted (2.12). */
    const val RESCUE_RANGE = 3

    // Herds (3.6)
    const val HOME_RANGE = 5
    const val TAMER_YOUNG = 0.1f

    // Attacks on people (3.4)
    const val DANGEROUS_SIZE = 4f
    const val ATTACK_ENERGY = 40f
    const val ATTACK_CHANCE = 0.01f
    const val USUAL_TEMPER = 5f
    const val VICTIM_AGE = 2
    const val HELPER_AGE = 12
    const val HELP_RANGE = 2
    const val HELP_SHARE = 0.5f
    const val MOST_HELP = 4f
    const val GUARD_RANGE = 5
    const val GUARDING = 0.3f
    const val MOST_HITS = 0.6f
    const val HIT_PER_SIZE = 8f
    const val WORST_HIT = 60f
    const val HIT_ENERGY = 20f
    const val DRIVEN_OFF = 10f
    const val WORST_DRIVEN_OFF = 50f

    // The player's animals (8.1)
    const val MOST_SPAWNED = 100
    const val SPAWN_RADIUS = 3
}
