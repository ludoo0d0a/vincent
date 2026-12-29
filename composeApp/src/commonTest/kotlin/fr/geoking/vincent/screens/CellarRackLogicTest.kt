package fr.geoking.vincent.screens

import fr.geoking.vincent.model.RackCell
import fr.geoking.vincent.model.RackMode
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.cellar_filter_price_25_50
import vincent.composeapp.generated.resources.cellar_filter_price_over_50
import vincent.composeapp.generated.resources.cellar_filter_price_up_to_25
import vincent.composeapp.generated.resources.cellar_filter_vintage_2016_2019
import vincent.composeapp.generated.resources.cellar_filter_vintage_before_2016
import vincent.composeapp.generated.resources.cellar_filter_vintage_since_2020
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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

    private fun byId(id: String): RackFilterDef =
        assertNotNull(catalog.find { it.id == id }, "missing filter $id")

    @Test
    fun legendIsEmptyInColorMode() {
        assertTrue(rackLegendFilters(RackMode.COLOR, catalog).isEmpty())
        assertFalse(rackModeTintsFill(RackMode.COLOR))
    }

    @Test
    fun vintageAndPriceFilterIdsAndLabelsStayStable() {
        val vintage = rackLegendFilters(RackMode.VINTAGE, catalog)
        assertEquals(
            listOf("vintage_le_2015", "vintage_2016_19", "vintage_2020_plus"),
            vintage.map { it.id },
        )
        assertEquals(
            listOf(
                Res.string.cellar_filter_vintage_before_2016,
                Res.string.cellar_filter_vintage_2016_2019,
                Res.string.cellar_filter_vintage_since_2020,
            ),
            vintage.map { it.label },
        )
        assertTrue(vintage.all { it.swatch != null })

        val price = rackLegendFilters(RackMode.PRICE, catalog)
        assertEquals(
            listOf("price_le_25", "price_25_50", "price_gt_50"),
            price.map { it.id },
        )
        assertEquals(
            listOf(
                Res.string.cellar_filter_price_up_to_25,
                Res.string.cellar_filter_price_25_50,
                Res.string.cellar_filter_price_over_50,
            ),
            price.map { it.label },
        )

        val provenance = rackLegendFilters(RackMode.CATEGORY, catalog)
        assertEquals(WineCategory.entries.size, provenance.size)
        assertTrue(rackModeTintsFill(RackMode.VINTAGE))
    }

    @Test
    fun vintageFilterSelectionRanges() {
        val before = byId("vintage_le_2015")
        val mid = byId("vintage_2016_19")
        val since = byId("vintage_2020_plus")

        assertTrue(before.test(cell(vintage = "2015")))
        assertTrue(before.test(cell(vintage = "2010")))
        assertFalse(before.test(cell(vintage = "2016")))

        assertTrue(mid.test(cell(vintage = "2016")))
        assertTrue(mid.test(cell(vintage = "2019")))
        assertFalse(mid.test(cell(vintage = "2015")))
        assertFalse(mid.test(cell(vintage = "2020")))

        assertTrue(since.test(cell(vintage = "2020")))
        assertTrue(since.test(cell(vintage = "2024")))
        assertFalse(since.test(cell(vintage = "2019")))
    }

    @Test
    fun priceFilterSelectionRanges() {
        val upTo = byId("price_le_25")
        val mid = byId("price_25_50")
        val over = byId("price_gt_50")

        assertTrue(upTo.test(cell(price = 25)))
        assertTrue(upTo.test(cell(price = 10)))
        assertFalse(upTo.test(cell(price = 26)))

        assertTrue(mid.test(cell(price = 26)))
        assertTrue(mid.test(cell(price = 50)))
        assertFalse(mid.test(cell(price = 25)))
        assertFalse(mid.test(cell(price = 51)))

        assertTrue(over.test(cell(price = 51)))
        assertFalse(over.test(cell(price = 50)))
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
