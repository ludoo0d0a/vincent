package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/** External search link — opens in the browser; Vincent does not fetch or store prices. */
data class PriceCompareLink(val label: String, val url: String)

/** Retailers and comparators offered on the bottle detail screen. [key] names affiliate settings. */
enum class PriceRetailer(val key: String, val label: String) {
    NICOLAS("nicolas", "Nicolas"),
    VINATIS("vinatis", "Vinatis"),
    AMAZON("amazon", "Amazon"),
    LAVINIA("lavinia", "Lavinia"),
    VIVINO("vivino", "Vivino"),
    WINE_SEARCHER("wine-searcher", "Wine-Searcher"),
    GOOGLE("google", "Google"),
}

/** Builds retailer / comparator search URLs from bottle metadata. */
fun bottlePriceCompareLinks(
    bottle: Bottle,
    affiliates: AffiliateConfig = AffiliateConfig.fromFeatures(),
): List<PriceCompareLink> = PriceCompareUrlBuilder(affiliates).links(bottle)

/**
 * Optional affiliate query parameters per retailer. An empty config keeps clean
 * non-affiliate URLs; no identifier is ever filled in by default.
 */
class AffiliateConfig(params: Map<PriceRetailer, Map<String, String>> = emptyMap()) {
    private val params = params.mapValues { (_, p) ->
        p.map { (k, v) -> k.trim() to v.trim() }.filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
    }

    fun paramsFor(retailer: PriceRetailer): List<Pair<String, String>> = params[retailer].orEmpty()

    companion object {
        fun fromFeatures(): AffiliateConfig =
            parse(Features.affiliateAmazonTag, Features.affiliateComparatorParams)

        /** Parses `AFFILIATE_COMPARATOR_PARAMS`: `retailer:param=value;retailer:param2=value2`. */
        fun parse(amazonTag: String = "", spec: String = ""): AffiliateConfig {
            val byRetailer = mutableMapOf<PriceRetailer, MutableMap<String, String>>()
            if (amazonTag.isNotBlank()) byRetailer[PriceRetailer.AMAZON] = mutableMapOf("tag" to amazonTag)
            spec.split(';').forEach { entry ->
                val key = entry.substringBefore(':', "").trim().lowercase()
                val retailer = PriceRetailer.entries.firstOrNull { it.key == key } ?: return@forEach
                val pair = entry.substringAfter(':')
                if ('=' !in pair) return@forEach
                byRetailer.getOrPut(retailer) { mutableMapOf() }[pair.substringBefore('=').trim()] =
                    pair.substringAfter('=').trim()
            }
            return AffiliateConfig(byRetailer)
        }
    }
}

class PriceCompareUrlBuilder(private val affiliates: AffiliateConfig = AffiliateConfig()) {

    fun links(bottle: Bottle): List<PriceCompareLink> {
        val query = searchQuery(bottle) ?: return emptyList()
        return PriceRetailer.entries.map { PriceCompareLink(it.label, url(it, query)) }
    }

    fun url(retailer: PriceRetailer, query: String): String {
        val plus = plusEncode(query)
        val encoded = query.urlEncode()
        val base = when (retailer) {
            PriceRetailer.NICOLAS -> "https://www.nicolas.com/fr/search?text=$plus"
            PriceRetailer.VINATIS -> "https://www.vinatis.com/?s=$plus"
            PriceRetailer.AMAZON -> "https://www.amazon.fr/s?k=$plus+vin"
            PriceRetailer.LAVINIA -> "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=$plus"
            PriceRetailer.VIVINO -> "https://www.vivino.com/search/wines?q=$encoded"
            PriceRetailer.WINE_SEARCHER -> "https://www.wine-searcher.com/find/$plus"
            PriceRetailer.GOOGLE -> "https://www.google.com/search?q=$encoded+prix+vin"
        }
        val extra = affiliates.paramsFor(retailer)
        if (extra.isEmpty()) return base
        val separator = if ('?' in base) "&" else "?"
        return base + separator + extra.joinToString("&") { (k, v) -> "${k.urlEncode()}=${v.urlEncode()}" }
    }

    private fun plusEncode(query: String): String =
        query.trim().split(Regex("\\s+")).joinToString("+") { it.urlEncode() }

    companion object {
        /** Domain + vintage + appellation query used by all comparator links. */
        fun searchQuery(bottle: Bottle): String? = buildList {
            add(bottle.domain.trim())
            if (bottle.vintage.isNotBlank() && bottle.vintage != "NM") add(bottle.vintage.trim())
            add(bottle.appellation.trim())
        }.filter { it.isNotEmpty() }.joinToString(" ").ifBlank { null }
    }
}

internal fun String.urlEncode(): String = encodeToByteArray().joinToString("") { b ->
    val c = b.toInt() and 0xFF
    when (c) {
        in 'A'.code..'Z'.code, in 'a'.code..'z'.code, in '0'.code..'9'.code -> c.toChar().toString()
        '-'.code, '_'.code, '.'.code, '~'.code -> c.toChar().toString()
        else -> "%${c.toString(16).uppercase().padStart(2, '0')}"
    }
}
