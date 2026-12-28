package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/** External search link — opens in the browser; Vincent does not fetch or store prices. */
data class PriceCompareLink(val label: String, val url: String)

/**
 * Optional affiliate identifiers. Blank values keep clean non-affiliate URLs —
 * never invent placeholder IDs.
 */
data class AffiliateIds(
    val amazonTag: String = "",
    val wineSearcherId: String = "",
) {
    companion object {
        fun fromFeatures(): AffiliateIds = AffiliateIds(
            amazonTag = Features.affiliateAmazonTag,
            wineSearcherId = Features.affiliateWineSearcherId,
        )
    }
}

/** Builds retailer / comparator search URLs from bottle metadata. */
fun bottlePriceCompareLinks(
    bottle: Bottle,
    affiliates: AffiliateIds = AffiliateIds.fromFeatures(),
): List<PriceCompareLink> {
    val q = buildSearchQuery(bottle) ?: return emptyList()
    val encoded = q.urlEncode()
    val plus = q.replace(" ", "+")
    return listOf(
        PriceCompareLink("Nicolas", "https://www.nicolas.com/fr/search?text=$plus"),
        PriceCompareLink("Vinatis", "https://www.vinatis.com/?s=$plus"),
        PriceCompareLink("Amazon", amazonSearchUrl(plus, affiliates.amazonTag)),
        PriceCompareLink("Lavinia", "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=$plus"),
        PriceCompareLink("Vivino", "https://www.vivino.com/search/wines?q=$encoded"),
        PriceCompareLink("Wine-Searcher", wineSearcherUrl(plus, affiliates.wineSearcherId)),
        PriceCompareLink("Google", "https://www.google.com/search?q=$encoded+prix+vin"),
    )
}

/** Domain + vintage + appellation query used by all comparator links. */
fun buildSearchQuery(bottle: Bottle): String? {
    val q = buildList {
        add(bottle.domain.trim())
        if (bottle.vintage.isNotBlank() && bottle.vintage != "NM") add(bottle.vintage.trim())
        add(bottle.appellation.trim())
    }.filter { it.isNotEmpty() }.joinToString(" ")
    return q.ifBlank { null }
}

fun amazonSearchUrl(plusQuery: String, tag: String = ""): String {
    val base = "https://www.amazon.fr/s?k=$plusQuery+vin"
    val clean = tag.trim()
    return if (clean.isEmpty()) base else "$base&tag=${clean.urlEncode()}"
}

fun wineSearcherUrl(plusQuery: String, affiliateId: String = ""): String {
    val base = "https://www.wine-searcher.com/find/$plusQuery"
    val clean = affiliateId.trim()
    // Partner referring_site only when an affiliate id is configured.
    return if (clean.isEmpty()) base else "$base?syn=1&referring_site=${clean.urlEncode()}"
}

internal fun String.urlEncode(): String = encodeToByteArray().joinToString("") { b ->
    val c = b.toInt() and 0xFF
    when (c) {
        in 'A'.code..'Z'.code, in 'a'.code..'z'.code, in '0'.code..'9'.code -> c.toChar().toString()
        '-'.code, '_'.code, '.'.code, '~'.code -> c.toChar().toString()
        else -> "%${c.toString(16).uppercase().padStart(2, '0')}"
    }
}
