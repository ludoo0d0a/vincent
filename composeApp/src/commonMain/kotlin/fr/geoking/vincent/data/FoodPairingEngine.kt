package fr.geoking.vincent.data

import fr.geoking.vincent.model.AgingStatus
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor

/**
 * Deterministic, 100 % offline food ? wine pairing engine.
 *
 * - [suggestPairings] — forward: dishes that suit a given [Bottle]
 * - [matchForDish] — reverse: rank cellar bottles + recommend wine styles for a dish query
 *
 * No network / AI dependency. French labels throughout (UI strings).
 */
object FoodPairingEngine {

    /** Tappable dish categories shown on the Accords screen. */
    val dishCategories: List<DishCategory> = listOf(
        DishCategory("boeuf", "Bœuf", listOf("boeuf", "bœuf", "beef", "steak", "entrecote", "entrecôte", "cote de boeuf", "côte de bœuf")),
        DishCategory("agneau", "Agneau", listOf("agneau", "lamb", "gigot", "souris d'agneau")),
        DishCategory("volaille", "Volaille", listOf("volaille", "poulet", "pintade", "dinde", "canard", "poultry", "chicken")),
        DishCategory("gibier", "Gibier", listOf("gibier", "sanglier", "chevreuil", "cerf", "lievre", "lièvre", "game")),
        DishCategory("porc", "Porc", listOf("porc", "cochon", "jambon", "saucisse", "pork")),
        DishCategory("charcuterie", "Charcuterie", listOf("charcuterie", "saucisson", "pate", "pâté", "terrine", "rillettes")),
        DishCategory("poisson", "Poisson", listOf("poisson", "saumon", "cabillaud", "sole", "bar", "truite", "fish", "salmon")),
        DishCategory("fruits_de_mer", "Fruits de mer", listOf("fruits de mer", "huitres", "huîtres", "moules", "bulots", "homard", "crabe", "crevettes", "seafood", "shellfish")),
        DishCategory("fromage", "Fromage", listOf("fromage", "comte", "comté", "chevre", "chèvre", "brie", "camembert", "roquefort", "cheese")),
        DishCategory("raclette", "Raclette", listOf("raclette", "fondue", "tartiflette")),
        DishCategory("aperitif", "Apéritif", listOf("aperitif", "apéritif", "apero", "apéritif", "snack", "tapas", "amuse-bouche")),
        DishCategory("barbecue", "Barbecue", listOf("barbecue", "bbq", "grillades", "grille", "grillé", "plancha")),
        DishCategory("epice", "Plats épicés", listOf("epice", "épicé", "epices", "épicés", "curry", "tagine", "tajine", "mexicain", "indien", "spicy")),
        DishCategory("vegetarien", "Végétarien", listOf("vegetarien", "végétarien", "legumes", "légumes", "ratatouille", "risotto", "vegetarian")),
        DishCategory("desserts", "Desserts", listOf("dessert", "desserts", "tarte", "gateau", "gâteau", "creme", "crème", "patisserie", "pâtisserie")),
        DishCategory("chocolat", "Chocolat", listOf("chocolat", "chocolate", "fondant", "brownie", "mousse au chocolat")),
    )

    /**
     * Suggest French food pairings for [bottle], ranked by relevance.
     * Deduplicates case-insensitively; returns at most [limit] labels.
     */
    fun suggestPairings(bottle: Bottle, limit: Int = 8): List<String> {
        val scored = linkedMapOf<String, Int>()
        fun add(label: String, weight: Int) {
            if (label.isBlank()) return
            scored[label] = maxOf(scored[label] ?: 0, weight)
        }

        // Colour baselines
        when (bottle.color) {
            WineColor.RED -> {
                add("Viande rouge", 70)
                add("Agneau rôti", 55)
                add("Fromage affiné", 50)
                add("Gibier", 45)
            }
            WineColor.WHITE -> {
                add("Poisson grillé", 70)
                add("Fruits de mer", 60)
                add("Chèvre frais", 55)
                add("Volaille en sauce", 45)
            }
            WineColor.ROSE -> {
                add("Cuisine provençale", 70)
                add("Grillades", 60)
                add("Salade estivale", 50)
                add("Apéritif", 45)
            }
            WineColor.SPARKLING -> {
                add("Apéritif", 80)
                add("Fruits de mer", 65)
                add("Sushis", 50)
                add("Desserts légers", 40)
            }
        }

        // Region / category
        when (bottle.category) {
            WineCategory.BORDEAUX -> {
                add("Côte de bœuf", 85)
                add("Agneau de Pauillac", 75)
                add("Entrecôte bordelaise", 70)
                add("Comté affiné", 55)
            }
            WineCategory.BOURGOGNE -> {
                when (bottle.color) {
                    WineColor.RED -> {
                        add("Volaille de Bresse", 85)
                        add("Bœuf bourguignon", 80)
                        add("Époisses", 70)
                        add("Champignons sautés", 55)
                    }
                    WineColor.WHITE -> {
                        add("Escargots de Bourgogne", 85)
                        add("Poisson en beurre blanc", 75)
                        add("Comté", 65)
                        add("Risotto aux champignons", 50)
                    }
                    else -> {
                        add("Cuisine bourguignonne", 60)
                    }
                }
            }
            WineCategory.RHONE -> {
                add("Gigot d'agneau", 80)
                add("Daube provençale", 70)
                add("Cuisine du Sud", 55)
                if (bottle.color == WineColor.WHITE) add("Asperges", 60)
            }
            WineCategory.PROVENCE -> {
                add("Bouillabaisse", 75)
                add("Ratatouille", 70)
                add("Grillades", 65)
                add("Tapas", 50)
            }
            WineCategory.LOIRE -> {
                when (bottle.color) {
                    WineColor.WHITE -> {
                        add("Huîtres", 85)
                        add("Chèvre de Loire", 80)
                        add("Poisson de rivière", 65)
                    }
                    WineColor.RED -> {
                        add("Rillettes", 70)
                        add("Charcuterie", 65)
                        add("Andouillette", 55)
                    }
                    else -> add("Apéritif", 55)
                }
            }
            WineCategory.CHAMPAGNE -> {
                add("Apéritif", 90)
                add("Huîtres", 80)
                add("Caviar", 70)
                add("Fruits de mer", 65)
            }
            WineCategory.OTHER -> {
                // Alsace / Languedoc / foreign — infer from appellation / grapes below
            }
        }

        // Sugar level
        when (bottle.sugarLevel) {
            SugarLevel.MOELLEUX -> {
                add("Foie gras", 95)
                add("Roquefort", 85)
                add("Tarte tatin", 75)
                add("Desserts aux fruits", 70)
            }
            SugarLevel.DEMI_SEC -> {
                add("Cuisine asiatique", 70)
                add("Fromage bleu", 60)
                add("Desserts légers", 55)
            }
            SugarLevel.SEC -> Unit
        }

        // Grapes
        val grapes = bottle.grapes.map { normalize(it) }
        fun hasGrape(vararg keys: String) = grapes.any { g -> keys.any { k -> k in g } }

        if (hasGrape("cabernet", "cabernet sauvignon")) {
            add("Viande grillée", 80)
            add("Côte de bœuf", 75)
        }
        if (hasGrape("merlot")) {
            add("Agneau", 70)
            add("Canard", 60)
        }
        if (hasGrape("pinot noir", "pinot")) {
            add("Volaille", 80)
            add("Saumon", 65)
            add("Champignons", 55)
        }
        if (hasGrape("syrah", "shiraz")) {
            add("Plats épicés", 75)
            add("Barbecue", 70)
            add("Gibier", 60)
        }
        if (hasGrape("grenache")) {
            add("Cuisine provençale", 70)
            add("Grillades", 60)
        }
        if (hasGrape("chardonnay")) {
            add("Volaille en sauce", 75)
            add("Homard", 65)
            add("Risotto", 55)
        }
        if (hasGrape("sauvignon", "sauvignon blanc")) {
            add("Chèvre frais", 85)
            add("Huîtres", 75)
            add("Salade de chèvre", 60)
        }
        if (hasGrape("riesling")) {
            add("Choucroute", 85)
            add("Cuisine asiatique", 70)
            add("Porc", 55)
        }
        if (hasGrape("gewurztraminer", "gewürztraminer", "gewurz")) {
            add("Cuisine asiatique", 85)
            add("Munster", 80)
            add("Plats épicés", 70)
        }
        if (hasGrape("chenin")) {
            add("Rillettes", 65)
            add("Poisson de Loire", 60)
            if (bottle.sugarLevel != SugarLevel.SEC) add("Foie gras", 80)
        }
        if (hasGrape("mourvedre", "mourvèdre")) {
            add("Gibier", 70)
            add("Daube", 65)
        }
        if (hasGrape("gamay")) {
            add("Charcuterie", 75)
            add("Cuisine lyonnaise", 70)
        }
        if (hasGrape("nebbiolo", "barolo", "barbaresco")) {
            add("Truffe", 85)
            add("Gibier", 70)
        }
        if (hasGrape("tempranillo")) {
            add("Tapas", 75)
            add("Jambon ibérique", 70)
        }

        // Appellation / provenance keywords
        val place = normalize("${bottle.appellation} ${bottle.provenance} ${bottle.domain}")
        fun placeHas(vararg keys: String) = keys.any { it in place }

        if (placeHas("sauternes", "barsac", "monbazillac", "jurançon", "jurancon", "côteaux du layon", "coteaux du layon")) {
            add("Foie gras", 95)
            add("Roquefort", 85)
            add("Desserts", 70)
        }
        if (placeHas("chablis")) {
            add("Huîtres", 90)
            add("Fruits de mer", 80)
        }
        if (placeHas("sancerre", "pouilly-fumé", "pouilly-fume", "menetou")) {
            add("Chèvre de Sancerre", 90)
            add("Huîtres", 75)
        }
        if (placeHas("muscadet")) {
            add("Huîtres", 95)
            add("Fruits de mer", 85)
        }
        if (placeHas("bandol")) {
            add("Bouillabaisse", 80)
            add("Agneau", 70)
        }
        if (placeHas("châteauneuf", "chateauneuf", "gigondas", "vacqueyras")) {
            add("Gigot d'agneau", 85)
            add("Daube", 75)
        }
        if (placeHas("alsace", "colmar", "riquewihr")) {
            add("Choucroute", 80)
            add("Munster", 70)
        }
        if (placeHas("beaujolais")) {
            add("Charcuterie", 80)
            add("Cuisine lyonnaise", 70)
        }
        if (placeHas("champagne", "reims", "épernay", "epernay")) {
            add("Apéritif", 90)
            add("Huîtres", 75)
        }
        if (placeHas("margaux", "pauillac", "saint-julien", "saint-estèphe", "saint-estephe", "médoc", "medoc")) {
            add("Côte de bœuf", 85)
            add("Agneau", 70)
        }
        if (placeHas("pomerol", "émilion", "emilion", "saint-émilion")) {
            add("Canard", 75)
            add("Gibier à plume", 70)
        }

        // Manual pairings on the bottle get a soft boost when re-suggesting style labels
        bottle.pairings.forEach { add(it.trim(), 40) }

        return scored.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinctBy { normalize(it) }
            .take(limit)
    }

    /**
     * Reverse match: given a free-text dish [query] (or a category label/id),
     * rank [bottles] and always return recommended wine styles.
     *
     * Ranking priorities when scores are close: in stock ? ready to drink ? higher score.
     */
    fun matchForDish(
        query: String,
        bottles: List<Bottle>,
        currentYear: Int,
        limit: Int = 12,
    ): DishMatchResult {
        val profile = resolveDishProfile(query)
        val styles = profile?.styles.orEmpty().ifEmpty { defaultStylesForQuery(query) }

        val matches = bottles.mapNotNull { bottle ->
            val score = scoreBottle(bottle, profile, query, currentYear)
            if (score <= 0) null
            else BottleMatch(
                bottle = bottle,
                score = score,
                reasons = matchReasons(bottle, profile, query),
            )
        }.sortedWith(
            compareByDescending<BottleMatch> { it.bottle.quantity > 0 }
                .thenByDescending {
                    when (it.bottle.agingStatus(currentYear)) {
                        AgingStatus.AT_PEAK, AgingStatus.DRINK_SOON, AgingStatus.READY -> true
                        else -> false
                    }
                }
                .thenByDescending { it.score }
                .thenByDescending { it.bottle.favorite }
                .thenByDescending { it.bottle.rating },
        ).take(limit)

        return DishMatchResult(
            cellarMatches = matches,
            recommendedStyles = styles,
            matchedCategory = profile?.category,
        )
    }

    /** Resolve a dish category from free text, or null if unknown. */
    fun findCategory(query: String): DishCategory? {
        val q = normalize(query)
        if (q.isBlank()) return null
        return dishCategories.firstOrNull { cat ->
            normalize(cat.id) == q ||
                normalize(cat.label) == q ||
                cat.aliases.any { normalize(it) == q || normalize(it) in q || q in normalize(it) }
        }
    }

    // ?? internals ????????????????????????????????????????????????????????????

    private data class DishProfile(
        val category: DishCategory?,
        val preferredColors: Set<WineColor>,
        val preferredCategories: Set<WineCategory>,
        val preferredGrapes: List<String>,
        val preferredSugar: Set<SugarLevel>,
        val avoidColors: Set<WineColor> = emptySet(),
        val styles: List<WineStyleSuggestion>,
        val keywords: List<String>,
    )

    private fun resolveDishProfile(query: String): DishProfile? {
        val cat = findCategory(query)
        val q = normalize(query)
        if (cat == null && q.isBlank()) return null

        val id = cat?.id ?: inferCategoryId(q)
        return when (id) {
            "boeuf" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "boeuf" },
                preferredColors = setOf(WineColor.RED),
                preferredCategories = setOf(WineCategory.BORDEAUX, WineCategory.RHONE, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("cabernet", "merlot", "syrah", "malbec"),
                preferredSugar = setOf(SugarLevel.SEC),
                avoidColors = setOf(WineColor.ROSE),
                styles = listOf(
                    WineStyleSuggestion("Bordeaux rouge tannique", "Tanins fermes pour la viande rouge grillée"),
                    WineStyleSuggestion("Côte-Rôtie / Hermitage", "Syrah puissante, accord classique"),
                    WineStyleSuggestion("Malbec / Cahors", "Corps dense, barbecue et entrecôte"),
                ),
                keywords = listOf("boeuf", "bœuf", "steak", "entrecote"),
            )
            "agneau" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "agneau" },
                preferredColors = setOf(WineColor.RED),
                preferredCategories = setOf(WineCategory.BORDEAUX, WineCategory.RHONE, WineCategory.PROVENCE),
                preferredGrapes = listOf("cabernet", "syrah", "grenache", "mourvedre"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Pauillac / Médoc", "Agneau de Pauillac — accord mythique"),
                    WineStyleSuggestion("Châteauneuf-du-Pape", "Garrigue et épices pour le gigot"),
                    WineStyleSuggestion("Bandol rouge", "Mourvèdre structuré"),
                ),
                keywords = listOf("agneau", "gigot"),
            )
            "volaille" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "volaille" },
                preferredColors = setOf(WineColor.WHITE, WineColor.RED),
                preferredCategories = setOf(WineCategory.BOURGOGNE, WineCategory.LOIRE, WineCategory.RHONE),
                preferredGrapes = listOf("chardonnay", "pinot", "viognier"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Bourgogne blanc (Chardonnay)", "Volaille en sauce, beurre, crème"),
                    WineStyleSuggestion("Pinot noir léger", "Poulet rôti, pintade"),
                    WineStyleSuggestion("Condrieu / Viognier", "Canard et sauces fruitées"),
                ),
                keywords = listOf("volaille", "poulet", "canard", "pintade"),
            )
            "gibier" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "gibier" },
                preferredColors = setOf(WineColor.RED),
                preferredCategories = setOf(WineCategory.BORDEAUX, WineCategory.RHONE, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("syrah", "pinot", "cabernet", "mourvedre"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Hermitage / Côte-Rôtie", "Gibier à poil, sauces reduites"),
                    WineStyleSuggestion("Grand cru de Bourgogne", "Gibier à plume"),
                    WineStyleSuggestion("Saint-Émilion / Pomerol", "Sanglier, chevreuil"),
                ),
                keywords = listOf("gibier", "sanglier", "chevreuil"),
            )
            "porc", "charcuterie" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == id },
                preferredColors = setOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
                preferredCategories = setOf(WineCategory.LOIRE, WineCategory.OTHER, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("gamay", "cabernet franc", "riesling"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Beaujolais / Gamay", "Charcuterie et cuisine lyonnaise"),
                    WineStyleSuggestion("Chinon / Bourgueil", "Cabernet franc, rillettes"),
                    WineStyleSuggestion("Riesling d'Alsace", "Porc, choucroute"),
                ),
                keywords = listOf("porc", "charcuterie", "jambon", "saucisson"),
            )
            "poisson", "saumon" -> DishProfile(
                category = cat ?: dishCategories.firstOrNull { it.id == "poisson" },
                preferredColors = setOf(WineColor.WHITE, WineColor.ROSE, WineColor.SPARKLING),
                preferredCategories = setOf(WineCategory.LOIRE, WineCategory.BOURGOGNE, WineCategory.PROVENCE),
                preferredGrapes = listOf("sauvignon", "chardonnay", "chenin", "pinot"),
                preferredSugar = setOf(SugarLevel.SEC),
                avoidColors = setOf(WineColor.RED),
                styles = listOf(
                    WineStyleSuggestion("Chablis / Bourgogne blanc", "Poisson grillé, beurre blanc"),
                    WineStyleSuggestion("Sancerre / Pouilly-Fumé", "Saumon, poissons de rivière"),
                    WineStyleSuggestion("Provence rosé", "Poisson grillé d'été"),
                ),
                keywords = listOf("poisson", "saumon", "cabillaud", "sole"),
            )
            "fruits_de_mer" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "fruits_de_mer" },
                preferredColors = setOf(WineColor.WHITE, WineColor.SPARKLING),
                preferredCategories = setOf(WineCategory.LOIRE, WineCategory.CHAMPAGNE, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("sauvignon", "melon", "chardonnay", "chenin"),
                preferredSugar = setOf(SugarLevel.SEC),
                avoidColors = setOf(WineColor.RED),
                styles = listOf(
                    WineStyleSuggestion("Muscadet", "Huîtres — accord absolu"),
                    WineStyleSuggestion("Champagne brut", "Fruits de mer, apéritif"),
                    WineStyleSuggestion("Chablis", "Huîtres et crustacés"),
                ),
                keywords = listOf("huitres", "huîtres", "moules", "fruits de mer", "homard"),
            )
            "fromage" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "fromage" },
                preferredColors = setOf(WineColor.RED, WineColor.WHITE),
                preferredCategories = setOf(WineCategory.BOURGOGNE, WineCategory.BORDEAUX, WineCategory.LOIRE, WineCategory.OTHER),
                preferredGrapes = listOf("chardonnay", "pinot", "sauvignon", "cabernet"),
                preferredSugar = setOf(SugarLevel.SEC, SugarLevel.MOELLEUX),
                styles = listOf(
                    WineStyleSuggestion("Bourgogne rouge", "Fromages affinés à pâte molle"),
                    WineStyleSuggestion("Sancerre blanc", "Chèvre frais"),
                    WineStyleSuggestion("Sauternes / moelleux", "Roquefort et bleus"),
                ),
                keywords = listOf("fromage", "comte", "comté", "chevre", "roquefort"),
            )
            "raclette" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "raclette" },
                preferredColors = setOf(WineColor.WHITE, WineColor.RED),
                preferredCategories = setOf(WineCategory.OTHER, WineCategory.LOIRE, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("jacquere", "altesse", "chasselas", "jacquère", "gamay"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Vin de Savoie (Apremont, Roussette)", "Raclette et fondue — classicisme alpin"),
                    WineStyleSuggestion("Blanc de Loire sec", "Acidité pour couper le fromage fondu"),
                    WineStyleSuggestion("Mondeuse / Gamay", "Rouge léger pour tartiflette"),
                ),
                keywords = listOf("raclette", "fondue", "tartiflette"),
            )
            "aperitif" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "aperitif" },
                preferredColors = setOf(WineColor.SPARKLING, WineColor.ROSE, WineColor.WHITE),
                preferredCategories = setOf(WineCategory.CHAMPAGNE, WineCategory.PROVENCE, WineCategory.LOIRE),
                preferredGrapes = listOf("chardonnay", "pinot", "sauvignon"),
                preferredSugar = setOf(SugarLevel.SEC, SugarLevel.DEMI_SEC),
                styles = listOf(
                    WineStyleSuggestion("Champagne / Crémant", "Bulles pour l'apéritif"),
                    WineStyleSuggestion("Rosé de Provence", "Léger, fruité, convivial"),
                    WineStyleSuggestion("Blanc sec vif", "Amuse-bouches et tapas"),
                ),
                keywords = listOf("aperitif", "apéritif", "apero", "tapas"),
            )
            "barbecue" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "barbecue" },
                preferredColors = setOf(WineColor.RED, WineColor.ROSE),
                preferredCategories = setOf(WineCategory.RHONE, WineCategory.PROVENCE, WineCategory.BORDEAUX, WineCategory.OTHER),
                preferredGrapes = listOf("syrah", "grenache", "malbec", "cabernet"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Syrah / Côte du Rhône", "Fumée et grillades"),
                    WineStyleSuggestion("Malbec / Cahors", "Viandes grillées"),
                    WineStyleSuggestion("Rosé de Provence", "Barbecue d'été"),
                ),
                keywords = listOf("barbecue", "bbq", "grillades"),
            )
            "epice" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "epice" },
                preferredColors = setOf(WineColor.WHITE, WineColor.RED, WineColor.ROSE),
                preferredCategories = setOf(WineCategory.OTHER, WineCategory.RHONE, WineCategory.LOIRE),
                preferredGrapes = listOf("gewurztraminer", "riesling", "syrah", "grenache"),
                preferredSugar = setOf(SugarLevel.SEC, SugarLevel.DEMI_SEC, SugarLevel.MOELLEUX),
                styles = listOf(
                    WineStyleSuggestion("Gewurztraminer", "Curry, tagines, cuisine asiatique"),
                    WineStyleSuggestion("Riesling demi-sec", "Épices et douceur"),
                    WineStyleSuggestion("Côtes du Rhône fruité", "Épices douces, barbecue épicé"),
                ),
                keywords = listOf("epice", "épicé", "curry", "tagine", "spicy"),
            )
            "vegetarien" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "vegetarien" },
                preferredColors = setOf(WineColor.WHITE, WineColor.ROSE, WineColor.RED),
                preferredCategories = setOf(WineCategory.LOIRE, WineCategory.PROVENCE, WineCategory.BOURGOGNE),
                preferredGrapes = listOf("sauvignon", "chardonnay", "gamay", "pinot"),
                preferredSugar = setOf(SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Blanc aromatic (Sauvignon)", "Légumes verts, salades"),
                    WineStyleSuggestion("Rosé sec", "Ratatouille, cuisine méditerranéenne"),
                    WineStyleSuggestion("Pinot / Gamay", "Champignons, risotto"),
                ),
                keywords = listOf("vegetarien", "légumes", "ratatouille", "risotto"),
            )
            "desserts" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "desserts" },
                preferredColors = setOf(WineColor.WHITE, WineColor.SPARKLING),
                preferredCategories = setOf(WineCategory.BORDEAUX, WineCategory.LOIRE, WineCategory.OTHER, WineCategory.CHAMPAGNE),
                preferredGrapes = listOf("semillon", "sémillon", "chenin", "muscat"),
                preferredSugar = setOf(SugarLevel.MOELLEUX, SugarLevel.DEMI_SEC),
                styles = listOf(
                    WineStyleSuggestion("Sauternes / Barsac", "Tartes aux fruits, crèmes"),
                    WineStyleSuggestion("Coteaux du Layon / Vouvray moelleux", "Desserts à base de fruits"),
                    WineStyleSuggestion("Champagne demi-sec", "Pâtisseries légères"),
                ),
                keywords = listOf("dessert", "tarte", "gateau", "creme"),
            )
            "chocolat" -> DishProfile(
                category = cat ?: dishCategories.first { it.id == "chocolat" },
                preferredColors = setOf(WineColor.RED, WineColor.WHITE),
                preferredCategories = setOf(WineCategory.BORDEAUX, WineCategory.OTHER, WineCategory.RHONE),
                preferredGrapes = listOf("cabernet", "merlot", "banyuls", "maury", "porto"),
                preferredSugar = setOf(SugarLevel.MOELLEUX, SugarLevel.DEMI_SEC, SugarLevel.SEC),
                styles = listOf(
                    WineStyleSuggestion("Banyuls / Maury", "Chocolat noir — accord roi"),
                    WineStyleSuggestion("Porto tawny", "Fondant et mousse"),
                    WineStyleSuggestion("Rouge puissant (Cahors, Madiran)", "Chocolat amer"),
                ),
                keywords = listOf("chocolat", "fondant", "brownie"),
            )
            else -> {
                if (q.isBlank()) return null
                // Generic free-text: soft profile from colour keywords in the query
                DishProfile(
                    category = null,
                    preferredColors = emptySet(),
                    preferredCategories = emptySet(),
                    preferredGrapes = emptyList(),
                    preferredSugar = emptySet(),
                    styles = defaultStylesForQuery(query),
                    keywords = q.split(Regex("\\s+")).filter { it.length >= 3 },
                )
            }
        }
    }

    private fun inferCategoryId(q: String): String? {
        // Direct alias scan even when findCategory failed on exact match
        for (cat in dishCategories) {
            if (cat.aliases.any { normalize(it) in q }) return cat.id
        }
        // Extra free-text synonyms not listed as primary aliases
        return when {
            "saumon" in q -> "poisson"
            "huitre" in q || "huître" in q -> "fruits_de_mer"
            "foie gras" in q -> "desserts" // sweet wines — handled via sugar preference in desserts-like
            else -> null
        }
    }

    private fun scoreBottle(
        bottle: Bottle,
        profile: DishProfile?,
        query: String,
        currentYear: Int,
    ): Int {
        if (profile == null) {
            // Free-text fallback: match against suggested pairings + bottle pairings
            val q = normalize(query)
            if (q.isBlank()) return 0
            var s = 0
            val haystack = normalize(
                (bottle.pairings + suggestPairings(bottle) + bottle.pairingNotes).joinToString(" "),
            )
            if (q in haystack) s += 40
            q.split(Regex("\\s+")).filter { it.length >= 3 }.forEach { token ->
                if (token in haystack) s += 15
            }
            if (bottle.quantity > 0) s += 5
            when (bottle.agingStatus(currentYear)) {
                AgingStatus.AT_PEAK, AgingStatus.DRINK_SOON, AgingStatus.READY -> s += 5
                else -> Unit
            }
            return s
        }

        var score = 0
        if (bottle.color in profile.preferredColors) score += 40
        if (bottle.color in profile.avoidColors) score -= 30
        if (bottle.category in profile.preferredCategories) score += 25
        if (bottle.sugarLevel in profile.preferredSugar) score += 20

        val grapes = bottle.grapes.map { normalize(it) }
        profile.preferredGrapes.forEach { pref ->
            if (grapes.any { pref in it }) score += 20
        }

        // Textual overlap with dish keywords vs bottle pairings / suggestions
        val suggested = suggestPairings(bottle, limit = 10)
        val haystack = normalize(
            (bottle.pairings + suggested + listOf(bottle.pairingNotes, bottle.appellation, bottle.domain)).joinToString(" "),
        )
        profile.keywords.forEach { kw ->
            if (normalize(kw) in haystack) score += 15
        }
        val q = normalize(query)
        if (q.isNotBlank() && q in haystack) score += 10

        // Soft cellar preference signals (also used as tie-breakers in sort)
        if (bottle.quantity > 0) score += 8
        when (bottle.agingStatus(currentYear)) {
            AgingStatus.AT_PEAK -> score += 14
            AgingStatus.DRINK_SOON -> score += 12
            AgingStatus.READY -> score += 10
            AgingStatus.PAST -> score += 4
            AgingStatus.TOO_YOUNG -> score -= 6
            null -> Unit
        }
        if (bottle.favorite) score += 3

        return score
    }

    private fun matchReasons(bottle: Bottle, profile: DishProfile?, query: String): List<String> {
        if (profile == null) return emptyList()
        val reasons = mutableListOf<String>()
        if (bottle.color in profile.preferredColors) {
            reasons += when (bottle.color) {
                WineColor.RED -> "Rouge adapté"
                WineColor.WHITE -> "Blanc adapté"
                WineColor.ROSE -> "Rosé adapté"
                WineColor.SPARKLING -> "Effervescent adapté"
            }
        }
        if (bottle.category in profile.preferredCategories) {
            reasons += "Région favorable"
        }
        val matchedGrape = bottle.grapes.firstOrNull { g ->
            val ng = normalize(g)
            profile.preferredGrapes.any { pref -> pref in ng }
        }
        if (matchedGrape != null) reasons += "Cépage $matchedGrape"
        if (bottle.sugarLevel in profile.preferredSugar && bottle.sugarLevel != SugarLevel.SEC) {
            reasons += "Sucre résiduel adapté"
        }
        return reasons.take(3)
    }

    private fun defaultStylesForQuery(query: String): List<WineStyleSuggestion> {
        val q = normalize(query)
        if (q.isBlank()) {
            return listOf(
                WineStyleSuggestion("Champagne / Crémant", "Polyvalent à l'apéritif"),
                WineStyleSuggestion("Bordeaux ou Bourgogne rouge", "Viandes et fromages"),
                WineStyleSuggestion("Blanc sec de Loire ou Chablis", "Poissons et fruits de mer"),
            )
        }
        return listOf(
            WineStyleSuggestion("Vin adapté au plat", "Choisissez selon la sauce et l'intensité du mets"),
            WineStyleSuggestion("Blanc sec vif", "Poissons, légumes, fromages frais"),
            WineStyleSuggestion("Rouge fruité", "Viandes blanches, grillades légères"),
        )
    }

    /** Lowercase + strip accents for robust French matching. */
    internal fun normalize(text: String): String {
        val lower = text.trim().lowercase()
        if (lower.isEmpty()) return lower
        val sb = StringBuilder(lower.length)
        for (ch in lower) {
            when (ch) {
                'à', 'á', 'â', 'ä', 'ã' -> sb.append('a')
                'è', 'é', 'ê', 'ë' -> sb.append('e')
                'ì', 'í', 'î', 'ï' -> sb.append('i')
                'ò', 'ó', 'ô', 'ö', 'õ' -> sb.append('o')
                'ù', 'ú', 'û', 'ü' -> sb.append('u')
                'ý', 'ÿ' -> sb.append('y')
                'ç' -> sb.append('c')
                'ñ' -> sb.append('n')
                'œ' -> sb.append("oe")
                'æ' -> sb.append("ae")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}

/** A chip category on the Accords screen. */
data class DishCategory(
    val id: String,
    val label: String,
    val aliases: List<String>,
)

/** A cellar bottle ranked for a dish. */
data class BottleMatch(
    val bottle: Bottle,
    val score: Int,
    val reasons: List<String> = emptyList(),
)

/** Wine style advice when the cellar has no (or few) matches. */
data class WineStyleSuggestion(
    val label: String,
    val reason: String,
)

/** Result of a reverse dish ? wine query. */
data class DishMatchResult(
    val cellarMatches: List<BottleMatch>,
    val recommendedStyles: List<WineStyleSuggestion>,
    val matchedCategory: DishCategory? = null,
)
