package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineColor

data class OriginAggregate(
    val origin: ResolvedOrigin,
    val bottleCount: Int,
    val bottles: List<Bottle>,
) {
    /** Distinct non-blank domaines / producers in this aggregate. */
    val domains: List<String>
        get() = bottles
            .map { it.domain.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

    val domainCount: Int get() = domains.size

    /** Distinct non-blank provenance strings. */
    val provenances: List<String>
        get() = bottles
            .map { it.provenance.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

    /** Bottles grouped by domain (blank domains last under "—"). */
    fun bottlesByDomain(): List<Pair<String, List<Bottle>>> =
        bottles
            .groupBy { it.domain.trim().ifBlank { "—" } }
            .entries
            .sortedWith(compareBy({ it.key == "—" }, { it.key.lowercase() }))
            .map { it.key to it.value.sortedByDescending { b -> b.quantity } }
}

object CellarOrigins {

    fun aggregate(colorFilter: WineColor? = null): List<OriginAggregate> {
        val filtered = Cellar.matching(colorFilter)
        return filtered
            .groupBy { OriginGeocoder.resolveOrigin(it).key }
            .map { (_, group) ->
                val origin = OriginGeocoder.resolveOrigin(group.first())
                OriginAggregate(
                    origin = origin,
                    bottleCount = group.sumOf { it.quantity.coerceAtLeast(1) },
                    bottles = group,
                )
            }
            .sortedByDescending { it.bottleCount }
    }

    fun distinctOriginCount(colorFilter: WineColor? = null): Int =
        Cellar.matching(colorFilter).map { OriginGeocoder.resolveOrigin(it).key }.distinct().size

    fun bottlesForOrigin(originKey: String, colorFilter: WineColor? = null): List<Bottle> =
        Cellar.matching(colorFilter).filter { OriginGeocoder.resolveOrigin(it).key == originKey }
}
