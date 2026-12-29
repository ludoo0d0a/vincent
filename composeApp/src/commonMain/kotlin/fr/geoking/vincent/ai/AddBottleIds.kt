package fr.geoking.vincent.ai

import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.getCurrentTimeMillis

/**
 * Unique bottle ids for the Add flow (single-bottle and group-photo batch).
 * Pattern matches the historical AddScreen scheme `new-{references}-{millis}`,
 * with a monotonic [seq] so two bottles created in the same millisecond stay distinct.
 */
object AddBottleIds {
    private var seq: Long = 0L

    fun next(
        references: Int = Cellar.references(),
        nowMs: Long = getCurrentTimeMillis(),
    ): String {
        seq += 1L
        return "new-$references-$nowMs-$seq"
    }
}
