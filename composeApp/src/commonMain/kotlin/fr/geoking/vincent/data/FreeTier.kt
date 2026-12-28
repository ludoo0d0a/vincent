package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/**
 * Free-tier bottle cap for V1.1 monetization.
 *
 * Counts total bottles ([Cellar.totalBottles] = sum of quantities). Existing
 * cellars above the cap are grandfathered: editing, drinking, deleting and
 * backing up stay allowed; only additions that grow the total are blocked.
 */
object FreeTier {
    const val BOTTLE_LIMIT = 50

    /**
     * Whether adding [adding] bottles is allowed. Non-positive [adding]
     * (edits, drinking, deletes) is always allowed, even above the cap.
     */
    fun canAddBottles(currentTotal: Int, adding: Int, isPro: Boolean): Boolean {
        if (isPro || adding <= 0) return true
        return currentTotal.toLong() + adding <= BOTTLE_LIMIT
    }

    fun wouldExceedCap(currentTotal: Int, adding: Int, isPro: Boolean): Boolean =
        !canAddBottles(currentTotal, adding, isPro)

    /** Net bottles a merge-by-id import would add to [existing]. */
    fun importDelta(existing: List<Bottle>, incoming: List<Bottle>): Int {
        val quantities = existing.associate { it.id to it.quantity }.toMutableMap()
        val before = quantities.values.sum()
        incoming.forEach { quantities[it.id] = it.quantity }
        return quantities.values.sum() - before
    }
}
