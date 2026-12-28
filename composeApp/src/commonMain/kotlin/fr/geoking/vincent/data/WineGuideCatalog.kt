package fr.geoking.vincent.data

import fr.geoking.vincent.model.WineColor

/** Kind of offline guide entry. */
enum class WineGuideKind(val labelFr: String) {
    GRAPE("C\u00E9page"),
    REGION("R\u00E9gion & appellation"),
}

/**
 * Visual profile gauges on a 0-5 scale.
 * Null means the axis is not meaningful for this entry (e.g. tannins on a blanc sec l\u00E9ger).
 */
data class WineGuideProfile(
    /** sec (0) <-> moelleux (5) */
    val sweetness: Int? = null,
    /** l\u00E9ger (0) <-> puissant (5) */
    val body: Int? = null,
    /** acidit\u00E9 faible (0) <-> vive (5) */
    val acidity: Int? = null,
    /** tanins souples (0) <-> fermes (5) */
    val tannins: Int? = null,
) {
    init {
        listOf(sweetness, body, acidity, tannins).forEach { v ->
            require(v == null || v in 0..5) { "Profile gauges must be 0-5, got $v" }
        }
    }
}

/** One curated offline reference card (grape or region/appellation). */
data class WineGuideEntry(
    val id: String,
    val name: String,
    val kind: WineGuideKind,
    val colors: List<WineColor>,
    /** Short plain-French answer to everyday questions (sec ? puissant ? ...). */
    val summary: String,
    val profile: WineGuideProfile,
    /** Serving temperature in C, inclusive range. */
    val servingTempC: IntRange,
    /** Typical aging window, plain French. */
    val aging: String,
    val aromas: List<String>,
    val pairings: List<String>,
    /** Extra searchable style words (sec, fort, fruit\u00E9, tannique...). */
    val keywords: List<String> = emptyList(),
)

/**
 * 100 % offline wine basics catalogue - major c\u00E9pages & classic regions/appellations.
 * No network / AI dependency.
 */
object WineGuideCatalog {

    val entries: List<WineGuideEntry> by lazy { grapes + regions }

    fun grapes(): List<WineGuideEntry> = grapes
    fun regions(): List<WineGuideEntry> = regions

    fun byId(id: String): WineGuideEntry? = entries.firstOrNull { it.id == id }

    /**
     * Instant search + filters.
     * Query matches name, summary, aromas, pairings, aging, keywords, kind label,
     * and colour labels - accent-insensitive, case-insensitive.
     */
    fun search(
        query: String,
        kind: WineGuideKind? = null,
        color: WineColor? = null,
    ): List<WineGuideEntry> {
        val q = foldAccents(query.trim().lowercase())
        return entries.asSequence()
            .filter { kind == null || it.kind == kind }
            .filter { color == null || color in it.colors }
            .filter { q.isEmpty() || it.matchesQuery(q) }
            .toList()
    }

    private fun WineGuideEntry.matchesQuery(foldedQuery: String): Boolean {
        val haystack = buildList {
            add(name)
            add(summary)
            add(kind.labelFr)
            add(aging)
            addAll(aromas)
            addAll(pairings)
            addAll(keywords)
            addAll(colors.map { colorSearchLabel(it) })
            profile.sweetness?.let { if (it <= 1) add("sec"); if (it >= 4) add("doux"); if (it >= 3) add("moelleux") }
            profile.body?.let { if (it <= 1) add("l\u00E9ger"); if (it >= 4) { add("puissant"); add("fort") } }
            profile.acidity?.let { if (it >= 4) add("acidit\u00E9"); if (it >= 4) add("vif") }
            profile.tannins?.let { if (it >= 3) add("tannique"); if (it >= 4) add("tanins") }
        }.joinToString(" ")
        return foldAccents(haystack.lowercase()).contains(foldedQuery)
    }

    private fun colorSearchLabel(c: WineColor): String = when (c) {
        WineColor.RED -> "rouge"
        WineColor.WHITE -> "blanc"
        WineColor.ROSE -> "rose"
        WineColor.SPARKLING -> "effervescent p\u00E9tillant champagne sparkling"
    }

    /** Strip common French diacritics for tolerant matching. */
    fun foldAccents(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(ACCENT_FOLD[ch] ?: ch)
        }
        return sb.toString()
    }

    // Built with explicit Unicode escapes so the source stays ASCII-safe on disk.
    private val ACCENT_FOLD: Map<Char, Char> = mapOf(
        '\u00E0' to 'a', '\u00E1' to 'a', '\u00E2' to 'a', '\u00E4' to 'a', '\u00E3' to 'a', '\u00E5' to 'a', '\u0101' to 'a',
        '\u00E8' to 'e', '\u00E9' to 'e', '\u00EA' to 'e', '\u00EB' to 'e', '\u0113' to 'e', '\u0117' to 'e', '\u0119' to 'e',
        '\u00EC' to 'i', '\u00ED' to 'i', '\u00EE' to 'i', '\u00EF' to 'i', '\u012B' to 'i',
        '\u00F2' to 'o', '\u00F3' to 'o', '\u00F4' to 'o', '\u00F6' to 'o', '\u00F5' to 'o', '\u00F8' to 'o', '\u014D' to 'o',
        '\u00F9' to 'u', '\u00FA' to 'u', '\u00FB' to 'u', '\u00FC' to 'u', '\u016B' to 'u',
        '\u00FD' to 'y', '\u00FF' to 'y',
        '\u00E7' to 'c',
        '\u00F1' to 'n',
        '\u00C0' to 'A', '\u00C1' to 'A', '\u00C2' to 'A', '\u00C4' to 'A', '\u00C3' to 'A', '\u00C5' to 'A', '\u0100' to 'A',
        '\u00C8' to 'E', '\u00C9' to 'E', '\u00CA' to 'E', '\u00CB' to 'E', '\u0112' to 'E', '\u0116' to 'E', '\u0118' to 'E',
        '\u00CC' to 'I', '\u00CD' to 'I', '\u00CE' to 'I', '\u00CF' to 'I', '\u012A' to 'I',
        '\u00D2' to 'O', '\u00D3' to 'O', '\u00D4' to 'O', '\u00D6' to 'O', '\u00D5' to 'O', '\u00D8' to 'O', '\u014C' to 'O',
        '\u00D9' to 'U', '\u00DA' to 'U', '\u00DB' to 'U', '\u00DC' to 'U', '\u016A' to 'U',
        '\u00DD' to 'Y', '\u0178' to 'Y',
        '\u00C7' to 'C',
        '\u00D1' to 'N',
    )

    // -- C\u00E9pages (~20) -------------------------------------------------------

    private val grapes: List<WineGuideEntry> = listOf(
        entry(
            id = "chardonnay",
            name = "Chardonnay",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE, WineColor.SPARKLING),
            summary = "C\u00E9page blanc polyvalent, le plus souvent sec. En Bourgogne (Chablis, Meursault) il est vif et min\u00E9ral ; en Champagne il apporte finesse ; en climat chaud il devient plus rond, beurre, presque opulent - sans \u00EAtre moelleux sauf vins de dessert rares.",
            profile = WineGuideProfile(sweetness = 1, body = 3, acidity = 3, tannins = null),
            servingTempC = 10..12,
            aging = "1-8 ans (grands crus : 10-15 ans)",
            aromas = listOf("pomme", "citron", "beurre", "vanille", "pierre a fusil"),
            pairings = listOf("volaille cr\u00E8me", "fruits de mer", "fromages a p\u00E2te press\u00E9e"),
            keywords = listOf("sec", "beurre", "min\u00E9ral", "bourgogne", "chablis"),
        ),
        entry(
            id = "sauvignon-blanc",
            name = "Sauvignon Blanc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            summary = "Blanc typiquement sec, aromatique et vif. Loire (Sancerre, Pouilly-Fum\u00E9) et Bordeaux blanc : herbace, agrumes, parfois fume. Rarement doux (quelques liquoreux de Loire).",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 4, tannins = null),
            servingTempC = 8..10,
            aging = "1-5 ans",
            aromas = listOf("pamplemousse", "buis", "fruit de la passion", "silex"),
            pairings = listOf("ch\u00E8vre", "hu\u00EEtres", "cuisine asiatique"),
            keywords = listOf("sec", "vif", "aromatique", "l\u00E9ger", "sancerre"),
        ),
        entry(
            id = "riesling",
            name = "Riesling",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            summary = "En Alsace, souvent sec et tranchant ; existe aussi en demi-sec / vendanges tardives. Jamais \"fort\" au sens tannique - plut\u00F4t nerveux, p\u00E9trole avec l'\u00E2ge, grande aptitude au vieillissement.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 5, tannins = null),
            servingTempC = 8..10,
            aging = "3-20 ans selon le style",
            aromas = listOf("citron", "p\u00E9trole", "fleurs blanches", "abricot"),
            pairings = listOf("choucroute", "poisson grill\u00E9", "fromage de munster"),
            keywords = listOf("sec", "vif", "alsace", "min\u00E9ral", "acide"),
        ),
        entry(
            id = "gewurztraminer",
            name = "Gewurztraminer",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            summary = "Blanc aromatique d'Alsace : souvent demi-sec \u00E0 moelleux, rarement \"sec osseux\". Corps ample, faible acidit\u00E9 per\u00E7ue, notes de litchi et rose. Pas tannique.",
            profile = WineGuideProfile(sweetness = 3, body = 4, acidity = 1, tannins = null),
            servingTempC = 8..10,
            aging = "2-10 ans",
            aromas = listOf("litchi", "rose", "\u00E9pic\u00E9s douces", "mangue"),
            pairings = listOf("cuisine asiatique", "foie gras", "fromages forts"),
            keywords = listOf("doux", "aromatique", "moelleux", "alsace", "\u00E9pic\u00E9"),
        ),
        entry(
            id = "chenin-blanc",
            name = "Chenin Blanc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE, WineColor.SPARKLING),
            summary = "C\u00E9page de Loire extr\u00EAmement polyvalent : sec (Savenni\u00E8res), demi-sec, moelleux (Coteaux du Layon) ou effervescent (Vouvray). Acidite \u00E9lev\u00E9e - tient bien le temps.",
            profile = WineGuideProfile(sweetness = 2, body = 3, acidity = 4, tannins = null),
            servingTempC = 8..12,
            aging = "2-25 ans selon le sucre",
            aromas = listOf("pomme", "coing", "miel", "acacia"),
            pairings = listOf("poisson en sauce", "foie gras", "fromage de ch\u00E8vre"),
            keywords = listOf("sec", "moelleux", "loire", "vif", "vouvray"),
        ),
        entry(
            id = "viognier",
            name = "Viognier",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            summary = "Blanc sec mais opulent (Condrieu, Languedoc) : floral, p\u00EAche, faible acidit\u00E9 relative, corps moyen \u00E0 plein. Pas \"fort\" comme un rouge, mais plus ample qu'un Sauvignon.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 2, tannins = null),
            servingTempC = 10..12,
            aging = "2-8 ans",
            aromas = listOf("p\u00EAche", "abricot", "violette", "miel"),
            pairings = listOf("volaille r\u00F4tie", "curry doux", "fromages a p\u00E2te molle"),
            keywords = listOf("sec", "floral", "rond", "condrieu", "puissant"),
        ),
        entry(
            id = "pinot-gris",
            name = "Pinot Gris",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            summary = "En Alsace : souvent sec \u00E0 moelleux, corps plein, fum\u00E9 / fruits jaunes. Moins aromatique que le Gewurz, plus gras que le Riesling. Version italienne (Pinot Grigio) plus l\u00E9g\u00E8re et seche.",
            profile = WineGuideProfile(sweetness = 2, body = 3, acidity = 2, tannins = null),
            servingTempC = 10..12,
            aging = "2-12 ans",
            aromas = listOf("poire", "fume", "miel", "fruits secs"),
            pairings = listOf("viandes blanches", "foie gras", "cuisine fusion"),
            keywords = listOf("sec", "moelleux", "rond", "alsace", "gras"),
        ),
        entry(
            id = "pinot-noir",
            name = "Pinot Noir",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE, WineColor.SPARKLING),
            summary = "Rouge fin, rarement \"fort\" ni tr\u00E8s tannique. Bourgogne : l\u00E9ger \u00E0 moyen, fruit\u00E9, acidit\u00E9 pr\u00E9sente. A servir frais. En Champagne (assemblage) il structure sans alourdir.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 4, tannins = 2),
            servingTempC = 14..16,
            aging = "3-15 ans (grands crus : 20 ans+)",
            aromas = listOf("cerise", "fraise", "sous-bois", "violette"),
            pairings = listOf("volaille", "canard", "champignons", "fromages a p\u00E2te molle"),
            keywords = listOf("sec", "l\u00E9ger", "fruit\u00E9", "bourgogne", "fin"),
        ),
        entry(
            id = "cabernet-sauvignon",
            name = "Cabernet Sauvignon",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge sec, souvent puissant et tannique (M\u00E9doc, Napa). Cassis, poivron, graphite. Demande de l'\u00E2ge pour s'assouplir. \"Fort\" au sens structure / alcool, oui - surtout en climat chaud.",
            profile = WineGuideProfile(sweetness = 0, body = 5, acidity = 3, tannins = 5),
            servingTempC = 16..18,
            aging = "5-25 ans",
            aromas = listOf("cassis", "poivron", "c\u00E8dre", "graphite"),
            pairings = listOf("agneau", "entrec\u00F4te", "fromages affin\u00E9s"),
            keywords = listOf("sec", "fort", "puissant", "tannique", "bordeaux"),
        ),
        entry(
            id = "merlot",
            name = "Merlot",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge sec plus souple que le Cabernet : prune, chocolat, tanins ronds. Rive droite de Bordeaux (Pomerol, Saint-\u00C9milion). Peut \u00EAtre moyen \u00E0 puissant, rarement aust\u00E8re.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 2, tannins = 3),
            servingTempC = 16..18,
            aging = "4-20 ans",
            aromas = listOf("prune", "cerise noire", "chocolat", "r\u00E9glisse"),
            pairings = listOf("viandes mijot\u00E9es", "pasta", "fromages mi-durs"),
            keywords = listOf("sec", "rond", "souple", "bordeaux", "fruit\u00E9"),
        ),
        entry(
            id = "syrah",
            name = "Syrah",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge sec du Rh\u00F4ne nord (C\u00F4te-R\u00F4tie, Hermitage) : poivre, violette, viande fum\u00E9e. Corps plein, tanins pr\u00E9sents - oui, plut\u00F4t puissant / \"fort\", surtout en sud chaud (Shiraz).",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "5-20 ans",
            aromas = listOf("poivre noir", "violette", "myrtille", "olive noire"),
            pairings = listOf("gibier", "grillades", "fromages de caract\u00E8re"),
            keywords = listOf("sec", "fort", "puissant", "\u00E9pic\u00E9", "rh\u00F4ne", "tannique"),
        ),
        entry(
            id = "grenache",
            name = "Grenache",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            summary = "C\u00E9page m\u00E9diterran\u00E9en (Ch\u00E2teauneuf, Priorat, roses de Provence) : alcool souvent \u00E9lev\u00E9, fruit rouge confitur\u00E9, tanins moyens. Sec, mais chaleureux - \"fort\" surtout en degr\u00E9.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 2, tannins = 2),
            servingTempC = 14..17,
            aging = "3-15 ans",
            aromas = listOf("fraise", "frambois\u00E9", "herbes de garrigue", "r\u00E9glisse"),
            pairings = listOf("agneau provencal", "tapas", "cuisine m\u00E9diterran\u00E9enne"),
            keywords = listOf("sec", "fort", "chaleureux", "fruit\u00E9", "rh\u00F4ne", "provence"),
        ),
        entry(
            id = "gamay",
            name = "Gamay",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "C\u00E9page du Beaujolais : rouge sec, l\u00E9ger, tr\u00E8s fruit\u00E9, peu tannique. A boire frais et souvent jeune (Nouveau, Villages). Pas \"fort\" - plut\u00F4t digeste et gouleyant.",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 3, tannins = 1),
            servingTempC = 12..14,
            aging = "1-5 ans (crus : jusqu'\u00E0 8-10 ans)",
            aromas = listOf("cerise", "banane", "bonbon anglais", "pivoine"),
            pairings = listOf("charcuterie", "poulet", "fromages frais"),
            keywords = listOf("sec", "l\u00E9ger", "fruit\u00E9", "beaujolais", "gouleyant"),
        ),
        entry(
            id = "malbec",
            name = "Malbec",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge sec : en Cahors (Cot) il est sombre et tannique ; en Argentine plus fruit\u00E9 et accessible. Corps moyen \u00E0 plein - peut \u00EAtre puissant.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "4-15 ans",
            aromas = listOf("pruneau", "violette", "poivre", "cacao"),
            pairings = listOf("b\u0153uf", "cassoulet", "fromages affin\u00E9s"),
            keywords = listOf("sec", "puissant", "tannique", "cahors", "fort"),
        ),
        entry(
            id = "cabernet-franc",
            name = "Cabernet Franc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge sec de Loire (Chinon, Bourgueil) et rive droite bordelaise : plus l\u00E9ger que le Cabernet Sauvignon, notes de frambois\u00E9 et poivron, tanins moyens, fra\u00EEcheur.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 15..17,
            aging = "3-15 ans",
            aromas = listOf("frambois\u00E9", "poivron", "graphite", "violette"),
            pairings = listOf("viandes blanches", "l\u00E9gumes r\u00F4tis", "fromages de ch\u00E8vre"),
            keywords = listOf("sec", "vif", "loire", "fruit\u00E9", "chinon"),
        ),
        entry(
            id = "mourvedre",
            name = "Mourv\u00E8dre",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "Rouge m\u00E9diterran\u00E9en (Bandol, Rh\u00F4ne sud) : sec, puissant, tannique, notes de gibier et fruits noirs. Oui, plut\u00F4t \"fort\" - demande du temps et des plats corses.",
            profile = WineGuideProfile(sweetness = 0, body = 5, acidity = 3, tannins = 5),
            servingTempC = 16..18,
            aging = "6-20 ans",
            aromas = listOf("m\u00FBre", "cuir", "garrigue", "poivre"),
            pairings = listOf("daube", "gibier", "fromages tr\u00E8s affin\u00E9s"),
            keywords = listOf("sec", "fort", "puissant", "tannique", "bandol"),
        ),
        entry(
            id = "sangiovese",
            name = "Sangiovese",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "C\u00E9page de Toscane (Chianti, Brunello) : rouge sec, acidit\u00E9 haute, cerise, herbes. Corps moyen ; tanins pr\u00E9sents mais pas \"monstres\". Pas moelleux.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 16..18,
            aging = "4-20 ans",
            aromas = listOf("cerise", "tomate", "herbes", "cuir"),
            pairings = listOf("pasta tomate", "osso buco", "pecorino"),
            keywords = listOf("sec", "vif", "toscane", "chianti", "fruit\u00E9"),
        ),
        entry(
            id = "nebbiolo",
            name = "Nebbiolo",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "C\u00E9page du Pi\u00E9mont (Barolo, Barbaresco) : couleur claire mais tanins tr\u00E8s fermes, acidit\u00E9 haute, rose et goudron. Sec, aust\u00E8re jeune - \"fort\" en structure, pas en alcool excessif.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 5, tannins = 5),
            servingTempC = 16..18,
            aging = "8-30 ans",
            aromas = listOf("rose", "cerise", "goudron", "truffe"),
            pairings = listOf("risotto", "gibier", "fromages affin\u00E9s"),
            keywords = listOf("sec", "tannique", "puissant", "barolo", "pi\u00E9mont", "fort"),
        ),
        entry(
            id = "tempranillo",
            name = "Tempranillo",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            summary = "C\u00E9page d'Espagne (Rioja, Ribera) : rouge sec, cerise, vanille (\u00E9levage), tanins moyens. Style allant du l\u00E9ger (joven) au plus puissant (gran reserva).",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 3),
            servingTempC = 16..18,
            aging = "3-20 ans",
            aromas = listOf("cerise", "vanille", "tabac", "prune"),
            pairings = listOf("tapas", "agneau", "jam\u00F3n"),
            keywords = listOf("sec", "rioja", "Espagne", "rond", "fruit\u00E9"),
        ),
        entry(
            id = "pinot-meunier",
            name = "Pinot Meunier",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.SPARKLING, WineColor.RED),
            summary = "C\u00E9page noir de Champagne (assemblages) : apporte fruit\u00E9 et souplesse. Rarement vinifi\u00E9 seul en rouge. Dans les bulles : sec (brut) le plus souvent, jamais tannique en bouche.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 3, tannins = 1),
            servingTempC = 8..10,
            aging = "1-8 ans (Champagne)",
            aromas = listOf("pomme rouge", "fraise", "brioche"),
            pairings = listOf("ap\u00E9ritif", "fruits de mer", "fromages frais"),
            keywords = listOf("sec", "champagne", "fruit\u00E9", "effervescent", "l\u00E9ger"),
        ),
    )

    // -- Regions & appellations (~18) ----------------------------------------

    private val regions: List<WineGuideEntry> = listOf(
        entry(
            id = "bordeaux",
            name = "Bordeaux",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.SPARKLING),
            summary = "Grande r\u00E9gion : rouges souvent secs, structur\u00E9s (Cabernet / Merlot) - oui, peuvent \u00EAtre \"forts\" et tanniques. Blancs secs (Graves) ou liquoreux (Sauternes). Pas une seule r\u00E9ponse : du Bordeaux g\u00E9n\u00E9rique fruit\u00E9 au grand cru de garde.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "Rouges : 5-30 ans - blancs secs : 2-10 ans",
            aromas = listOf("cassis", "c\u00E8dre", "prune", "vanille"),
            pairings = listOf("agneau", "entrec\u00F4te", "fromages affin\u00E9s"),
            keywords = listOf("sec", "fort", "puissant", "tannique", "cabernet", "merlot"),
        ),
        entry(
            id = "bourgogne",
            name = "Bourgogne",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE),
            summary = "Pinot Noir et Chardonnay quasi exclusifs. Rouges fins, rarement tr\u00E8s \"forts\" ; blancs secs, min\u00E9raux \u00E0 beurr\u00E9s. \u00C9l\u00E9gance avant puissance.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 4, tannins = 2),
            servingTempC = 12..16,
            aging = "3-20 ans selon le climat / cru",
            aromas = listOf("cerise", "sous-bois", "beurre", "pierre"),
            pairings = listOf("volaille", "escargots", "fromages locaux"),
            keywords = listOf("sec", "fin", "\u00E9l\u00E9gant", "pinot", "chardonnay"),
        ),
        entry(
            id = "vallee-du-rhone",
            name = "Vall\u00E9e du Rh\u00F4ne",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            summary = "Nord : Syrah puissante (Hermitage, C\u00F4te-R\u00F4tie). Sud : Grenache & co, plus chaleureux (Ch\u00E2teauneuf). Rouges secs, souvent corses - oui, plut\u00F4t forts. Blancs (Viognier, Marsanne) opulents.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 3, tannins = 3),
            servingTempC = 14..18,
            aging = "4-20 ans",
            aromas = listOf("poivre", "garrigue", "fruits noirs", "violette"),
            pairings = listOf("grillades", "daube", "fromages de caract\u00E8re"),
            keywords = listOf("sec", "fort", "puissant", "syrah", "grenache", "\u00E9pic\u00E9"),
        ),
        entry(
            id = "vallee-de-la-loire",
            name = "Vall\u00E9e de la Loire",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.ROSE, WineColor.SPARKLING),
            summary = "Mosa\u00EFque : Sauvignon secs et vifs (Sancerre), Chenin du sec au moelleux, Cabernet Franc fruit\u00E9s (Chinon). Globalement plus l\u00E9gers / frais que Bordeaux ou Rh\u00F4ne sud.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 4, tannins = 2),
            servingTempC = 8..16,
            aging = "1-20 ans selon le style",
            aromas = listOf("agrumes", "pomme", "frambois\u00E9", "silex"),
            pairings = listOf("ch\u00E8vre", "poisson", "charcuterie"),
            keywords = listOf("sec", "l\u00E9ger", "vif", "moelleux", "chenin", "sauvignon"),
        ),
        entry(
            id = "alsace",
            name = "Alsace",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.SPARKLING),
            summary = "Terre de blancs aromatiques (Riesling, Gewurz, Pinot Gris). Beaucoup de secs ; aussi vendanges tardives. Peu de rouges. Fraicheur et c\u00E9page avant puissance alcoolique.",
            profile = WineGuideProfile(sweetness = 2, body = 3, acidity = 4, tannins = null),
            servingTempC = 8..12,
            aging = "3-20 ans",
            aromas = listOf("fleurs", "agrumes", "\u00E9pic\u00E9s", "p\u00E9trole"),
            pairings = listOf("choucroute", "foie gras", "cuisine asiatique"),
            keywords = listOf("sec", "aromatique", "vif", "moelleux", "riesling"),
        ),
        entry(
            id = "champagne",
            name = "Champagne",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.SPARKLING),
            summary = "Effervescent : le Brut est sec (dosage bas). Blanc de blancs (Chardonnay) plus citronn\u00E9 ; blanc de noirs plus charnu. Pas tannique. Temp\u00E9rature bien fra\u00EEche.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 5, tannins = null),
            servingTempC = 8..10,
            aging = "3-15 ans apr\u00E8s d\u00E9gorgement (grands mill\u00E9simes plus)",
            aromas = listOf("brioche", "citron", "pomme", "amande"),
            pairings = listOf("ap\u00E9ritif", "hu\u00EEtres", "fruits de mer", "fromages frais"),
            keywords = listOf("sec", "effervescent", "brut", "vif", "bulles"),
        ),
        entry(
            id = "provence",
            name = "Provence",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.ROSE, WineColor.RED, WineColor.WHITE),
            summary = "Surtout connue pour ses ros\u00E9s secs, p\u00E2les, l\u00E9gers et fruit\u00E9s - pas \"forts\". Rouges de Bandol (Mourvedre) nettement plus puissants.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 3, tannins = 1),
            servingTempC = 8..14,
            aging = "Ros\u00E9s : 1-3 ans - Bandol rouge : 5-15 ans",
            aromas = listOf("fraise", "agrumes", "herbes de Provence", "p\u00EAche"),
            pairings = listOf("salades", "grillades estivales", "cuisine m\u00E9diterran\u00E9enne"),
            keywords = listOf("sec", "l\u00E9ger", "rose", "fruit\u00E9", "frais"),
        ),
        entry(
            id = "beaujolais",
            name = "Beaujolais",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED),
            summary = "Gamay : rouges secs, l\u00E9gers, fruit\u00E9s. Nouveau et Villages \u00E0 boire jeunes ; crus (Morgon, Moulin-a-Vent) un peu plus de structure. Rarement \"fort\".",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 3, tannins = 1),
            servingTempC = 12..14,
            aging = "1-8 ans",
            aromas = listOf("cerise", "bonbon", "iris", "r\u00E9glisse"),
            pairings = listOf("charcuterie", "volaille", "fromages doux"),
            keywords = listOf("sec", "l\u00E9ger", "fruit\u00E9", "gamay", "gouleyant"),
        ),
        entry(
            id = "languedoc-roussillon",
            name = "Languedoc-Roussillon",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE, WineColor.SPARKLING),
            summary = "Vaste sud : rouges souvent secs et g\u00E9n\u00E9reux (Grenache, Syrah, Carignan) - peuvent \u00EAtre puissants. Aussi blancs secs, roses, et vins doux naturels (Rivesaltes).",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 2, tannins = 3),
            servingTempC = 14..18,
            aging = "3-12 ans (VDN plus longs)",
            aromas = listOf("garrigue", "fruits noirs", "\u00E9pic\u00E9s", "soleil"),
            pairings = listOf("grillades", "cassoulet", "tapas"),
            keywords = listOf("sec", "fort", "puissant", "sud", "chaleureux"),
        ),
        entry(
            id = "sud-ouest",
            name = "Sud-Ouest",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE),
            summary = "Cahors (Malbec), Madiran (Tannat), Fronton, Juran\u00E7on (secs et moelleux). Rouges souvent tanniques et \"forts\" ; blancs de Juran\u00E7on du sec au liquoreux.",
            profile = WineGuideProfile(sweetness = 1, body = 4, acidity = 3, tannins = 4),
            servingTempC = 10..18,
            aging = "5-20 ans",
            aromas = listOf("pruneau", "\u00E9pic\u00E9s", "fruits confits", "noisette"),
            pairings = listOf("confit de canard", "magret", "fromages de brebis"),
            keywords = listOf("sec", "fort", "tannique", "moelleux", "cahors", "madiran"),
        ),
        entry(
            id = "jura",
            name = "Jura",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.SPARKLING),
            summary = "Savagnin (vin jaune oxydatif), Chardonnay, Poulsard, Trousseau. Blancs secs souvent typ\u00E9s noix ; rouges l\u00E9gers. Style unique, pas \"fort\" au sens sudiste.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 1),
            servingTempC = 12..16,
            aging = "5-50 ans (vin jaune)",
            aromas = listOf("noix", "curry", "fruits rouges", "sous-bois"),
            pairings = listOf("comt\u00E9", "volaille aux morilles", "cuisine jurassienne"),
            keywords = listOf("sec", "oxydatif", "min\u00E9ral", "jaune", "comt\u00E9"),
        ),
        entry(
            id = "savoie",
            name = "Savoie",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.SPARKLING),
            summary = "Blancs alpins secs et vifs (Jacqu\u00E8re, Altesse), rouges l\u00E9gers (Mondeuse). Fraicheur de montagne - plut\u00F4t l\u00E9gers, rarement puissants.",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 4, tannins = 1),
            servingTempC = 8..14,
            aging = "1-8 ans",
            aromas = listOf("fleur", "agrumes", "pierre", "poivre (Mondeuse)"),
            pairings = listOf("fondue", "raclette", "poisson de lac"),
            keywords = listOf("sec", "l\u00E9ger", "vif", "alpin", "frais"),
        ),
        entry(
            id = "corse",
            name = "Corse",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.ROSE, WineColor.WHITE),
            summary = "\u00CEle au climat chaud : Sciaccarellu, Niellucciu, Vermentinu. Rouges et ros\u00E9s secs, fruit\u00E9s a \u00E9pic\u00E9s ; blancs secs aromatiques. Corps moyen, soleil pr\u00E9sent.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 2),
            servingTempC = 10..17,
            aging = "2-10 ans",
            aromas = listOf("maquis", "fruits rouges", "agrumes", "herbes"),
            pairings = listOf("charcuterie corse", "agneau", "poissons grill\u00E9s"),
            keywords = listOf("sec", "fruit\u00E9", "m\u00E9diterran\u00E9en", "\u00E9pic\u00E9"),
        ),
        entry(
            id = "chablis",
            name = "Chablis",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE),
            summary = "Appellation bourguignonne 100 % Chardonnay : blanc sec, tranchant, min\u00E9ral (kimmeridgien). Jamais moelleux. Leger \u00E0 moyen, acidit\u00E9 haute - servi bien frais.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 5, tannins = null),
            servingTempC = 9..11,
            aging = "3-15 ans (grands crus)",
            aromas = listOf("citron", "hu\u00EEtre", "pierre a fusil", "pomme verte"),
            pairings = listOf("hu\u00EEtres", "fruits de mer", "ch\u00E8vre frais"),
            keywords = listOf("sec", "min\u00E9ral", "vif", "chardonnay", "l\u00E9ger"),
        ),
        entry(
            id = "sauternes",
            name = "Sauternes",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE),
            summary = "Appellation liquoreuse de Bordeaux (S\u00E9millon / Sauvignon, botrytis) : clairement moelleux / doux, pas sec. Corps ample, acidit\u00E9 qui \u00E9quilibre le sucre. Riche en bouche, pas tannique.",
            profile = WineGuideProfile(sweetness = 5, body = 4, acidity = 3, tannins = null),
            servingTempC = 8..10,
            aging = "10-50 ans+",
            aromas = listOf("miel", "abricot", "safran", "fruits confits"),
            pairings = listOf("foie gras", "roquefort", "desserts aux fruits"),
            keywords = listOf("doux", "moelleux", "liquoreux", "sucr\u00E9", "bordeaux"),
        ),
        entry(
            id = "toscane",
            name = "Toscane",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE),
            summary = "Chianti, Brunello, Super Tuscans : rouges secs \u00E0 base de Sangiovese (ou Cabernet). Acidite et tanins pr\u00E9sents - structur\u00E9s, pas forc\u00E9ment \"monstres\". Blancs (Vernaccia) secs.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 16..18,
            aging = "4-25 ans",
            aromas = listOf("cerise", "herbes", "cuir", "tabac"),
            pairings = listOf("pasta", "bistecca", "pecorino"),
            keywords = listOf("sec", "chianti", "sangiovese", "italien", "tannique"),
        ),
        entry(
            id = "piemont",
            name = "Pi\u00E9mont",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.SPARKLING),
            summary = "Barolo / Barbaresco (Nebbiolo) : rouges secs, tr\u00E8s tanniques - oui, \"forts\" en structure. Aussi Barbera fruit\u00E9e, Moscato doux, blancs (Arneis). Contrastes marqu\u00E9s.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 5, tannins = 5),
            servingTempC = 10..18,
            aging = "Barolo : 10-30 ans",
            aromas = listOf("rose", "truffe", "cerise", "goudron"),
            pairings = listOf("risotto", "truffe", "fromages affin\u00E9s"),
            keywords = listOf("sec", "fort", "tannique", "barolo", "puissant"),
        ),
        entry(
            id = "rioja",
            name = "Rioja",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            summary = "Espagne : Tempranillo dominant. Rouges secs, du joven fruit\u00E9 au gran reserva bois\u00E9. Corps moyen, tanins polis - rarement extr\u00EAme, mais peut \u00EAtre ample.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 3),
            servingTempC = 16..18,
            aging = "3-20 ans",
            aromas = listOf("cerise", "vanille", "coco", "tabac"),
            pairings = listOf("tapas", "agneau", "fromages de brebis"),
            keywords = listOf("sec", "Espagne", "tempranillo", "rond", "\u00E9levage"),
        ),
    )

    private fun entry(
        id: String,
        name: String,
        kind: WineGuideKind,
        colors: List<WineColor>,
        summary: String,
        profile: WineGuideProfile,
        servingTempC: IntRange,
        aging: String,
        aromas: List<String>,
        pairings: List<String>,
        keywords: List<String> = emptyList(),
    ) = WineGuideEntry(
        id = id,
        name = name,
        kind = kind,
        colors = colors,
        summary = summary,
        profile = profile,
        servingTempC = servingTempC,
        aging = aging,
        aromas = aromas,
        pairings = pairings,
        keywords = keywords,
    )
}
