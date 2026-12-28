package fr.geoking.vincent.data

/**
 * Free-tier bottle cap for V1.1 monetization.
 *
 * Counts total bottles ([Cellar.totalBottles] = sum of quantities). Existing
 * cellars above the cap are grandfathered: edit / drink / delete / backup stay
 * allowed; only additions that would increase the total are blocked for Free.
 */
object FreeTier {
    const val BOTTLE_LIMIT = 50

    /**
     * Whether adding [adding] bottles is allowed.
     * - Pro: always true.
     * - Free: true only when `currentTotal + adding <= [BOTTLE_LIMIT]`.
     * - Non-positive [adding] (edits that don't grow the cellar) always allowed.
     */
    fun canAddBottles(currentTotal: Int, adding: Int, isPro: Boolean): Boolean {
        if (isPro) return true
        if (adding <= 0) return true
        return currentTotal + adding <= BOTTLE_LIMIT
    }

    fun wouldExceedCap(currentTotal: Int, adding: Int, isPro: Boolean): Boolean =
        !canAddBottles(currentTotal, adding, isPro)

    /** Remaining free slots, or null when Pro / monetization off (unlimited). */
    fun remainingSlots(currentTotal: Int, isPro: Boolean, monetizationEnabled: Boolean): Int? {
        if (!monetizationEnabled || isPro) return null
        return (BOTTLE_LIMIT - currentTotal).coerceAtLeast(0)
    }
}
