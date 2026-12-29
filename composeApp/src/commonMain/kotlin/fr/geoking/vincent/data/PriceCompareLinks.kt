package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/** External search link — opens in the browser; Vincent does not fetch or store prices. */
data class PriceCompareLink(
    val label: String,
    val url: String,
    val retailer: PriceRetailer,
    /** True when affiliate query params or a redirect template are configured for this retailer. */
    val affiliated: Boolean = false,
)

/** Role of a retailer in the bottle-detail Quick Buy / comparator UI. */
enum class PriceRetailerRole {
    /** French wine shop / caviste — shown under « Cavistes partenaires ». */
    PARTNER,
    /** Price comparator — shown under « Comparateurs ». */
    COMPARATOR,
}

/**
 * Retailers and comparators offered on the bottle detail screen. [key] names affiliate settings.
 *
 * [priority] controls the short list shown before « Voir plus » (higher first). Owner-requested
 * partners (V and B, 1jour1vin) sit above the rest.
 */
enum class PriceRetailer(
    val key: String,
    val label: String,
    val role: PriceRetailerRole,
    /** Included in the Quick Buy / restock partner picker. */
    val quickBuy: Boolean = role == PriceRetailerRole.PARTNER,
    val priority: Int = 0,
) {
    // Owner priorities first among partners
    VANDB("vandb", "V and B", PriceRetailerRole.PARTNER, priority = 100),
    JOUR1VIN("1jour1vin", "1jour1vin", PriceRetailerRole.PARTNER, priority = 90),
    NICOLAS("nicolas", "Nicolas", PriceRetailerRole.PARTNER, priority = 80),
    VINATIS("vinatis", "Vinatis", PriceRetailerRole.PARTNER, priority = 70),
    LAVINIA("lavinia", "Lavinia", PriceRetailerRole.PARTNER, priority = 60),
    MILLESIMA("millesima", "Millésima", PriceRetailerRole.PARTNER, priority = 50),
    IDEALWINE("idealwine", "iDealwine", PriceRetailerRole.PARTNER, priority = 40),
    AVENUE_DES_VINS("avenue-des-vins", "Avenue des Vins", PriceRetailerRole.PARTNER, priority = 30),
    TWIL("twil", "Twil", PriceRetailerRole.PARTNER, priority = 25),
    VENTE_A_LA_PROPRIETE("vente-a-la-propriete", "Vente à la Propriété", PriceRetailerRole.PARTNER, priority = 20),
    CHATEAUNET("chateaunet", "Chateaunet", PriceRetailerRole.PARTNER, priority = 15),
    LE_PETIT_BALLON("le-petit-ballon", "Le Petit Ballon", PriceRetailerRole.PARTNER, priority = 10),
    CHAIS_DOEUVRE("chais-doeuvre", "Chais d'Œuvre", PriceRetailerRole.PARTNER, priority = 5),
    VIVINO("vivino", "Vivino", PriceRetailerRole.COMPARATOR, quickBuy = true, priority = 35),
    WINE_SEARCHER("wine-searcher", "Wine-Searcher", PriceRetailerRole.COMPARATOR, quickBuy = true, priority = 34),
    AMAZON("amazon", "Amazon", PriceRetailerRole.COMPARATOR, priority = 2),
    GOOGLE("google", "Google", PriceRetailerRole.COMPARATOR, priority = 1),
    ;

    companion object {
        /** Partners offered in the Quick Buy restock sheet (cavistes + Vivino + Wine-Searcher). */
        val quickBuyPartners: List<PriceRetailer> =
            entries.filter { it.quickBuy }.sortedByDescending { it.priority }

        val partnersByPriority: List<PriceRetailer> =
            entries.filter { it.role == PriceRetailerRole.PARTNER }.sortedByDescending { it.priority }

        val comparatorsByPriority: List<PriceRetailer> =
            entries.filter { it.role == PriceRetailerRole.COMPARATOR }.sortedByDescending { it.priority }

        /** How many partner chips to show before « Voir plus ». */
        const val PARTNER_PREVIEW_COUNT = 5
    }
}

/** Builds retailer / comparator search URLs from bottle metadata. */
fun bottlePriceCompareLinks(
    bottle: Bottle,
    affiliates: AffiliateConfig = AffiliateConfig.fromFeatures(),
): List<PriceCompareLink> = PriceCompareUrlBuilder(affiliates).links(bottle)

/** Quick Buy / caviste partner links only (prioritized cavistes + Vivino + Wine-Searcher). */
fun bottleQuickBuyLinks(
    bottle: Bottle,
    affiliates: AffiliateConfig = AffiliateConfig.fromFeatures(),
): List<PriceCompareLink> = PriceCompareUrlBuilder(affiliates).quickBuyLinks(bottle)

/**
 * Optional affiliate settings per retailer.
 *
 * Config string (`AFFILIATE_COMPARATOR_PARAMS`): `retailer:param=value;…`
 * — Fully backward compatible. Query params are appended to the destination URL.
 * — Special key `redirect`: an https-only tracking template containing `{url}`
 *   (the percent-encoded destination). Used by Awin / Effinity / Affilae / Kwanko
 *   redirect links. Example:
 *   `vinatis:redirect=https://track.example.com/click?url={url}`
 * — An empty config keeps clean non-affiliate URLs; no identifier is ever filled
 *   in by default.
 */
class AffiliateConfig(
    params: Map<PriceRetailer, Map<String, String>> = emptyMap(),
    redirects: Map<PriceRetailer, String> = emptyMap(),
) {
    private val params = params.mapValues { (_, p) ->
        p.map { (k, v) -> k.trim() to v.trim() }.filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
    }
    private val redirects = redirects.mapNotNull { (retailer, template) ->
        val cleaned = template.trim()
        if (cleaned.startsWith("https://", ignoreCase = false) && "{url}" in cleaned) {
            retailer to cleaned
        } else {
            null
        }
    }.toMap()

    fun paramsFor(retailer: PriceRetailer): List<Pair<String, String>> = params[retailer].orEmpty()

    fun redirectTemplate(retailer: PriceRetailer): String? = redirects[retailer]

    fun isAffiliated(retailer: PriceRetailer): Boolean =
        paramsFor(retailer).isNotEmpty() || redirectTemplate(retailer) != null

    companion object {
        const val REDIRECT_KEY = "redirect"

        fun fromFeatures(): AffiliateConfig =
            parse(Features.affiliateAmazonTag, Features.affiliateComparatorParams)

        /** Parses `AFFILIATE_COMPARATOR_PARAMS`: `retailer:param=value;retailer:param2=value2`. */
        fun parse(amazonTag: String = "", spec: String = ""): AffiliateConfig {
            val byRetailer = mutableMapOf<PriceRetailer, MutableMap<String, String>>()
            val redirects = mutableMapOf<PriceRetailer, String>()
            if (amazonTag.isNotBlank()) byRetailer[PriceRetailer.AMAZON] = mutableMapOf("tag" to amazonTag)
            spec.split(';').forEach { entry ->
                val key = entry.substringBefore(':', "").trim().lowercase()
                val retailer = PriceRetailer.entries.firstOrNull { it.key == key } ?: return@forEach
                val pair = entry.substringAfter(':')
                if ('=' !in pair) return@forEach
                val param = pair.substringBefore('=').trim()
                val value = pair.substringAfter('=').trim()
                if (param.isEmpty() || value.isEmpty()) return@forEach
                if (param.equals(REDIRECT_KEY, ignoreCase = true)) {
                    redirects[retailer] = value
                } else {
                    byRetailer.getOrPut(retailer) { mutableMapOf() }[param] = value
                }
            }
            return AffiliateConfig(byRetailer, redirects)
        }
    }
}

class PriceCompareUrlBuilder(private val affiliates: AffiliateConfig = AffiliateConfig()) {

    fun links(bottle: Bottle): List<PriceCompareLink> {
        val query = searchQuery(bottle) ?: return emptyList()
        return PriceRetailer.entries.map { linkFor(it, query) }
    }

    fun quickBuyLinks(bottle: Bottle): List<PriceCompareLink> {
        val query = searchQuery(bottle) ?: return emptyList()
        return PriceRetailer.quickBuyPartners.map { linkFor(it, query) }
    }

    fun partnerLinks(bottle: Bottle): List<PriceCompareLink> {
        val query = searchQuery(bottle) ?: return emptyList()
        return PriceRetailer.partnersByPriority.map { linkFor(it, query) }
    }

    fun comparatorLinks(bottle: Bottle): List<PriceCompareLink> {
        val query = searchQuery(bottle) ?: return emptyList()
        return PriceRetailer.comparatorsByPriority.map { linkFor(it, query) }
    }

    private fun linkFor(retailer: PriceRetailer, query: String): PriceCompareLink =
        PriceCompareLink(
            label = retailer.label,
            url = url(retailer, query),
            retailer = retailer,
            affiliated = affiliates.isAffiliated(retailer),
        )

    fun url(retailer: PriceRetailer, query: String): String {
        val plus = plusEncode(query)
        val encoded = query.urlEncode()
        val slug = pathSlug(query)
        val base = when (retailer) {
            PriceRetailer.VANDB -> "https://www.vandb.fr/recherche?q=$plus"
            PriceRetailer.JOUR1VIN -> "https://www.1jour1vin.com/fr?sf-term=$plus"
            PriceRetailer.NICOLAS -> "https://www.nicolas.com/fr/search/?text=$plus"
            PriceRetailer.VINATIS -> "https://www.vinatis.com/?s=$plus"
            PriceRetailer.LAVINIA -> "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=$plus"
            PriceRetailer.MILLESIMA -> "https://www.millesima.fr/search?searchTerm=$plus"
            PriceRetailer.IDEALWINE -> "https://www.idealwine.com/fr/acheter-du-vin/recherche-$slug"
            PriceRetailer.AVENUE_DES_VINS -> "https://www.avenuedesvins.fr/fr/recherche?s=$plus"
            PriceRetailer.TWIL -> "https://www.twil.fr/twilsearch/preview/?q=$plus"
            PriceRetailer.VENTE_A_LA_PROPRIETE ->
                "https://www.ventealapropriete.com/fr/resultats-de-recherche?query=$plus"
            PriceRetailer.CHATEAUNET -> "https://www.chateaunet.com/catalogsearch/result/?q=$plus"
            PriceRetailer.LE_PETIT_BALLON -> "https://www.lepetitballon.com/search?q=$plus"
            PriceRetailer.CHAIS_DOEUVRE -> "https://www.chaisdoeuvre.fr/search?q=$plus"
            PriceRetailer.VIVINO -> "https://www.vivino.com/search/wines?q=$encoded"
            PriceRetailer.WINE_SEARCHER -> "https://www.wine-searcher.com/find/$plus"
            PriceRetailer.AMAZON -> "https://www.amazon.fr/s?k=$plus+vin"
            PriceRetailer.GOOGLE -> "https://www.google.com/search?q=$encoded+prix+vin"
        }
        val withParams = appendParams(base, affiliates.paramsFor(retailer))
        val template = affiliates.redirectTemplate(retailer) ?: return withParams
        return applyRedirect(template, withParams)
    }

    private fun appendParams(base: String, extra: List<Pair<String, String>>): String {
        if (extra.isEmpty()) return base
        val separator = if ('?' in base) "&" else "?"
        return base + separator + extra.joinToString("&") { (k, v) ->
            "${k.urlEncode()}=${v.urlEncode()}"
        }
    }

    /**
     * Substitutes `{url}` with the percent-encoded destination. Non-https templates
     * are rejected at parse time; this still guards the final string.
     */
    internal fun applyRedirect(template: String, destination: String): String {
        if (!template.startsWith("https://")) return destination
        return template.replace("{url}", destination.urlEncode())
    }

    private fun plusEncode(query: String): String =
        query.trim().split(Regex("\\s+")).joinToString("+") { it.urlEncode() }

    /** iDealwine path slug: spaces → `_`, each token percent-encoded. */
    private fun pathSlug(query: String): String =
        query.trim().split(Regex("\\s+")).joinToString("_") { it.urlEncode() }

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
