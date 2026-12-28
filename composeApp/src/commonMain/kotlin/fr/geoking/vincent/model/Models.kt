package fr.geoking.vincent.model

import androidx.compose.ui.graphics.Color
import fr.geoking.vincent.theme.VincentColors
import org.jetbrains.compose.resources.StringResource
import vincent.composeapp.generated.resources.*

/** The four wine colours surfaced everywhere (filters, tags, rack caps). */
enum class WineColor(
    val label: StringResource,
    val glass: Color,
    val tagBg: Color,
    val tagFg: Color,
) {
    RED(Res.string.color_red, VincentColors.Red, Color(0xFFF4E2E1), Color(0xFF8E2A28)),
    WHITE(Res.string.color_white, VincentColors.WhiteWine, Color(0xFFF6EFDB), Color(0xFF8A6B1F)),
    ROSE(Res.string.color_rose, VincentColors.Rose, Color(0xFFF8E6EA), Color(0xFF9E4A5C)),
    SPARKLING(Res.string.color_sparkling, VincentColors.Bubbly, Color(0xFFF6F1DC), Color(0xFF7E7327));
}

/** Major wine regions used for the rack "Provenance" mode and search. */
enum class WineCategory(val short: String, val label: StringResource) {
    BORDEAUX("BX", Res.string.cat_bordeaux),
    BOURGOGNE("BG", Res.string.cat_bourgogne),
    RHONE("RH", Res.string.cat_rhone),
    PROVENCE("PR", Res.string.cat_provence),
    LOIRE("LO", Res.string.cat_loire),
    CHAMPAGNE("CH", Res.string.cat_champagne),
    /** Alsace, Languedoc, foreign regions, or anything that does not match a macro region. */
    OTHER("AU", Res.string.cat_other);
}

/** The four aging status labels shown on the bottle detail. */
enum class AgingStatus(val label: StringResource, val color: Color) {
    MUST_KEEP(Res.string.aging_must_keep, Color(0xFF9B2F2C)),     // Red
    TO_KEEP(Res.string.aging_to_keep, Color(0xFFD69A3C)),       // Amber
    DRINK_NOW(Res.string.aging_drink_now, Color(0xFF3E9A68)),    // Green
    OVERDUE(Res.string.aging_overdue, Color(0xFF6E707A));        // Muted
}

/** Wine sugar levels (residual sugar). */
enum class SugarLevel(val label: StringResource) {
    SEC(Res.string.sugar_sec),
    DEMI_SEC(Res.string.sugar_demi_sec),
    MOELLEUX(Res.string.sugar_moelleux);
}

/** How a buyer acquired a bottle / why it is kept. */
enum class AddSource(val label: StringResource) {
    VOICE(Res.string.source_voice),
    SCAN(Res.string.source_scan),
    PHOTO(Res.string.source_photo),
    MANUAL(Res.string.source_manual);
}

/** Kind of photo attached to a bottle. */
enum class BottlePhotoKind(val label: String, val suffix: String) {
    BOTTLE("Bouteille", "bottle"),
    LABEL("Étiquette", "label"),
    BACK("Dos", "back"),
}

/** Aroma/structure axes (0–10) from a wine-data provider, shown as bars on the detail screen. */
data class FlavorProfile(
    val sweetness: Int,
    val acidity: Int,
    val tannins: Int,
    val alcohol: Int,
    val body: Int,
    val finish: Int,
)

data class Bottle(
    val id: String,
    val domain: String,
    val appellation: String,
    val color: WineColor,
    val category: WineCategory,
    val vintage: String,            // e.g. "2016" or "NM"
    val price: Int,                 // unit price, in euros
    val quantity: Int,
    val rating: Double,             // /5
    val cellarSpot: String,         // e.g. "B3"
    val provenance: String,         // e.g. "Saint-Julien, FR"
    val merchant: String,           // caviste / magasin
    val purchaseDate: String,
    val occasion: String,
    val alcoholLevel: Double = 0.0,
    val sugarLevel: SugarLevel = SugarLevel.SEC,
    val favorite: Boolean = false,
    val pairings: List<String> = emptyList(),
    val drinkFrom: Int = 0,
    val drinkTo: Int = 0,
    val drinkNow: Float = 0.5f,     // 0..1 position within the drink window
    val agingPotential: Int = 0,    // years from vintage
    val tastingNotes: String = "",
    // Rich provider detail (grapeminds /wines/{id} + /drinking-periods/{id}).
    val description: String = "",          // overview paragraph
    val pairingNotes: String = "",         // food-pairing prose (chips live in [pairings])
    val grapes: List<String> = emptyList(),
    val flavorProfile: FlavorProfile? = null,
    val maturity: String = "",             // drink-window statement + young/ripe/storage notes
    val source: AddSource = AddSource.MANUAL,
    val addedLabel: String = "",    // e.g. "09:32" or "Lun."
    val photoBottle: String? = null,
    val photoLabel: String? = null,
    val photoBack: String? = null,
    val addedAt: Long = 0,
)

fun Bottle.photo(kind: BottlePhotoKind): String? = when (kind) {
    BottlePhotoKind.BOTTLE -> photoBottle
    BottlePhotoKind.LABEL -> photoLabel
    BottlePhotoKind.BACK -> photoBack
}

fun Bottle.withPhoto(kind: BottlePhotoKind, uri: String?): Bottle = when (kind) {
    BottlePhotoKind.BOTTLE -> copy(photoBottle = uri)
    BottlePhotoKind.LABEL -> copy(photoLabel = uri)
    BottlePhotoKind.BACK -> copy(photoBack = uri)
}

/** Best photo to show as a list thumbnail: étiquette → bouteille → dos. */
fun Bottle.thumbnailUri(): String? = photoLabel ?: photoBottle ?: photoBack

/** Start of the drink window — explicit years or vintage + half the aging potential. */
fun Bottle.effectiveDrinkFrom(): Int {
    val v = vintage.toIntOrNull()
    return if (drinkFrom > 0) drinkFrom else v?.plus(agingPotential / 2) ?: 0
}

/** End of the drink window — explicit years or vintage + full aging potential. */
fun Bottle.effectiveDrinkTo(): Int {
    val v = vintage.toIntOrNull()
    return if (drinkTo > 0) drinkTo else v?.plus(agingPotential) ?: 0
}

/** 0..1 position of [currentYear] within the effective drink window. */
fun Bottle.effectiveDrinkNow(currentYear: Int): Float {
    val from = effectiveDrinkFrom()
    val to = effectiveDrinkTo()
    if (to <= from) return drinkNow
    return ((currentYear - from).toFloat() / (to - from)).coerceIn(0f, 1f)
}

fun Bottle.hasDrinkWindow(): Boolean = effectiveDrinkTo() > 0

/** Deduces the aging status from the drink window or vintage + potential. */
fun Bottle.agingStatus(currentYear: Int): AgingStatus? {
    val effectiveDrinkFrom = effectiveDrinkFrom()
    val effectiveDrinkTo = effectiveDrinkTo()
    if (effectiveDrinkTo > 0) {
        return when {
            currentYear > effectiveDrinkTo -> AgingStatus.OVERDUE
            currentYear >= effectiveDrinkFrom -> AgingStatus.DRINK_NOW
            currentYear >= effectiveDrinkFrom - 2 -> AgingStatus.TO_KEEP
            else -> AgingStatus.MUST_KEEP
        }
    }
    return null
}

/**
 * Link a rack cell to a cellar bottle: prefer [RackCell.bottleId] (PLOC IdVin),
 * then colour + vintage (+ price when both sides have one).
 */
fun RackCell.matchingBottle(pool: List<Bottle>): Bottle? {
    if (!occupied) return null
    bottleId?.takeIf { it.isNotBlank() }?.let { id ->
        pool.firstOrNull { it.id == id }?.let { return it }
    }
    val v2 = vintage?.takeLast(2) ?: return null
    return pool.firstOrNull { b ->
        (color == null || b.color == color) &&
            b.vintage.takeLast(2) == v2 &&
            (price == null || b.price == price)
    }
}

/** A single physical slot in a rack grid. */
data class RackCell(
    val row: String,
    val occupied: Boolean,
    val color: WineColor? = null,
    val category: WineCategory? = null,
    val vintage: String? = null,
    val price: Int? = null,
    val selected: Boolean = false,
    /** Stable bottle id when known (e.g. PLOC IdVin) — preferred by [matchingBottle]. */
    val bottleId: String? = null,
)

/**
 * Map free-text region / appellation / wine name to a [WineCategory] rack bucket.
 * Unknown / blank regions fall back to [WineCategory.OTHER] (not Bordeaux).
 */
fun wineCategoryFromText(text: String): WineCategory {
    val v = text.trim().lowercase()
    if (v.isEmpty()) return WineCategory.OTHER
    return when {
        "champagne" in v || "reims" in v || "épernay" in v || "epernay" in v -> WineCategory.CHAMPAGNE
        "bourgogne" in v || "burgundy" in v || "chablis" in v || "beaujolais" in v ||
            "mâcon" in v || "macon" in v || "nuits" in v || "beaune" in v ||
            "pouilly-fuissé" in v || "pouilly-fuisse" in v -> WineCategory.BOURGOGNE
        "rhône" in v || "rhone" in v || "gigondas" in v || "châteauneuf" in v ||
            "chateauneuf" in v || "hermitage" in v || "crozes" in v ||
            "rôtie" in v || "rotie" in v || "ardèche" in v || "ardeche" in v ||
            "vacqueyras" in v || "rasteau" in v || "condrieu" in v -> WineCategory.RHONE
        "provence" in v || "bandol" in v || "cassis" in v || "palette" in v -> WineCategory.PROVENCE
        "loire" in v || "sancerre" in v || "anjou" in v || "bourgueil" in v ||
            "chinon" in v || "muscadet" in v || "vouvray" in v || "saumur" in v ||
            "pouilly" in v || "menetou" in v || "quincy" in v -> WineCategory.LOIRE
        "bordeaux" in v || "médoc" in v || "medoc" in v || "émilion" in v ||
            "emilion" in v || "pomerol" in v || "graves" in v || "sauternes" in v ||
            "pauillac" in v || "margaux" in v || "saint-julien" in v ||
            "st-julien" in v || "entre-deux-mers" in v -> WineCategory.BORDEAUX
        else -> WineCategory.OTHER
    }
}

/** What the rack overlay shows on each occupied cell. */
enum class RackMode(val label: StringResource) {
    COLOR(Res.string.cellar_mode_color),
    PRICE(Res.string.cellar_mode_price),
    VINTAGE(Res.string.cellar_mode_vintage),
    CATEGORY(Res.string.cellar_mode_category);
}

data class ColorBreakdown(val color: WineColor, val percent: Int)

data class Tasting(
    val id: String,
    val bottleId: String? = null,
    val wineName: String,
    val date: String,
    val rating: Double,
    val notes: String,
    val color: WineColor? = null,
    val vintage: String? = null,
    val place: String = "",
)

data class Producer(
    val id: String,
    val name: String,
    val region: String = "",
    val country: String = "",
    val website: String = "",
    val email: String = "",
    val phone: String = "",
)

data class Region(
    val id: String,
    val name: String,
    val country: String = "",
    val description: String = "",
)

/** Grape variety from VIVC or user import. */
data class Grape(
    val id: String,
    val name: String,
    val color: String = "",
    val vivcNumber: Int = 0,
    val country: String = "",
    val aliases: List<String> = emptyList(),
)

/** French AOC/AOP/IGP appellation from INAO SIQO (+ optional map asset). */
data class Appellation(
    val id: String,
    val name: String,
    val sign: String = "",
    val category: String = "",
    val department: String = "",
    val inaoId: Int = 0,
    val geoAsset: String = "",
)

data class Supplier(
    val id: String,
    val name: String,
    val type: String = "",
    val website: String = "",
    val email: String = "",
    val phone: String = "",
)
