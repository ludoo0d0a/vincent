package fr.geoking.vincent.data

import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor

/**
 * Years after vintage for the start and end of a typical drinking window.
 * Consistent with the prose aging hints in [WineGuideCatalog].
 */
data class AgingBand(
    /** First good drinking year offset (inclusive), e.g. 5 ? vintage+5. */
    val fromYears: Int,
    /** Last good drinking year offset (inclusive), e.g. 20 ? vintage+20. */
    val toYears: Int,
) {
    init {
        require(fromYears >= 0 && toYears >= fromYears) { "Invalid band: $this" }
    }
}

/**
 * Offline aging-band lookup: appellation / region keywords, then grapes, then
 * per-colour fallbacks. Never invents years for non-vintage bottles — callers
 * must have a numeric vintage before applying a band.
 */
object AgingEstimate {

    /**
     * Resolve a typical aging band for a bottle's metadata.
     * Preference order: specific appellation keyword ? region guide entry ?
     * grape ? colour fallback.
     */
    fun estimateBand(
        appellation: String,
        provenance: String,
        color: WineColor,
        grapes: List<String>,
        category: WineCategory,
    ): AgingBand {
        val haystack = fold(
            listOf(appellation, provenance, category.name).joinToString(" "),
        )
        matchKeyword(haystack, color)?.let { return it }

        for (grape in grapes) {
            grapeBands[fold(grape)]?.let { return it }
            // Partial: "Cabernet Sauvignon" → try each token pair / full fold
            grapeBands.entries.firstOrNull { (key, _) ->
                fold(grape).contains(key) || key.contains(fold(grape))
            }?.value?.let { return it }
        }

        categoryFallback(category, color)?.let { return it }
        return colorFallback(color)
    }

    /** Peak range as the middle third of [from, to] (calendar years). */
    fun peakRange(from: Int, to: Int): Pair<Int, Int> {
        if (to <= from) return from to from
        val span = to - from
        if (span <= 2) {
            val mid = from + span / 2
            return mid to mid
        }
        val third = (span / 3).coerceAtLeast(1)
        val peakFrom = from + third
        val peakTo = (to - third).coerceAtLeast(peakFrom)
        return peakFrom to peakTo
    }

    // --- curated keyword bands (appellation / region), colour-aware when needed ---

    private data class KeywordRule(
        val needles: List<String>,
        val bandFor: (WineColor) -> AgingBand?,
    )

    private val keywordRules: List<KeywordRule> = listOf(
        // Bordeaux grands crus / Médoc
        KeywordRule(listOf("pauillac")) { c -> if (c == WineColor.RED) AgingBand(8, 25) else null },
        KeywordRule(listOf("margaux", "saint-julien", "st-julien", "saint-estephe", "st-estephe")) { c ->
            if (c == WineColor.RED) AgingBand(6, 20) else null
        },
        KeywordRule(listOf("saint-emilion", "st-emilion", "pomerol")) { c ->
            if (c == WineColor.RED) AgingBand(5, 20) else null
        },
        KeywordRule(listOf("sauternes", "barsac")) { AgingBand(10, 30) },
        KeywordRule(listOf("medoc", "haut-medoc", "graves", "pessac")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(5, 18)
                WineColor.WHITE -> AgingBand(2, 8)
                else -> null
            }
        },
        KeywordRule(listOf("bordeaux")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(5, 20)
                WineColor.WHITE -> AgingBand(2, 8)
                WineColor.ROSE -> AgingBand(1, 3)
                else -> null
            }
        },
        // Beaujolais
        KeywordRule(listOf("morgon", "moulin-a-vent", "moulin a vent")) { AgingBand(3, 8) },
        KeywordRule(listOf("beaujolais", "fleurie", "brouilly", "julienas", "chiroubles", "regnie")) {
            AgingBand(1, 4)
        },
        // Bourgogne
        KeywordRule(listOf("chablis")) { AgingBand(2, 8) },
        KeywordRule(listOf("meursault", "puligny", "montrachet", "corton-charlemagne")) { AgingBand(4, 12) },
        KeywordRule(listOf("vosne", "chambertin", "romanee", "richebourg", "clos de vougeot")) { c ->
            if (c == WineColor.RED) AgingBand(6, 20) else null
        },
        KeywordRule(listOf("bourgogne", "burgundy", "beaune", "nuits", "macon", "pouilly-fuisse")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(3, 12)
                WineColor.WHITE -> AgingBand(2, 8)
                else -> null
            }
        },
        // Champagne — vintage only (caller must have a year)
        KeywordRule(listOf("champagne", "reims", "epernay")) { c ->
            when (c) {
                WineColor.SPARKLING, WineColor.ROSE, WineColor.WHITE -> AgingBand(5, 15)
                else -> AgingBand(5, 15)
            }
        },
        // Provence
        KeywordRule(listOf("bandol")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(5, 15)
                WineColor.ROSE -> AgingBand(1, 3)
                else -> AgingBand(2, 6)
            }
        },
        KeywordRule(listOf("provence", "cotes de provence", "cassis", "palette")) { c ->
            when (c) {
                WineColor.ROSE -> AgingBand(1, 2)
                WineColor.RED -> AgingBand(3, 10)
                else -> AgingBand(1, 4)
            }
        },
        // Rhône
        KeywordRule(listOf("hermitage", "cote-rotie", "cote rotie", "chateauneuf")) { c ->
            if (c == WineColor.RED) AgingBand(6, 20) else AgingBand(3, 10)
        },
        KeywordRule(listOf("gigondas", "vacqueyras", "rasteau", "crozes")) { c ->
            if (c == WineColor.RED) AgingBand(4, 12) else AgingBand(2, 6)
        },
        KeywordRule(listOf("rhone", "cotes-du-rhone", "cotes du rhone")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(3, 12)
                WineColor.WHITE -> AgingBand(2, 6)
                WineColor.ROSE -> AgingBand(1, 3)
                else -> AgingBand(2, 8)
            }
        },
        // Loire
        KeywordRule(listOf("sancerre", "pouilly-fume", "pouilly fume", "muscadet")) { AgingBand(1, 4) },
        KeywordRule(listOf("vouvray", "savennieres", "layon", "quarts de chaume")) { AgingBand(5, 20) },
        KeywordRule(listOf("chinon", "bourgueil", "saumur")) { c ->
            if (c == WineColor.RED) AgingBand(3, 10) else AgingBand(2, 6)
        },
        KeywordRule(listOf("loire", "anjou", "touraine")) { c ->
            when (c) {
                WineColor.WHITE -> AgingBand(1, 8)
                WineColor.RED -> AgingBand(2, 8)
                WineColor.ROSE -> AgingBand(1, 3)
                else -> AgingBand(1, 6)
            }
        },
        // Alsace / Savoie / Jura / Languedoc / Sud-Ouest
        KeywordRule(listOf("alsace", "riesling")) { AgingBand(3, 15) },
        KeywordRule(listOf("savoie", "apremont", "roussette")) { AgingBand(1, 5) },
        KeywordRule(listOf("jura", "arbois", "vin jaune")) { AgingBand(5, 20) },
        KeywordRule(listOf("cahors", "madiran")) { AgingBand(5, 15) },
        KeywordRule(listOf("languedoc", "roussillon", "corbieres", "minervois", "faugeres")) { c ->
            when (c) {
                WineColor.RED -> AgingBand(3, 10)
                else -> AgingBand(1, 5)
            }
        },
        // World
        KeywordRule(listOf("barolo", "barbaresco")) { AgingBand(8, 25) },
        KeywordRule(listOf("chianti", "brunello", "toscane", "tuscany")) { AgingBand(4, 15) },
        KeywordRule(listOf("rioja")) { AgingBand(3, 15) },
    )

    private val grapeBands: Map<String, AgingBand> = mapOf(
        "cabernet sauvignon" to AgingBand(5, 20),
        "cabernet" to AgingBand(5, 18),
        "merlot" to AgingBand(3, 12),
        "pinot noir" to AgingBand(3, 12),
        "syrah" to AgingBand(4, 15),
        "shiraz" to AgingBand(4, 15),
        "nebbiolo" to AgingBand(8, 25),
        "sangiovese" to AgingBand(4, 15),
        "malbec" to AgingBand(3, 12),
        "tannat" to AgingBand(5, 15),
        "gamay" to AgingBand(1, 4),
        "grenache" to AgingBand(3, 10),
        "mourvedre" to AgingBand(5, 15),
        "tempranillo" to AgingBand(3, 12),
        "chardonnay" to AgingBand(2, 8),
        "sauvignon blanc" to AgingBand(1, 4),
        "sauvignon" to AgingBand(1, 4),
        "riesling" to AgingBand(3, 15),
        "chenin" to AgingBand(3, 15),
        "chenin blanc" to AgingBand(3, 15),
        "semillon" to AgingBand(5, 20),
        "viognier" to AgingBand(2, 6),
        "gewurztraminer" to AgingBand(3, 10),
        "pinot gris" to AgingBand(2, 8),
        "pinot grigio" to AgingBand(1, 4),
    )

    private fun matchKeyword(haystack: String, color: WineColor): AgingBand? {
        for (rule in keywordRules) {
            if (rule.needles.any { it in haystack }) {
                rule.bandFor(color)?.let { return it }
            }
        }
        return null
    }

    private fun categoryFallback(category: WineCategory, color: WineColor): AgingBand? = when (category) {
        WineCategory.BORDEAUX -> when (color) {
            WineColor.RED -> AgingBand(5, 18)
            WineColor.WHITE -> AgingBand(2, 8)
            WineColor.ROSE -> AgingBand(1, 3)
            WineColor.SPARKLING -> AgingBand(2, 6)
        }
        WineCategory.BOURGOGNE -> when (color) {
            WineColor.RED -> AgingBand(3, 12)
            WineColor.WHITE -> AgingBand(2, 8)
            else -> AgingBand(2, 6)
        }
        WineCategory.RHONE -> when (color) {
            WineColor.RED -> AgingBand(3, 12)
            WineColor.WHITE -> AgingBand(2, 6)
            WineColor.ROSE -> AgingBand(1, 3)
            else -> AgingBand(2, 8)
        }
        WineCategory.PROVENCE -> when (color) {
            WineColor.ROSE -> AgingBand(1, 2)
            WineColor.RED -> AgingBand(3, 10)
            else -> AgingBand(1, 4)
        }
        WineCategory.LOIRE -> when (color) {
            WineColor.WHITE -> AgingBand(1, 6)
            WineColor.RED -> AgingBand(2, 8)
            WineColor.ROSE -> AgingBand(1, 3)
            else -> AgingBand(1, 5)
        }
        WineCategory.CHAMPAGNE -> AgingBand(5, 15)
        WineCategory.OTHER -> null
    }

    /** Sensible per-colour defaults when nothing else matches. */
    fun colorFallback(color: WineColor): AgingBand = when (color) {
        WineColor.RED -> AgingBand(3, 12)
        WineColor.WHITE -> AgingBand(1, 5)
        WineColor.ROSE -> AgingBand(1, 2)
        WineColor.SPARKLING -> AgingBand(1, 5)
    }

    private fun fold(text: String): String =
        WineGuideCatalog.foldAccents(text.lowercase().trim())
}
