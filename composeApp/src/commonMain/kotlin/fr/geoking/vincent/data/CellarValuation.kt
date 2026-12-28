package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor

data class ValuationSlice<K>(val key: K, val bottles: Int, val valueEur: Int)

/** Pro cellar valuation breakdown computed from the user's recorded purchase prices. */
data class CellarValuation(
    val references: Int,
    val bottles: Int,
    val totalEur: Int,
    val averageEur: Int,
    val medianEur: Int,
    val unpricedReferences: Int,
    val topBottle: Bottle?,
    val byColor: List<ValuationSlice<WineColor>>,
    val byRegion: List<ValuationSlice<WineCategory>>,
) {
    companion object {
        fun of(cellar: List<Bottle>): CellarValuation {
            val stocked = cellar.filter { it.quantity > 0 }
            val priced = stocked.filter { it.price > 0 }
            val bottles = stocked.sumOf { it.quantity }
            val total = stocked.sumOf { it.lineValue() }
            val pricedBottles = priced.sumOf { it.quantity }
            return CellarValuation(
                references = stocked.size,
                bottles = bottles,
                totalEur = total,
                averageEur = if (pricedBottles == 0) 0 else total / pricedBottles,
                medianEur = weightedMedian(priced, pricedBottles),
                unpricedReferences = stocked.size - priced.size,
                topBottle = priced.maxByOrNull { it.price },
                byColor = slices(priced) { it.color },
                byRegion = slices(priced) { it.category },
            )
        }

        private fun weightedMedian(priced: List<Bottle>, count: Int): Int {
            if (count == 0) return 0
            val sorted = priced.sortedBy { it.price }
            fun at(index: Int): Int {
                var seen = 0
                for (b in sorted) {
                    seen += b.quantity
                    if (index < seen) return b.price
                }
                return sorted.last().price
            }
            return (at((count - 1) / 2) + at(count / 2)) / 2
        }

        private fun <K> slices(priced: List<Bottle>, key: (Bottle) -> K): List<ValuationSlice<K>> =
            priced.groupBy(key)
                .map { (k, list) -> ValuationSlice(k, list.sumOf { it.quantity }, list.sumOf { it.lineValue() }) }
                .sortedByDescending { it.valueEur }
    }
}

internal fun Bottle.lineValue(): Int = price.coerceAtLeast(0) * quantity.coerceAtLeast(0)
