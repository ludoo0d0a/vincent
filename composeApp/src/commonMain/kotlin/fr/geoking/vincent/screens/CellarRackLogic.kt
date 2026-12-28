package fr.geoking.vincent.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import fr.geoking.vincent.model.RackCell
import fr.geoking.vincent.model.RackMode
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.rackCategoryPalette
import fr.geoking.vincent.ui.rackPriceHue
import fr.geoking.vincent.ui.rackVintageHue
import fr.geoking.vincent.ui.rackYearOf

/** Filter groups shown in the Casiers filter bottom sheet. */
enum class RackFilterSection {
    VINTAGE,
    PRICE,
    COLOR,
    CATEGORY,
}

/**
 * A single rack filter definition. [swatch] is the exact cell-background tint used in
 * the legend when this filter belongs to the active view mode; null means "sheet only".
 */
data class RackFilterDef(
    val id: String,
    val section: RackFilterSection,
    val label: String,
    val swatch: Color?,
    val test: (RackCell) -> Boolean,
)

/** Soft fill applied on top of a mode hue — must match [Cell] interiors. */
internal const val RackFillLerpFraction = 0.22f

fun rackFillFromHue(hue: Color): Color = lerp(Color.White, hue, RackFillLerpFraction)

/** Neutral occupied-cell fill when the view mode is Couleur (border carries wine colour). */
val RackNeutralFill: Color = VincentColors.Surface2

private fun categoryLabel(cat: WineCategory): String = when (cat) {
    WineCategory.BORDEAUX -> "Bordeaux"
    WineCategory.BOURGOGNE -> "Bourgogne"
    WineCategory.RHONE -> "Rhône"
    WineCategory.PROVENCE -> "Provence"
    WineCategory.LOIRE -> "Loire"
    WineCategory.CHAMPAGNE -> "Champagne"
    WineCategory.OTHER -> "Autre"
}

/** Legend + sheet filters available on the Casiers screen. */
fun rackFilterCatalog(): List<RackFilterDef> {
    val vintageAndPrice = listOf(
        RackFilterDef(
            id = "vintage_le_2015",
            section = RackFilterSection.VINTAGE,
            label = "? 2015",
            swatch = rackFillFromHue(rackVintageHue(2010)),
            test = { (rackYearOf(it) ?: Int.MAX_VALUE) <= 2015 },
        ),
        RackFilterDef(
            id = "vintage_2016_19",
            section = RackFilterSection.VINTAGE,
            label = "2016–19",
            swatch = rackFillFromHue(rackVintageHue(2017)),
            test = { rackYearOf(it)?.let { y -> y in 2016..2019 } == true },
        ),
        RackFilterDef(
            id = "vintage_2020_plus",
            section = RackFilterSection.VINTAGE,
            label = "2020+",
            swatch = rackFillFromHue(rackVintageHue(2022)),
            test = { (rackYearOf(it) ?: 0) >= 2020 },
        ),
        RackFilterDef(
            id = "price_le_25",
            section = RackFilterSection.PRICE,
            label = "? 25 €",
            swatch = rackFillFromHue(rackPriceHue(20)),
            test = { (it.price ?: Int.MAX_VALUE) <= 25 },
        ),
        RackFilterDef(
            id = "price_25_50",
            section = RackFilterSection.PRICE,
            label = "25–50 €",
            swatch = rackFillFromHue(rackPriceHue(40)),
            test = { it.price?.let { p -> p in 26..50 } == true },
        ),
        RackFilterDef(
            id = "price_gt_50",
            section = RackFilterSection.PRICE,
            label = "> 50 €",
            swatch = rackFillFromHue(rackPriceHue(80)),
            test = { (it.price ?: 0) > 50 },
        ),
        RackFilterDef(
            id = "color_red",
            section = RackFilterSection.COLOR,
            label = "Rouge",
            swatch = null,
            test = { it.color == WineColor.RED },
        ),
        RackFilterDef(
            id = "color_white",
            section = RackFilterSection.COLOR,
            label = "Blanc",
            swatch = null,
            test = { it.color == WineColor.WHITE },
        ),
        RackFilterDef(
            id = "color_rose",
            section = RackFilterSection.COLOR,
            label = "Rosé",
            swatch = null,
            test = { it.color == WineColor.ROSE },
        ),
        RackFilterDef(
            id = "color_sparkling",
            section = RackFilterSection.COLOR,
            label = "Effervescent",
            swatch = null,
            test = { it.color == WineColor.SPARKLING },
        ),
    )
    val categories = WineCategory.entries.mapIndexed { index, cat ->
        RackFilterDef(
            id = "cat_${cat.name.lowercase()}",
            section = RackFilterSection.CATEGORY,
            label = categoryLabel(cat),
            swatch = rackFillFromHue(rackCategoryPalette[index % rackCategoryPalette.size]),
            test = { it.category == cat },
        )
    }
    return vintageAndPrice + categories
}

/** Legend pills for the active view mode (empty in Couleur — fill stays neutral). */
fun rackLegendFilters(mode: RackMode, catalog: List<RackFilterDef> = rackFilterCatalog()): List<RackFilterDef> {
    val section = when (mode) {
        RackMode.COLOR -> return emptyList()
        RackMode.PRICE -> RackFilterSection.PRICE
        RackMode.VINTAGE -> RackFilterSection.VINTAGE
        RackMode.CATEGORY -> RackFilterSection.CATEGORY
    }
    return catalog.filter { it.section == section && it.swatch != null }
}

/**
 * A cell matches when every active section has at least one matching filter
 * (OR within a section, AND across sections). No active filters ? all match.
 */
fun cellMatchesActiveFilters(
    cell: RackCell,
    activeIds: Set<String>,
    catalog: List<RackFilterDef> = rackFilterCatalog(),
): Boolean {
    if (activeIds.isEmpty()) return true
    val active = catalog.filter { it.id in activeIds }
    if (active.isEmpty()) return true
    return active.groupBy { it.section }.all { (_, group) -> group.any { it.test(cell) } }
}

fun toggleFilterId(activeIds: Set<String>, id: String): Set<String> =
    if (id in activeIds) activeIds - id else activeIds + id

fun activeFilterCount(activeIds: Set<String>): Int = activeIds.size

/** Whether the mode tints occupied-cell backgrounds (Couleur keeps them neutral). */
fun rackModeTintsFill(mode: RackMode): Boolean = mode != RackMode.COLOR
