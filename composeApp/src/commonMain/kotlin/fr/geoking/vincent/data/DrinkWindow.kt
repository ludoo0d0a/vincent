package fr.geoking.vincent.data

import fr.geoking.vincent.model.AgingStatus
import fr.geoking.vincent.model.Bottle

/**
 * Resolved drinking window for a bottle: calendar years for open-from, peak
 * (apogée), and open-until. [isEstimate] is true when values come from the
 * offline curated table rather than user-entered fields.
 */
data class DrinkWindow(
    val from: Int,
    val peakFrom: Int,
    val peakTo: Int,
    val to: Int,
    val isEstimate: Boolean,
) {
    init {
        require(from > 0 && to >= from) { "Invalid window: $this" }
        require(peakFrom in from..to && peakTo in peakFrom..to) { "Invalid peak: $this" }
    }
}

/**
 * Offline drink-window resolution and aging-status boundaries.
 *
 * User-entered [Bottle.drinkFrom] / [Bottle.drinkTo] / [Bottle.agingPotential]
 * always win and are never overwritten. When none are set and the vintage is a
 * usable year, an estimate is computed from appellation / region / colour /
 * grapes. Non-vintage (NM) or unknown vintage ? no window.
 */
object DrinkWindowResolver {

    /**
     * Resolve the drinking window for [bottle], or `null` when there is no
     * usable vintage and no user-entered years.
     */
    fun resolve(bottle: Bottle): DrinkWindow? {
        val vintageYear = parseVintageYear(bottle.vintage)
        val userFrom = bottle.drinkFrom.takeIf { it > 0 }
        val userTo = bottle.drinkTo.takeIf { it > 0 }
        val userPotential = bottle.agingPotential.takeIf { it > 0 }

        if (userFrom != null || userTo != null || userPotential != null) {
            return fromUserValues(vintageYear, userFrom, userTo, userPotential)
        }

        if (vintageYear == null) return null

        val band = AgingEstimate.estimateBand(
            appellation = bottle.appellation,
            provenance = bottle.provenance,
            color = bottle.color,
            grapes = bottle.grapes,
            category = bottle.category,
        )
        val from = vintageYear + band.fromYears
        val to = vintageYear + band.toYears
        val (peakFrom, peakTo) = AgingEstimate.peakRange(from, to)
        return DrinkWindow(from, peakFrom, peakTo, to, isEstimate = true)
    }

    /**
     * Five clear aging statuses. Boundaries (with window [from, peakFrom..peakTo, to]):
     *
     * - **TOO_YOUNG** — `year < from`
     * - **READY** — `from <= year < peakFrom`
     * - **AT_PEAK** — `peakFrom <= year <= peakTo`
     * - **DRINK_SOON** — `peakTo < year <= to`
     * - **PAST** — `year > to`
     *
     * When the peak collapses to a single year equal to [from], READY is skipped
     * (that year is AT_PEAK). When peak fills the whole window, READY and
     * DRINK_SOON are unused for years inside the window.
     */
    fun status(window: DrinkWindow, year: Int): AgingStatus = when {
        year < window.from -> AgingStatus.TOO_YOUNG
        year < window.peakFrom -> AgingStatus.READY
        year <= window.peakTo -> AgingStatus.AT_PEAK
        year <= window.to -> AgingStatus.DRINK_SOON
        else -> AgingStatus.PAST
    }

    fun status(bottle: Bottle, year: Int): AgingStatus? =
        resolve(bottle)?.let { status(it, year) }

    /**
     * Urgency sort key for "À ouvrir bientôt": lower = more urgent.
     * Past-window bottles are not included here (separate section).
     */
    fun urgencyScore(window: DrinkWindow, year: Int): Int {
        val st = status(window, year)
        return when (st) {
            AgingStatus.DRINK_SOON -> window.to - year          // 0 = last year
            AgingStatus.AT_PEAK -> 100 + (window.peakTo - year) // after drink-soon
            AgingStatus.READY -> 200 + (window.peakFrom - year)
            AgingStatus.TOO_YOUNG -> 300 + (window.from - year)
            AgingStatus.PAST -> 1000 + (year - window.to)
        }
    }

    /** Parse "2016" → 2016; "NM", blank, or junk → null. */
    fun parseVintageYear(vintage: String): Int? {
        val trimmed = vintage.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("NM", ignoreCase = true) ||
            trimmed.equals("N.M.", ignoreCase = true) ||
            trimmed.equals("NV", ignoreCase = true)
        ) {
            return null
        }
        return trimmed.toIntOrNull()?.takeIf { it in 1900..2100 }
    }

    private fun fromUserValues(
        vintageYear: Int?,
        userFrom: Int?,
        userTo: Int?,
        userPotential: Int?,
    ): DrinkWindow? {
        val from: Int
        val to: Int
        when {
            userFrom != null && userTo != null -> {
                from = userFrom
                to = userTo.coerceAtLeast(userFrom)
            }
            userFrom != null && userPotential != null && vintageYear != null -> {
                from = userFrom
                to = maxOf(userFrom, vintageYear + userPotential)
            }
            userTo != null && userPotential != null && vintageYear != null -> {
                to = userTo
                from = minOf(userTo, vintageYear + userPotential / 2).coerceAtMost(userTo)
            }
            userFrom != null -> {
                from = userFrom
                to = userTo ?: (userFrom + (userPotential ?: 5))
            }
            userTo != null -> {
                to = userTo
                from = userFrom ?: (vintageYear?.plus(userPotential?.div(2) ?: 0) ?: (userTo - 5)).coerceAtMost(userTo)
            }
            userPotential != null && vintageYear != null -> {
                from = vintageYear + userPotential / 2
                to = vintageYear + userPotential
            }
            else -> return null
        }
        if (to < from || from <= 0) return null
        val (peakFrom, peakTo) = AgingEstimate.peakRange(from, to)
        return DrinkWindow(from, peakFrom, peakTo, to, isEstimate = false)
    }
}

/** Resolved window (estimate or user), or null. */
fun Bottle.drinkWindow(): DrinkWindow? = DrinkWindowResolver.resolve(this)

/** Aging status from the resolved window, or null when no window. */
fun Bottle.agingStatus(currentYear: Int): AgingStatus? =
    DrinkWindowResolver.status(this, currentYear)

/** True when a from/to window can be shown. */
fun Bottle.hasDrinkWindow(): Boolean = drinkWindow() != null

fun Bottle.effectiveDrinkFrom(): Int = drinkWindow()?.from ?: 0

fun Bottle.effectiveDrinkTo(): Int = drinkWindow()?.to ?: 0

fun Bottle.effectivePeakFrom(): Int = drinkWindow()?.peakFrom ?: 0

fun Bottle.effectivePeakTo(): Int = drinkWindow()?.peakTo ?: 0

/** 0..1 position of [currentYear] within the effective drink window. */
fun Bottle.effectiveDrinkNow(currentYear: Int): Float {
    val w = drinkWindow() ?: return drinkNow
    if (w.to <= w.from) return drinkNow
    return ((currentYear - w.from).toFloat() / (w.to - w.from)).coerceIn(0f, 1f)
}

/** In-stock bottles at peak or near the end of their window, most urgent first. */
fun bottlesToOpenSoon(
    bottles: List<Bottle>,
    currentYear: Int,
): List<Bottle> =
    bottles
        .filter { it.quantity > 0 }
        .mapNotNull { b ->
            val w = b.drinkWindow() ?: return@mapNotNull null
            val st = DrinkWindowResolver.status(w, currentYear)
            if (st == AgingStatus.AT_PEAK || st == AgingStatus.DRINK_SOON) {
                b to DrinkWindowResolver.urgencyScore(w, currentYear)
            } else null
        }
        .sortedBy { it.second }
        .map { it.first }

/** In-stock bottles past their drinking window. */
fun bottlesPastWindow(
    bottles: List<Bottle>,
    currentYear: Int,
): List<Bottle> =
    bottles
        .filter { it.quantity > 0 }
        .mapNotNull { b ->
            val w = b.drinkWindow() ?: return@mapNotNull null
            if (DrinkWindowResolver.status(w, currentYear) == AgingStatus.PAST) {
                b to (currentYear - w.to)
            } else null
        }
        .sortedByDescending { it.second } // most overdue first
        .map { it.first }

/** Quantity counts per aging status (in-stock only). */
fun agingStatusCounts(
    bottles: List<Bottle>,
    currentYear: Int,
): Map<AgingStatus, Int> {
    val counts = AgingStatus.entries.associateWith { 0 }.toMutableMap()
    for (b in bottles) {
        if (b.quantity <= 0) continue
        val st = b.agingStatus(currentYear) ?: continue
        counts[st] = counts.getValue(st) + b.quantity
    }
    return counts
}
