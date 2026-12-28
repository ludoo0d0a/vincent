package fr.geoking.vincent.screens

import fr.geoking.vincent.model.RackCell
import fr.geoking.vincent.model.RackMode
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CellarRackLogicTest {

    private val catalog = rackFilterCatalog()

    private fun cell(
        occupied: Boolean = true,
        vintage: String? = "2018",
        price: Int? = 40,
        color: WineColor? = WineColor.RED,
        category: WineCategory? = WineCategory.BORDEAUX,
    ) = RackCell(
        row = "A",
        occupied = occupied,
        vintage = vintage,
        price = price,
        color = color,
        category = category,
    )

    @Test
    fun legendIsEmptyInColorMode() {
        assertTrue(rackLegendFilters(RackMode.COLOR, catalog).isEmpty())
        assertFalse(rackModeTintsFill(RackMode.COLOR))
    }

    @Test
    fun legendMatchesModeBuckets() {
        val vintage = rackLegendFilters(RackMode.VINTAGE, catalog)
        assertEquals(listOf("? 2015", "2016–19", "2020+"), vintage.map { it.label })
        assertTrue(vintage.all { it.swatch != null })

        val price = rackLegendFilters(RackMode.PRICE, catalog)
        assertEquals(listOf("? 25 €", "25–50 €", "> 50 €"), price.map { it.label })

        val provenance = rackLegendFilters(RackMode.CATEGORY, catalog)
        assertEquals(WineCategory.entries.size, provenance.size)
        assertTrue(rackModeTintsFill(RackMode.VINTAGE))
    }

    @Test
    fun toggleAndCountFilters() {
        var active = emptySet<String>()
        active = toggleFilterId(active, "vintage_le_2015")
        assertEquals(1, activeFilterCount(active))
        active = toggleFilterId(active, "price_gt_50")
        assertEquals(2, activeFilterCount(active))
        active = toggleFilterId(active, "vintage_le_2015")
        assertEquals(1, activeFilterCount(active))
        assertEquals(setOf("price_gt_50"), active)
    }

    @Test
    fun matchingUsesOrWithinSectionAndAcrossSections() {
        val midVintage = cell(vintage = "2018", price = 40)
        assertTrue(cellMatchesActiveFilters(midVintage, emptySet(), catalog))

        // Within vintage: OR — 2018 matches 2016–19 only.
        assertTrue(
            cellMatchesActiveFilters(
                midVintage,
                setOf("vintage_2016_19", "vintage_le_2015"),
                catalog,
            ),
        )
        assertFalse(
            cellMatchesActiveFilters(
                midVintage,
                setOf("vintage_le_2015"),
                catalog,
            ),
        )

        // Across sections: AND — vintage band + price band must both pass.
        assertTrue(
            cellMatchesActiveFilters(
                midVintage,
                setOf("vintage_2016_19", "price_25_50"),
                catalog,
            ),
        )
        assertFalse(
            cellMatchesActiveFilters(
                midVintage,
                setOf("vintage_2016_19", "price_gt_50"),
                catalog,
            ),
        )
    }

    @Test
    fun colorAndCategoryFilters() {
        val roseLoire = cell(color = WineColor.ROSE, category = WineCategory.LOIRE, vintage = "2021", price = 18)
        assertTrue(cellMatchesActiveFilters(roseLoire, setOf("color_rose"), catalog))
        assertFalse(cellMatchesActiveFilters(roseLoire, setOf("color_red"), catalog))
        assertTrue(cellMatchesActiveFilters(roseLoire, setOf("cat_loire"), catalog))
        assertTrue(
            cellMatchesActiveFilters(
                roseLoire,
                setOf("color_rose", "vintage_2020_plus", "price_le_25"),
                catalog,
            ),
        )
    }

    @Test
    fun fillSwatchesAreSoftTints() {
        val legend = rackLegendFilters(RackMode.VINTAGE, catalog)
        // Soft fill must differ from a pure opaque hue (lerp toward white).
        assertTrue(legend.all { swatch ->
            val c = swatch.swatch!!
            c.red > 0.4f && c.green > 0.4f && c.blue > 0.4f
        })
    }
}
