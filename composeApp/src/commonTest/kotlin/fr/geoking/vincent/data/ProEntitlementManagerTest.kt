package fr.geoking.vincent.data

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProEntitlementManagerTest {

    @BeforeTest
    fun setUp() {
        ProEntitlementManager.resetForTests(isPro = false)
        Cellar.bottles.clear()
    }

    @AfterTest
    fun tearDown() {
        ProEntitlementManager.resetForTests(isPro = false)
        Cellar.bottles.clear()
    }

    @Test
    fun defaultIsNotPro() {
        assertFalse(ProEntitlementManager.isPro.value)
        assertEquals(ProPackageFallbacks.all(), ProEntitlementManager.packages.value)
    }

    @Test
    fun setProUpdatesStateFlow() {
        ProEntitlementManager.setProForTests(true)
        assertTrue(ProEntitlementManager.isPro.value)
        ProEntitlementManager.setProForTests(false)
        assertFalse(ProEntitlementManager.isPro.value)
    }

    @Test
    fun canAddRespectsEntitlementWhenMonetizationOn() {
        // Fill to the free cap via quantities.
        if (!Features.monetizationEnabled) return
        assertTrue(ProEntitlementManager.canAddBottles(adding = 1, currentTotal = 49))
        assertFalse(ProEntitlementManager.canAddBottles(adding = 1, currentTotal = 50))
        ProEntitlementManager.setProForTests(true)
        assertTrue(ProEntitlementManager.canAddBottles(adding = 1, currentTotal = 50))
    }
}
