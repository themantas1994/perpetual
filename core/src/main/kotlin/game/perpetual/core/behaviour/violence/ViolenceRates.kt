package game.perpetual.core.behaviour

/** The numbers of violence (spec 4.14). Those marked (T) are tunable starting values. */
object ViolenceRates {
    /** A settlement is checked every so many days, for one pair per so many members. */
    const val CHECK_EVERY = 10
    const val MEMBERS_PER_PAIR = 20

    /** A dispute: `this x temper x (1 + hunger / HUNGER) x (1 - bond / BOND) x (1 - order / ORDER)` (T). */
    const val DISPUTE = 0.02f
    const val HUNGER = 50f
    const val BOND = 100f
    const val ORDER = 125f
    const val STRANGERS = 3f

    /** A settlement whose average hunger is above this lacks food, and may raid. */
    const val HUNGRY = 60f

    /** A dispute becomes a fight with this times the temper (T). A dispute sours the bond by [SOUR]. */
    const val FIGHT = 0.3f
    const val SOUR = -15f

    /** Those this old and older quarrel and fight. */
    const val ADULT_YEARS = 18

    /** The loser loses `this x winner / loser power` health, at most [MOST_LOSS], and the winner that over [WINNER_SHARE]. */
    const val LOSS = 30f
    const val MOST_LOSS = 100f
    const val WINNER_SHARE = 3f

    /** Power of those with no strength at all, so that there is something to divide by (T). */
    const val LEAST_POWER = 0.05f

    /** The violence rate keeps this much of itself each day, and each fight adds [PER_FIGHT] over the members. */
    const val FADE = 1f / 30
    const val PER_FIGHT = 2f

    /** Raids: how far, the trust that stops them, the chance a day per average temper, and what is taken (T). */
    const val RAID_RANGE = 15
    const val FRIENDS = 20f
    const val RAID = 0.01f
    const val FIGHTERS = 20
    const val LOOT = 0.3f
    const val WORTH_RAIDING = 1f

    /** Guards and walls: `1 / (1 + this x G)`, with walls this near home, as for animals (spec 3.4). */
    const val GUARDING = 0.3f
    const val WALL_RANGE = 5

    /** The strength of the body by age (spec 4.7). A Perpetual stays as at [PERPETUAL_YEARS] (7.1). */
    const val GROWN = 18f
    const val PRIME_END = 40f
    const val OLD = 90f
    const val OLD_STRENGTH = 0.5f
    const val OLDEST = 110f
    const val OLDEST_STRENGTH = 0.3f
    const val PERPETUAL_YEARS = 30f
}
