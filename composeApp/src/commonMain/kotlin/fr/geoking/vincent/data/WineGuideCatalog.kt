package fr.geoking.vincent.data

import fr.geoking.vincent.model.WineColor

/** Kind of offline guide entry. */
enum class WineGuideKind(val labelFr: String) {
    GRAPE("Cépage"),
    REGION("Région & appellation"),
}

/** Visual profile gauges on a 0–5 scale. */
data class WineGuideProfile(
    /** Sec (0) ↔ moelleux (5). */
    val sweetness: Int,
    /** Léger (0) ↔ puissant (5). */
    val body: Int,
    /** Acidité faible (0) ↔ vive (5). */
    val acidity: Int,
    /** Tanins absents (0) ↔ fermes (5). */
    val tannins: Int,
) {
    init {
        require(listOf(sweetness, body, acidity, tannins).all { it in 0..5 }) {
            "Profile gauges must be 0–5: $this"
        }
    }
}

/** One curated offline reference card (grape or region/appellation). */
data class WineGuideEntry(
    val id: String,
    val name: String,
    val kind: WineGuideKind,
    /** Typical colours, the most common first. */
    val colors: List<WineColor>,
    /** Where the grape is grown, or where the region lies. */
    val origin: String,
    /** Short plain-French answer to everyday questions (sec ? puissant ? …). */
    val summary: String,
    val profile: WineGuideProfile,
    /** Serving temperature in °C, inclusive range. */
    val servingTempC: IntRange,
    /** Typical aging window, plain French. */
    val aging: String,
    val aromas: List<String>,
    val pairings: List<String>,
    /** Style words such as "sec", "fort", "doux", "fruité". */
    val styles: List<String> = emptyList(),
    /** Related appellations, grape names and synonyms. */
    val keywords: List<String> = emptyList(),
)

/**
 * 100 % offline wine basics catalogue: major cépages and classic regions/appellations.
 * No network or AI dependency.
 */
object WineGuideCatalog {

    val entries: List<WineGuideEntry> get() = all

    fun grapes(): List<WineGuideEntry> = grapes
    fun regions(): List<WineGuideEntry> = regions

    fun byId(id: String): WineGuideEntry? = all.firstOrNull { it.id == id }

    /**
     * Instant, accent-insensitive search with optional kind and colour filters.
     * Every meaningful word of [query] must match. Style words ("sec", "fort", "doux"…)
     * only match an entry's actual style, so a summary mentioning "pas tannique" is ignored.
     * Results are ranked with name matches first.
     */
    fun search(
        query: String,
        kind: WineGuideKind? = null,
        color: WineColor? = null,
    ): List<WineGuideEntry> {
        val filtered = index.asSequence().filter { doc ->
            (kind == null || doc.entry.kind == kind) && (color == null || color in doc.entry.colors)
        }
        val words = tokenize(query)
        val terms = words.filter { it !in STOP_WORDS }.ifEmpty { words }
        if (terms.isEmpty()) return filtered.map { it.entry }.toList()

        val phrase = terms.joinToString(" ")
        return filtered.mapNotNull { doc ->
            var score = 0
            for (term in terms) {
                score += doc.score(term) ?: return@mapNotNull null
            }
            if (doc.name == phrase) score += 100
            else if (doc.name.startsWith(phrase)) score += 20
            doc.entry to score
        }.sortedByDescending { it.second }.map { it.first }.toList()
    }

    private class Doc(
        val entry: WineGuideEntry,
        val name: String,
        val nameWords: Set<String>,
        val styles: Set<String>,
        val related: Set<String>,
        val facts: Set<String>,
        val summary: Set<String>,
    ) {
        fun score(term: String): Int? {
            STYLE_SYNONYMS[term]?.let { style -> return if (style in styles) 4 else null }
            return when {
                term in nameWords -> 10
                nameWords.any { it.startsWith(term) } -> 8
                related.any { it.startsWith(term) } || styles.any { it.startsWith(term) } -> 4
                facts.any { it.startsWith(term) } -> 2
                summary.any { it.startsWith(term) } -> 1
                else -> null
            }
        }
    }

    private fun buildDoc(e: WineGuideEntry): Doc {
        val p = e.profile
        val styles = buildSet {
            e.styles.flatMap(::tokenize).forEach { add(STYLE_SYNONYMS[it] ?: it) }
            if (p.sweetness <= 1) add("sec")
            if (p.sweetness >= 3) { add("doux"); add("moelleux") }
            if (p.body <= 2) add("leger")
            if (p.body >= 4 && p.sweetness <= 1) add("puissant")
            if (p.acidity >= 4) add("vif")
            if (p.tannins >= 4) add("tannique")
        }
        val nameWords = tokenize(e.name)
        return Doc(
            entry = e,
            name = nameWords.filter { it !in STOP_WORDS }.joinToString(" "),
            nameWords = nameWords.toSet(),
            styles = styles,
            related = (listOf(e.origin, e.kind.labelFr) + e.keywords + e.colors.map(::colorLabel))
                .flatMap(::tokenize).toSet(),
            facts = (e.aromas + e.pairings).flatMap(::tokenize).toSet(),
            summary = tokenize(e.summary).toSet(),
        )
    }

    private fun colorLabel(c: WineColor): String = when (c) {
        WineColor.RED -> "rouge"
        WineColor.WHITE -> "blanc"
        WineColor.ROSE -> "rosé"
        WineColor.SPARKLING -> "effervescent pétillant bulles"
    }

    private fun tokenize(text: String): List<String> {
        // Keep "corsé" (bodied) apart from "Corse" (Corsica) before folding accents.
        val folded = foldAccents(text.lowercase().replace(Regex("corsée?s?"), "fort"))
        return folded.split(WORD_SEPARATOR).filter { it.isNotEmpty() }
    }

    /** Strip common French diacritics for tolerant matching. */
    fun foldAccents(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'œ' -> sb.append("oe")
                'Œ' -> sb.append("OE")
                'æ' -> sb.append("ae")
                'Æ' -> sb.append("AE")
                else -> sb.append(ACCENT_FOLD[ch] ?: ch)
            }
        }
        return sb.toString()
    }

    private val WORD_SEPARATOR = Regex("[^a-z0-9]+")

    private val ACCENT_FOLD: Map<Char, Char> = mapOf(
        'à' to 'a', 'á' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a',
        'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
        'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i',
        'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'ö' to 'o', 'õ' to 'o',
        'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u',
        'ý' to 'y', 'ÿ' to 'y', 'ç' to 'c', 'ñ' to 'n',
        'À' to 'A', 'Á' to 'A', 'Â' to 'A', 'Ä' to 'A', 'Ã' to 'A',
        'È' to 'E', 'É' to 'E', 'Ê' to 'E', 'Ë' to 'E',
        'Ì' to 'I', 'Í' to 'I', 'Î' to 'I', 'Ï' to 'I',
        'Ò' to 'O', 'Ó' to 'O', 'Ô' to 'O', 'Ö' to 'O', 'Õ' to 'O',
        'Ù' to 'U', 'Ú' to 'U', 'Û' to 'U', 'Ü' to 'U',
        'Ý' to 'Y', 'Ÿ' to 'Y', 'Ç' to 'C', 'Ñ' to 'N',
    )

    private val STYLE_SYNONYMS: Map<String, String> = buildMap {
        fun style(canonical: String, vararg words: String) {
            put(canonical, canonical)
            put(canonical + "s", canonical)
            words.forEach { put(it, canonical) }
        }
        style("sec", "seche", "seches", "dry")
        style("doux", "douce", "douces", "sucre", "sucres", "sucree", "sweet", "liquoreux", "liquoreuse")
        style("moelleux", "moelleuse", "moelleuses")
        style("fort", "forte", "fortes", "bold", "charpente", "charpentes")
        style("puissant", "puissante", "puissantes")
        style("leger", "legere", "legeres", "light")
        style("fruite", "fruitee", "fruitees", "fruity")
        style("tannique", "tanique", "taniques", "tanin", "tanins", "tannin", "tannins", "astringent")
        style("vif", "vifs", "vive", "vives", "acide", "acides", "acidite", "acidule")
        style("frais", "fraiche", "fraiches")
        style("rond", "ronde", "rondes")
        style("epice", "epicee", "epicees")
    }

    private val STOP_WORDS = setOf(
        "a", "au", "aux", "avec", "c", "ca", "ce", "comment", "d", "dans", "de", "des", "du",
        "elle", "en", "est", "et", "il", "l", "la", "le", "les", "on", "ou", "pour", "qu", "que",
        "quel", "quelle", "quelles", "quels", "qui", "servir", "service", "sur", "temperature",
        "un", "une", "vin", "vins", "cepage", "cepages", "region", "regions", "appellation",
    )

    // Grapes
    private val grapes: List<WineGuideEntry> = listOf(
        WineGuideEntry(
            id = "chardonnay",
            name = "Chardonnay",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE, WineColor.SPARKLING),
            origin = "Bourgogne, Champagne, Chablis",
            summary = "Sec. Cépage blanc très polyvalent : vif et minéral à Chablis, plus rond et beurré à Meursault ou en climat chaud. Il entre aussi dans de nombreux champagnes.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 0),
            servingTempC = 10..12,
            aging = "2 à 8 ans (plus de 10 ans pour les grands crus)",
            aromas = listOf("pomme", "citron", "beurre", "noisette", "pierre à fusil"),
            pairings = listOf("volaille à la crème", "poisson en sauce", "crustacés", "comté"),
            styles = listOf("rond", "minéral", "beurré"),
            keywords = listOf("Meursault", "Montrachet", "Puligny"),
        ),
        WineGuideEntry(
            id = "sauvignon-blanc",
            name = "Sauvignon Blanc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            origin = "Vallée de la Loire, Bordeaux",
            summary = "Sec, vif et léger. Un blanc très frais et aromatique, aux notes d'agrumes et de verdure. C'est le cépage du Sancerre et du Pouilly-Fumé.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 5, tannins = 0),
            servingTempC = 8..10,
            aging = "1 à 4 ans",
            aromas = listOf("pamplemousse", "groseille à maquereau", "buis", "fruit de la passion"),
            pairings = listOf("fromage de chèvre", "huîtres", "asperges", "poisson grillé"),
            styles = listOf("vif", "frais", "aromatique", "léger"),
            keywords = listOf("Sancerre", "Pouilly-Fumé", "Touraine"),
        ),
        WineGuideEntry(
            id = "riesling",
            name = "Riesling",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            origin = "Alsace, Allemagne",
            summary = "Sec et très vif en Alsace, parfois fruité ou doux en Allemagne. Élancé et minéral, il vieillit remarquablement bien.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 5, tannins = 0),
            servingTempC = 8..11,
            aging = "3 à 15 ans",
            aromas = listOf("citron vert", "fleurs blanches", "pêche blanche", "pierre à fusil"),
            pairings = listOf("choucroute", "sushi", "poisson", "coquillages"),
            styles = listOf("vif", "minéral", "acidulé"),
            keywords = listOf("Moselle", "Rheingau"),
        ),
        WineGuideEntry(
            id = "gewurztraminer",
            name = "Gewurztraminer",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            origin = "Alsace",
            summary = "Souvent légèrement doux, avec une bouche ample et peu acide. Très parfumé : litchi, rose et épices douces.",
            profile = WineGuideProfile(sweetness = 3, body = 4, acidity = 1, tannins = 0),
            servingTempC = 8..10,
            aging = "3 à 10 ans",
            aromas = listOf("litchi", "rose", "mangue", "épices douces"),
            pairings = listOf("cuisine thaïe", "curry doux", "foie gras", "munster"),
            styles = listOf("doux", "moelleux", "aromatique", "épicé", "rond"),
            keywords = listOf("Traminer"),
        ),
        WineGuideEntry(
            id = "chenin-blanc",
            name = "Chenin Blanc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE, WineColor.SPARKLING),
            origin = "Vallée de la Loire",
            summary = "Existe en sec, demi-sec, moelleux ou effervescent. Toujours porté par une belle acidité, il vieillit longtemps. Regardez la mention sur l'étiquette.",
            profile = WineGuideProfile(sweetness = 2, body = 3, acidity = 4, tannins = 0),
            servingTempC = 9..12,
            aging = "3 à 20 ans selon le style",
            aromas = listOf("coing", "pomme", "miel", "acacia"),
            pairings = listOf("poisson à la crème", "rillons", "tarte aux pommes", "foie gras"),
            styles = listOf("sec", "doux", "moelleux", "vif"),
            keywords = listOf("Vouvray", "Anjou", "Saumur", "Savennières", "Coteaux du Layon", "Montlouis"),
        ),
        WineGuideEntry(
            id = "viognier",
            name = "Viognier",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            origin = "Vallée du Rhône, Languedoc",
            summary = "Sec mais ample et généreux, avec une acidité douce. On y trouve de l'abricot, de la pêche et des notes florales.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 2, tannins = 0),
            servingTempC = 10..12,
            aging = "2 à 6 ans",
            aromas = listOf("abricot", "pêche", "violette", "fleurs blanches"),
            pairings = listOf("volaille rôtie", "noix de Saint-Jacques", "curry doux", "lotte"),
            styles = listOf("rond", "floral", "aromatique", "fruité"),
            keywords = listOf("Condrieu", "Château-Grillet", "Rhône"),
        ),
        WineGuideEntry(
            id = "pinot-gris",
            name = "Pinot Gris",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.WHITE),
            origin = "Alsace, Italie",
            summary = "En Alsace, rond et ample, sec à légèrement moelleux. En Italie, sous le nom de Pinot Grigio, il est sec, léger et frais.",
            profile = WineGuideProfile(sweetness = 2, body = 3, acidity = 2, tannins = 0),
            servingTempC = 10..12,
            aging = "2 à 10 ans (Alsace)",
            aromas = listOf("poire", "abricot", "miel", "note fumée"),
            pairings = listOf("porc rôti", "foie gras", "volaille à la crème", "champignons"),
            styles = listOf("rond", "moelleux", "fruité", "gras"),
            keywords = listOf("Pinot Grigio"),
        ),
        WineGuideEntry(
            id = "pinot-noir",
            name = "Pinot Noir",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE, WineColor.SPARKLING),
            origin = "Bourgogne, Champagne, Alsace",
            summary = "Rouge sec, léger à moyen, fin et fruité, avec des tanins souples. Plutôt délicat que puissant : servez-le légèrement rafraîchi.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 4, tannins = 2),
            servingTempC = 14..16,
            aging = "3 à 12 ans (plus pour les grands crus)",
            aromas = listOf("cerise", "fraise", "sous-bois", "violette"),
            pairings = listOf("coq au vin", "magret de canard", "champignons", "saumon rôti"),
            styles = listOf("léger", "fruité", "fin", "élégant"),
            keywords = listOf("Nuits-Saint-Georges", "Gevrey-Chambertin", "Beaune", "Pommard"),
        ),
        WineGuideEntry(
            id = "cabernet-sauvignon",
            name = "Cabernet Sauvignon",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Bordeaux, Napa",
            summary = "Rouge sec, puissant et tannique. Charpenté, marqué par le cassis et le cèdre, il gagne à vieillir quelques années.",
            profile = WineGuideProfile(sweetness = 0, body = 5, acidity = 3, tannins = 5),
            servingTempC = 16..18,
            aging = "6 à 20 ans",
            aromas = listOf("cassis", "cèdre", "poivron vert", "graphite"),
            pairings = listOf("agneau rôti", "entrecôte", "viande grillée", "cheddar affiné"),
            styles = listOf("fort", "puissant", "corsé", "tannique"),
            keywords = listOf("Médoc", "Pauillac", "Margaux", "Saint-Julien", "Californie"),
        ),
        WineGuideEntry(
            id = "merlot",
            name = "Merlot",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Bordeaux, Sud-Ouest",
            summary = "Rouge sec, rond et souple. Plus tendre et gourmand que le Cabernet Sauvignon, sur la prune et la cerise noire.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 2, tannins = 3),
            servingTempC = 15..17,
            aging = "4 à 15 ans",
            aromas = listOf("prune", "cerise noire", "chocolat", "cacao"),
            pairings = listOf("bœuf bourguignon", "canard rôti", "lasagnes", "champignons"),
            styles = listOf("rond", "souple", "fruité", "puissant"),
            keywords = listOf("Pomerol", "Saint-Émilion", "Fronsac"),
        ),
        WineGuideEntry(
            id = "syrah",
            name = "Syrah",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            origin = "Vallée du Rhône, Languedoc",
            summary = "Rouge sec, puissant et épicé, aux tanins présents. Fruits noirs, violette et poivre noir ; appelée Shiraz en Australie.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "5 à 15 ans",
            aromas = listOf("poivre noir", "violette", "mûre", "olive noire"),
            pairings = listOf("gibier", "grillades", "agneau aux herbes", "saucisses"),
            styles = listOf("fort", "puissant", "corsé", "épicé", "tannique"),
            keywords = listOf("Shiraz", "Hermitage", "Côte-Rôtie", "Crozes-Hermitage", "Saint-Joseph", "Rhône"),
        ),
        WineGuideEntry(
            id = "grenache",
            name = "Grenache",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            origin = "Vallée du Rhône, Provence, Roussillon",
            summary = "Sec, chaleureux et généreux en alcool, avec des tanins assez doux. Fruits rouges mûrs et garrigue ; très utilisé en rosé.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 2, tannins = 2),
            servingTempC = 15..17,
            aging = "3 à 12 ans",
            aromas = listOf("fraise", "framboise", "garrigue", "épices"),
            pairings = listOf("agneau rôti", "ratatouille", "paella", "daube"),
            styles = listOf("fort", "puissant", "chaleureux", "fruité", "épicé"),
            keywords = listOf("Châteauneuf-du-Pape", "Gigondas", "Garnacha", "Priorat", "Côtes-du-Rhône"),
        ),
        WineGuideEntry(
            id = "gamay",
            name = "Gamay",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Beaujolais, Vallée de la Loire, Savoie",
            summary = "Rouge sec, léger et très fruité, presque sans tanins. Facile à boire jeune et légèrement rafraîchi.",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 3, tannins = 1),
            servingTempC = 12..14,
            aging = "1 à 5 ans (jusqu'à 10 ans pour les crus)",
            aromas = listOf("cerise", "framboise", "pivoine", "bonbon anglais"),
            pairings = listOf("charcuterie", "poulet rôti", "tablier de sapeur", "pizza"),
            styles = listOf("léger", "fruité", "gouleyant", "frais"),
            keywords = listOf("Morgon", "Fleurie", "Moulin-à-Vent", "Brouilly", "Touraine", "Loire"),
        ),
        WineGuideEntry(
            id = "malbec",
            name = "Malbec",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Sud-Ouest, Argentine",
            summary = "Rouge sec, sombre et puissant. Tannique et rustique à Cahors, plus mûr et velouté en Argentine.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "4 à 15 ans",
            aromas = listOf("pruneau", "violette", "cassis", "cacao"),
            pairings = listOf("bœuf grillé", "cassoulet", "confit de canard", "fromage de brebis"),
            styles = listOf("fort", "puissant", "corsé", "tannique", "fruité"),
            keywords = listOf("Cahors", "Côt", "Mendoza"),
        ),
        WineGuideEntry(
            id = "cabernet-franc",
            name = "Cabernet Franc",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            origin = "Vallée de la Loire, Bordeaux",
            summary = "Rouge sec, frais et de corps moyen, plus léger et plus friand que le Cabernet Sauvignon. Notes de framboise et de poivron.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 14..16,
            aging = "3 à 12 ans",
            aromas = listOf("framboise", "poivron", "violette", "graphite"),
            pairings = listOf("rillettes", "porc rôti", "légumes rôtis", "chèvre"),
            styles = listOf("frais", "fruité", "vif"),
            keywords = listOf("Chinon", "Bourgueil", "Saumur-Champigny", "Saint-Émilion", "Loire"),
        ),
        WineGuideEntry(
            id = "mourvedre",
            name = "Mourvèdre",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            origin = "Provence, Vallée du Rhône",
            summary = "Rouge sec, très puissant et tannique. Sombre et épicé, il demande quelques années de cave pour s'assouplir.",
            profile = WineGuideProfile(sweetness = 0, body = 5, acidity = 3, tannins = 5),
            servingTempC = 16..18,
            aging = "6 à 20 ans",
            aromas = listOf("mûre", "cuir", "garrigue", "gibier"),
            pairings = listOf("daube", "gigot d'agneau", "gibier", "fromages affinés"),
            styles = listOf("fort", "puissant", "corsé", "tannique", "épicé"),
            keywords = listOf("Bandol", "Monastrell", "Rhône", "Châteauneuf-du-Pape"),
        ),
        WineGuideEntry(
            id = "sangiovese",
            name = "Sangiovese",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Toscane, Corse",
            summary = "Rouge sec, vif et moyennement corsé, avec des tanins fermes. Cerise acidulée et herbes séchées : le cépage du Chianti.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 16..18,
            aging = "4 à 15 ans",
            aromas = listOf("griotte", "tomate séchée", "herbes aromatiques", "cuir"),
            pairings = listOf("pâtes à la tomate", "osso buco", "pizza", "pecorino"),
            styles = listOf("vif", "fruité", "tannique"),
            keywords = listOf("Chianti", "Brunello di Montalcino", "Italie", "Niellucciu"),
        ),
        WineGuideEntry(
            id = "nebbiolo",
            name = "Nebbiolo",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED),
            origin = "Piémont",
            summary = "Rouge sec, clair en couleur mais très tannique et acide. Austère jeune, il devient complexe après de longues années de garde.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 5, tannins = 5),
            servingTempC = 16..18,
            aging = "8 à 30 ans",
            aromas = listOf("rose", "cerise", "goudron", "truffe"),
            pairings = listOf("risotto aux cèpes", "bœuf braisé", "truffe", "parmesan affiné"),
            styles = listOf("fort", "puissant", "corsé", "tannique"),
            keywords = listOf("Barolo", "Barbaresco", "Italie"),
        ),
        WineGuideEntry(
            id = "tempranillo",
            name = "Tempranillo",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.RED, WineColor.ROSE),
            origin = "Rioja, Ribera del Duero",
            summary = "Rouge sec de corps moyen, aux tanins modérés. Fruité jeune, vanillé et épicé après un élevage en fût.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 3),
            servingTempC = 15..17,
            aging = "3 à 15 ans",
            aromas = listOf("cerise", "prune", "vanille", "tabac"),
            pairings = listOf("tapas", "agneau rôti", "jambon ibérique", "manchego"),
            styles = listOf("fruité", "rond"),
            keywords = listOf("Espagne", "Tinta de Toro"),
        ),
        WineGuideEntry(
            id = "pinot-meunier",
            name = "Pinot Meunier",
            kind = WineGuideKind.GRAPE,
            colors = listOf(WineColor.SPARKLING, WineColor.RED),
            origin = "Champagne",
            summary = "Cépage noir surtout utilisé en champagne, donc en vin sec. Il apporte rondeur, souplesse et un fruité gourmand.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 3, tannins = 1),
            servingTempC = 8..10,
            aging = "1 à 5 ans pour un champagne brut",
            aromas = listOf("pomme rouge", "poire", "fraise", "brioche"),
            pairings = listOf("apéritif", "fruits de mer", "charcuterie fine", "fromages frais"),
            styles = listOf("fruité", "léger", "souple", "rond"),
            keywords = listOf("Meunier", "Vallée de la Marne"),
        ),
    )

    // Regions and appellations
    private val regions: List<WineGuideEntry> = listOf(
        WineGuideEntry(
            id = "bordeaux",
            name = "Bordeaux",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE, WineColor.SPARKLING),
            origin = "France · Sud-Ouest atlantique",
            summary = "Les bordeaux rouges sont secs et souvent assez puissants et tanniques, sur des assemblages de Merlot et de Cabernet. On y trouve aussi des blancs secs et des liquoreux.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "5 à 20 ans pour les rouges, 2 à 8 ans pour les blancs secs",
            aromas = listOf("cassis", "cèdre", "prune", "vanille"),
            pairings = listOf("agneau de Pauillac", "entrecôte", "canard", "fromages affinés"),
            styles = listOf("fort", "puissant", "corsé", "tannique"),
            keywords = listOf("Médoc", "Pauillac", "Margaux", "Saint-Émilion", "Pomerol", "Graves", "Entre-deux-Mers", "Cabernet", "Merlot"),
        ),
        WineGuideEntry(
            id = "bourgogne",
            name = "Bourgogne",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.SPARKLING),
            origin = "France · Centre-Est",
            summary = "Vins secs et élégants : rouges de Pinot Noir fins et fruités, blancs de Chardonnay minéraux ou beurrés. Plus de finesse que de puissance.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 4, tannins = 2),
            servingTempC = 12..16,
            aging = "3 à 15 ans selon le cru",
            aromas = listOf("cerise", "sous-bois", "beurre", "noisette"),
            pairings = listOf("bœuf bourguignon", "escargots", "œufs en meurette", "époisses"),
            styles = listOf("fin", "élégant", "fruité", "léger"),
            keywords = listOf("Pinot Noir", "Chardonnay", "Beaune", "Côte de Nuits", "Mâcon", "Meursault", "Aligoté", "Crémant"),
        ),
        WineGuideEntry(
            id = "vallee-du-rhone",
            name = "Vallée du Rhône",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            origin = "France · Sud-Est",
            summary = "Des rouges secs, généreux et plutôt puissants : Syrah poivrée au nord, Grenache chaleureux au sud. Les blancs sont souvent amples.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 3),
            servingTempC = 15..18,
            aging = "3 à 15 ans",
            aromas = listOf("poivre", "garrigue", "fruits noirs", "violette"),
            pairings = listOf("grillades", "daube", "gigot d'agneau", "fromages de chèvre"),
            styles = listOf("fort", "puissant", "corsé", "épicé", "chaleureux"),
            keywords = listOf("Rhône", "Côtes-du-Rhône", "Hermitage", "Côte-Rôtie", "Châteauneuf-du-Pape", "Gigondas", "Vacqueyras", "Tavel", "Condrieu", "Syrah", "Grenache"),
        ),
        WineGuideEntry(
            id = "vallee-de-la-loire",
            name = "Vallée de la Loire",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.ROSE, WineColor.SPARKLING),
            origin = "France · Centre et Ouest",
            summary = "Des vins frais et plutôt légers : Sauvignon vifs, Chenin du sec au moelleux, Cabernet Franc fruités et rosés d'Anjou, secs ou demi-secs.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 4, tannins = 2),
            servingTempC = 9..15,
            aging = "1 à 10 ans selon le style",
            aromas = listOf("agrumes", "pomme", "framboise", "silex"),
            pairings = listOf("fromage de chèvre", "sandre", "rillons", "rillettes"),
            styles = listOf("léger", "frais", "vif", "moelleux", "fruité"),
            keywords = listOf("Loire", "Sancerre", "Pouilly-Fumé", "Vouvray", "Chinon", "Bourgueil", "Saumur", "Anjou", "Muscadet", "Touraine", "Chenin", "Sauvignon", "Cabernet Franc"),
        ),
        WineGuideEntry(
            id = "alsace",
            name = "Alsace",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.SPARKLING),
            origin = "France · Nord-Est",
            summary = "Surtout des blancs aromatiques, le plus souvent secs et vifs, mais aussi demi-secs ou moelleux selon le cépage. Les rouges de Pinot Noir sont légers.",
            profile = WineGuideProfile(sweetness = 1, body = 3, acidity = 4, tannins = 0),
            servingTempC = 9..11,
            aging = "3 à 15 ans",
            aromas = listOf("agrumes", "fleurs blanches", "pêche", "épices"),
            pairings = listOf("choucroute", "flammekueche", "foie gras", "munster"),
            styles = listOf("aromatique", "vif", "frais", "doux", "moelleux", "fruité"),
            keywords = listOf("Riesling", "Gewurztraminer", "Pinot Gris", "Pinot Blanc", "Sylvaner", "Muscat", "Crémant d'Alsace"),
        ),
        WineGuideEntry(
            id = "champagne",
            name = "Champagne",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.SPARKLING, WineColor.ROSE),
            origin = "France · Nord-Est",
            summary = "Un effervescent sec lorsqu'il est brut, la version la plus courante. Léger, vif et fin ; les mentions « sec » ou « demi-sec » y indiquent un vin plus doux.",
            profile = WineGuideProfile(sweetness = 1, body = 2, acidity = 5, tannins = 0),
            servingTempC = 8..10,
            aging = "2 à 5 ans pour un brut sans année, plus de 10 ans pour un millésimé",
            aromas = listOf("brioche", "citron", "pomme verte", "amande"),
            pairings = listOf("apéritif", "huîtres", "gougères", "fruits de mer"),
            styles = listOf("sec", "vif", "frais", "léger", "bulles", "brut"),
            keywords = listOf("Reims", "Épernay", "Chardonnay", "Pinot Noir", "Pinot Meunier", "blanc de blancs"),
        ),
        WineGuideEntry(
            id = "provence",
            name = "Provence",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.ROSE, WineColor.RED, WineColor.WHITE),
            origin = "France · Sud-Est",
            summary = "Connue pour ses rosés secs, pâles, frais et légers. Les rouges, notamment à Bandol, sont nettement plus puissants.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 3, tannins = 1),
            servingTempC = 8..10,
            aging = "1 à 2 ans pour les rosés, 5 à 15 ans pour un Bandol rouge",
            aromas = listOf("fraise", "agrumes", "pêche blanche", "herbes de Provence"),
            pairings = listOf("salade niçoise", "aïoli", "poisson grillé", "tapenade"),
            styles = listOf("léger", "frais", "fruité"),
            keywords = listOf("Côtes de Provence", "Bandol", "Cassis", "Palette", "Aix-en-Provence", "Grenache", "Cinsault", "Mourvèdre"),
        ),
        WineGuideEntry(
            id = "beaujolais",
            name = "Beaujolais",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            origin = "France · Centre-Est",
            summary = "Rouges de Gamay secs, légers et très fruités, à boire jeunes et frais. Les crus comme Morgon ou Moulin-à-Vent ont un peu plus de corps.",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 3, tannins = 1),
            servingTempC = 12..14,
            aging = "1 à 4 ans, jusqu'à 8 ans pour les crus",
            aromas = listOf("cerise", "framboise", "iris", "bonbon"),
            pairings = listOf("charcuterie", "saucisson brioché", "poulet rôti", "fromages frais"),
            styles = listOf("léger", "fruité", "frais", "gouleyant"),
            keywords = listOf("Gamay", "Morgon", "Fleurie", "Moulin-à-Vent", "Brouilly", "Juliénas", "Beaujolais nouveau", "Villages"),
        ),
        WineGuideEntry(
            id = "languedoc-roussillon",
            name = "Languedoc-Roussillon",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE, WineColor.SPARKLING),
            origin = "France · Sud",
            summary = "Des rouges secs, solaires et généreux, souvent puissants. Le vignoble produit aussi des blancs, des rosés, des bulles à Limoux et des vins doux naturels.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 2, tannins = 3),
            servingTempC = 15..17,
            aging = "3 à 10 ans",
            aromas = listOf("garrigue", "fruits noirs", "épices", "réglisse"),
            pairings = listOf("cassoulet", "grillades", "anchois", "fromage de brebis"),
            styles = listOf("fort", "puissant", "chaleureux", "corsé", "épicé"),
            keywords = listOf("Corbières", "Minervois", "Faugères", "Pic Saint-Loup", "Saint-Chinian", "Collioure", "Banyuls", "Rivesaltes", "Limoux", "Pays d'Oc"),
        ),
        WineGuideEntry(
            id = "sud-ouest",
            name = "Sud-Ouest",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE),
            origin = "France · Sud-Ouest",
            summary = "Des rouges secs, corsés et tanniques (Cahors, Madiran). Les blancs vont du sec au moelleux, notamment à Jurançon.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 3, tannins = 4),
            servingTempC = 16..18,
            aging = "4 à 15 ans",
            aromas = listOf("pruneau", "cassis", "épices", "violette"),
            pairings = listOf("confit de canard", "magret", "cassoulet", "ossau-iraty"),
            styles = listOf("fort", "puissant", "corsé", "tannique", "moelleux"),
            keywords = listOf("Cahors", "Madiran", "Bergerac", "Fronton", "Gaillac", "Jurançon", "Monbazillac", "Irouléguy", "Malbec", "Tannat"),
        ),
        WineGuideEntry(
            id = "jura",
            name = "Jura",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.SPARKLING),
            origin = "France · Est",
            summary = "Des blancs secs, vifs et singuliers, aux notes de noix pour le vin jaune. Les rouges sont légers et pâles, et le vin de paille est doux.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 1),
            servingTempC = 12..14,
            aging = "5 à 20 ans, davantage pour le vin jaune",
            aromas = listOf("noix", "curry", "pomme", "fruits rouges"),
            pairings = listOf("comté", "poulet aux morilles", "saucisse de Morteau", "mont-d'or"),
            styles = listOf("vif", "minéral", "oxydatif"),
            keywords = listOf("Arbois", "Château-Chalon", "L'Étoile", "Savagnin", "Poulsard", "Trousseau", "vin jaune", "Crémant du Jura"),
        ),
        WineGuideEntry(
            id = "savoie",
            name = "Savoie",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE, WineColor.RED, WineColor.SPARKLING),
            origin = "France · Alpes",
            summary = "Des vins de montagne secs, légers et très frais, surtout blancs. La Mondeuse donne un rouge un peu plus épicé.",
            profile = WineGuideProfile(sweetness = 0, body = 1, acidity = 4, tannins = 1),
            servingTempC = 8..10,
            aging = "1 à 5 ans",
            aromas = listOf("fleurs blanches", "citron", "pomme verte", "pierre humide"),
            pairings = listOf("raclette", "fondue savoyarde", "tartiflette", "féra"),
            styles = listOf("léger", "frais", "vif", "minéral"),
            keywords = listOf("Jacquère", "Altesse", "Roussette", "Apremont", "Mondeuse", "Chignin"),
        ),
        WineGuideEntry(
            id = "corse",
            name = "Corse",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.ROSE, WineColor.WHITE),
            origin = "France · Méditerranée",
            summary = "Des vins secs et ensoleillés, de corps moyen, parfumés par le maquis. Les rosés et les blancs de Vermentinu sont frais et faciles à boire.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 2),
            servingTempC = 9..16,
            aging = "2 à 8 ans",
            aromas = listOf("maquis", "fruits rouges", "agrumes", "épices"),
            pairings = listOf("charcuterie corse", "brocciu", "agneau rôti", "poisson grillé"),
            styles = listOf("fruité", "épicé", "frais", "méditerranéen"),
            keywords = listOf("Patrimonio", "Ajaccio", "Sciaccarellu", "Niellucciu", "Vermentinu", "Calvi", "Porto-Vecchio"),
        ),
        WineGuideEntry(
            id = "chablis",
            name = "Chablis",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE),
            origin = "Bourgogne · France",
            summary = "Blanc 100 % Chardonnay, très sec, vif et minéral. Léger et tendu, sans sucre résiduel.",
            profile = WineGuideProfile(sweetness = 0, body = 2, acidity = 5, tannins = 0),
            servingTempC = 9..11,
            aging = "2 à 8 ans, plus de 10 ans pour les grands crus",
            aromas = listOf("citron", "coquille d'huître", "pierre à fusil", "pomme verte"),
            pairings = listOf("huîtres", "crevettes", "andouillette", "gougères"),
            styles = listOf("vif", "minéral", "frais", "léger", "acidulé"),
            keywords = listOf("Chardonnay", "Petit Chablis", "Premier Cru", "Grand Cru"),
        ),
        WineGuideEntry(
            id = "sauternes",
            name = "Sauternes",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.WHITE),
            origin = "Bordeaux · France",
            summary = "Un grand blanc liquoreux, doux et riche. Son acidité équilibre le miel et les fruits confits ; idéal avec un foie gras ou un fromage bleu.",
            profile = WineGuideProfile(sweetness = 5, body = 4, acidity = 3, tannins = 0),
            servingTempC = 8..10,
            aging = "10 à 30 ans et plus",
            aromas = listOf("miel", "abricot confit", "safran", "orange confite"),
            pairings = listOf("foie gras", "roquefort", "tarte Tatin", "poulet à la vanille"),
            styles = listOf("doux", "moelleux", "liquoreux", "sucré", "riche"),
            keywords = listOf("Sémillon", "Sauvignon Blanc", "Muscadelle", "Barsac"),
        ),
        WineGuideEntry(
            id = "toscane",
            name = "Toscane",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE),
            origin = "Italie · Centre",
            summary = "Des rouges secs, vifs et structurés, dominés par le Sangiovese. Corps moyen et tanins présents, parfaits à table.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 4, tannins = 3),
            servingTempC = 16..18,
            aging = "4 à 20 ans",
            aromas = listOf("griotte", "herbes séchées", "cuir", "tabac"),
            pairings = listOf("pâtes à la bolognaise", "bœuf grillé", "osso buco", "pecorino"),
            styles = listOf("vif", "fruité", "tannique", "structuré"),
            keywords = listOf("Italie", "Chianti", "Brunello di Montalcino", "Bolgheri", "Vernaccia", "Sangiovese", "Super Toscan"),
        ),
        WineGuideEntry(
            id = "piemont",
            name = "Piémont",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.SPARKLING),
            origin = "Italie · Nord-Ouest",
            summary = "Célèbre pour ses rouges de Nebbiolo, secs, très tanniques et puissants. On y trouve aussi des Barbera fruités et le Moscato d'Asti, doux et pétillant.",
            profile = WineGuideProfile(sweetness = 0, body = 4, acidity = 5, tannins = 5),
            servingTempC = 16..18,
            aging = "8 à 25 ans pour un Barolo, 2 à 6 ans pour une Barbera",
            aromas = listOf("rose", "cerise", "truffe", "goudron"),
            pairings = listOf("risotto", "truffe blanche", "bœuf braisé", "parmesan"),
            styles = listOf("fort", "puissant", "corsé", "tannique"),
            keywords = listOf("Italie", "Barolo", "Barbaresco", "Barbera", "Dolcetto", "Moscato", "Asti", "Gavi", "Nebbiolo"),
        ),
        WineGuideEntry(
            id = "rioja",
            name = "Rioja",
            kind = WineGuideKind.REGION,
            colors = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            origin = "Espagne · Nord",
            summary = "Des rouges secs, de corps moyen et aux tanins polis. Fruités jeunes, plus vanillés et boisés en Crianza, Reserva ou Gran Reserva.",
            profile = WineGuideProfile(sweetness = 0, body = 3, acidity = 3, tannins = 3),
            servingTempC = 15..17,
            aging = "3 à 15 ans",
            aromas = listOf("cerise", "vanille", "noix de coco", "tabac"),
            pairings = listOf("tapas", "agneau rôti", "chorizo", "jambon ibérique"),
            styles = listOf("fruité", "rond", "boisé"),
            keywords = listOf("Espagne", "Tempranillo", "Garnacha", "Graciano", "Viura"),
        ),
    )

    private val all: List<WineGuideEntry> = grapes + regions
    private val index: List<Doc> = all.map(::buildDoc)
}
