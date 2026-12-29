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
import org.jetbrains.compose.resources.StringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.cellar_filter_price_25_50
import vincent.composeapp.generated.resources.cellar_filter_price_over_50
import vincent.composeapp.generated.resources.cellar_filter_price_up_to_25
import vincent.composeapp.generated.resources.cellar_filter_vintage_2016_2019
import vincent.composeapp.generated.resources.cellar_filter_vintage_before_2016
import vincent.composeapp.generated.resources.cellar_filter_vintage_since_2020
import vincent.composeapp.generated.resources.color_red
import vincent.composeapp.generated.resources.color_rose
import vincent.composeapp.generated.resources.color_sparkling
import vincent.composeapp.generated.resources.color_white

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
    val label: StringResource,
    val swatch: Color?,
    val test: (RackCell) -> Boolean,
)

/** Soft fill applied on top of a mode hue — must match [Cell] interiors. */
internal const val RackFillLerpFraction = 0.22f

fun rackFillFromHue(hue: Color): Color = lerp(Color.White, hue, RackFillLerpFraction)

/** Neutral occupied-cell fill when the view mode is Couleur (border carries wine colour). */
val RackNeutralFill: Color = VincentColors.Surface2

/** Legend + sheet filters available on the Casiers screen. */
fun rackFilterCatalog(): List<RackFilterDef> {
    val vintageAndPrice = listOf(
        RackFilterDef(
            id = "vintage_le_2015",
            section = RackFilterSection.VINTAGE,
            label = Res.string.cellar_filter_vintage_before_2016,
            swatch = rackFillFromHue(rackVintageHue(2010)),
            test = { (rackYearOf(it) ?: Int.MAX_VALUE) <= 2015 },
        ),
        RackFilterDef(
            id = "vintage_2016_19",
            section = RackFilterSection.VINTAGE,
            label = Res.string.cellar_filter_vintage_2016_2019,
            swatch = rackFillFromHue(rackVintageHue(2017)),
            test = { rackYearOf(it)?.let { y -> y in 2016..2019 } == true },
        ),
        RackFilterDef(
            id = "vintage_2020_plus",
            section = RackFilterSection.VINTAGE,
            label = Res.string.cellar_filter_vintage_since_2020,
            swatch = rackFillFromHue(rackVintageHue(2022)),
            test = { (rackYearOf(it) ?: 0) >= 2020 },
        ),
        RackFilterDef(
            id = "price_le_25",
            section = RackFilterSection.PRICE,
            label = Res.string.cellar_filter_price_up_to_25,
            swatch = rackFillFromHue(rackPriceHue(20)),
            test = { (it.price ?: Int.MAX_VALUE) <= 25 },
        ),
        RackFilterDef(
            id = "price_25_50",
            section = RackFilterSection.PRICE,
            label = Res.string.cellar_filter_price_25_50,
            swatch = rackFillFromHue(rackPriceHue(40)),
            test = { it.price?.let { p -> p in 26..50 } == true },
        ),
        RackFilterDef(
            id = "price_gt_50",
            section = RackFilterSection.PRICE,
            label = Res.string.cellar_filter_price_over_50,
            swatch = rackFillFromHue(rackPriceHue(80)),
            test = { (it.price ?: 0) > 50 },
        ),
        RackFilterDef(
            id = "color_red",
            section = RackFilterSection.COLOR,
            label = Res.string.color_red,
            swatch = null,
            test = { it.color == WineColor.RED },
        ),
        RackFilterDef(
            id = "color_white",
            section = RackFilterSection.COLOR,
            label = Res.string.color_white,
            swatch = null,
            test = { it.color == WineColor.WHITE },
        ),
        RackFilterDef(
            id = "color_rose",
            section = RackFilterSection.COLOR,
            label = Res.string.color_rose,
            swatch = null,
            test = { it.color == WineColor.ROSE },
        ),
        RackFilterDef(
            id = "color_sparkling",
            section = RackFilterSection.COLOR,
            label = Res.string.color_sparkling,
            swatch = null,
            test = { it.color == WineColor.SPARKLING },
        ),
    )
    val categories = WineCategory.entries.mapIndexed { index, cat ->
        RackFilterDef(
            id = "cat_${cat.name.lowercase()}",
            section = RackFilterSection.CATEGORY,
            label = cat.label,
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
 * (OR within a section, AND across sections). No active filters → all match.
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
