package fr.geoking.vincent.ai

import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.model.Bottle

/** Build a [WineCatalogEntry] from a cellar bottle. */
fun Bottle.toCatalogEntry(source: String = "cellar"): WineCatalogEntry = WineCatalogEntry(
    id = id,
    domain = domain,
    appellation = appellation,
    cuvee = cuvee,
    vintage = vintage,
    grapes = grapes,
    ean = ean,
    source = source,
)

/**
 * Local match index over the user's cellar (+ optional extra catalog rows).
 *
 * There is no bundled offline wine-SKU catalog in V1: [REFERENCE_CATALOGS_ENABLED]
 * gates grapes / appellations / regions management screens only. Matching uses
 * cellar bottles and any [extra] entries (tests, future packs).
 */
object WineCatalog {
    fun indexFromCellar(
        bottles: List<Bottle> = Cellar.bottles.toList(),
        extra: List<WineCatalogEntry> = emptyList(),
    ): CatalogMatchIndex {
        val fromCellar = bottles.map { it.toCatalogEntry("cellar") }
        return CatalogMatchIndex.build(fromCellar + extra)
    }
}
