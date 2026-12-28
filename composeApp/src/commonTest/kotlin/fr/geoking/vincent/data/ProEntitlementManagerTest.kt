package fr.geoking.vincent.data

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProEntitlementManagerTest {

    private val pro = BillingCustomer(setOf("pro"))
    private val free = BillingCustomer(emptySet())

    private class FakeBackend(var customer: BillingCustomer) : BillingBackend {
        var offers: List<ProPackage> = listOf(
            ProPackage("\$rc_annual", ProPackageKind.ANNUAL, "19,99 €", "vincent_pro_annual:annual"),
            ProPackage("\$rc_monthly", ProPackageKind.MONTHLY, "2,99 €", "vincent_pro_monthly:monthly"),
        )
        var nextPurchase: BackendPurchase = BackendPurchase.Completed(BillingCustomer(setOf("pro")))
        var failOffers = false
        var userId: String? = null
        val calls = mutableListOf<String>()

        override suspend fun customer() = customer
        override suspend fun packages(): List<ProPackage> = if (failOffers) error("offline") else offers
        override suspend fun purchase(packageId: String): BackendPurchase {
            calls += "purchase:$packageId"
            return nextPurchase
        }
        override suspend fun restore() = customer
        override fun identifiedUserId() = userId
        override suspend fun logIn(userId: String): BillingCustomer {
            calls += "logIn:$userId"
            this.userId = userId
            return customer
        }
        override suspend fun logOut(): BillingCustomer {
            calls += "logOut"
            userId = null
            return BillingCustomer(emptySet())
        }
    }

    private fun manager(backend: BillingBackend, monetizationEnabled: Boolean = true) =
        BillingManager { monetizationEnabled }.apply { attach(backend) }

    @Test
    fun blankApiKeyKeepsAppUnrestricted(): Unit = runBlocking {
        // No BillingBackend attached == blank REVENUECAT_GOOGLE_API_KEY in production.
        val m = BillingManager()
        m.refresh()
        m.syncUser("uid")
        assertFalse(m.isConfigured.value)
        assertFalse(m.isMonetizationActive())
        assertFalse(m.isPro.value)
        assertTrue(m.hasProAccess())
        assertTrue(m.canAddBottles(adding = 1, currentTotal = 500))
        assertFalse(m.wouldExceedCap(adding = 1, currentTotal = 50))
        assertEquals(ProPackageFallbacks.all(), m.packages.value)
        assertTrue(m.packages.value.none { it.purchasable })
        assertEquals(PurchaseOutcome.Unavailable, m.purchase(m.packages.value.first().id))
        assertEquals(PurchaseOutcome.Unavailable, m.restorePurchases())
    }

    @Test
    fun onlyProEntitlementUnlocks() {
        val m = manager(FakeBackend(free))
        m.onCustomerUpdated(BillingCustomer(setOf("other")))
        assertFalse(m.isPro.value)
        assertFalse(m.hasProAccess())
        m.onCustomerUpdated(pro)
        assertTrue(m.isPro.value)
        assertTrue(m.hasProAccess())
        m.onCustomerUpdated(free)
        assertFalse(m.isPro.value)
    }

    @Test
    fun refreshLoadsLivePackagesInOrder(): Unit = runBlocking {
        val m = manager(FakeBackend(free))
        m.refresh()
        assertEquals(listOf(ProPackageKind.MONTHLY, ProPackageKind.ANNUAL), m.packages.value.map { it.kind })
    }

    @Test
    fun failedOfferingsKeepEntitlementAndShowFallback(): Unit = runBlocking {
        val backend = FakeBackend(pro).apply { failOffers = true }
        val m = manager(backend)
        m.refresh()
        assertTrue(m.isPro.value)
        assertEquals(ProPackageFallbacks.all(), m.packages.value)
        assertEquals(PurchaseOutcome.Unavailable, m.purchase(m.packages.value.first().id))
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun purchaseOutcomesDriveEntitlement(): Unit = runBlocking {
        val backend = FakeBackend(free)
        val m = manager(backend)
        m.refresh()
        backend.nextPurchase = BackendPurchase.Cancelled
        assertEquals(PurchaseOutcome.Cancelled, m.purchase("\$rc_annual"))
        assertFalse(m.isPro.value)
        backend.nextPurchase = BackendPurchase.Completed(free)
        assertEquals(PurchaseOutcome.NotEntitled, m.purchase("\$rc_annual"))
        backend.nextPurchase = BackendPurchase.Completed(pro)
        assertEquals(PurchaseOutcome.Success, m.purchase("\$rc_annual"))
        assertTrue(m.isPro.value)
    }

    @Test
    fun restoreReportsMissingAndFoundPurchases(): Unit = runBlocking {
        val backend = FakeBackend(free)
        val m = manager(backend)
        assertEquals(PurchaseOutcome.NotEntitled, m.restorePurchases())
        backend.customer = pro
        assertEquals(PurchaseOutcome.Success, m.restorePurchases())
        assertTrue(m.isPro.value)
    }

    @Test
    fun syncUserLogsInAndOutOnce(): Unit = runBlocking {
        val backend = FakeBackend(pro)
        val m = manager(backend)
        m.syncUser(null)
        assertTrue(backend.calls.isEmpty(), "anonymous users are never logged out")
        m.syncUser("firebase-uid")
        m.syncUser("firebase-uid")
        assertTrue(m.isPro.value)
        m.syncUser(null)
        assertNull(backend.userId)
        assertFalse(m.isPro.value)
        assertEquals(listOf("logIn:firebase-uid", "logOut"), backend.calls)
    }

    @Test
    fun capRequiresConfiguredBillingAndFollowsEntitlement() {
        val unconfigured = BillingManager()
        assertFalse(unconfigured.isMonetizationActive())
        assertTrue(unconfigured.canAddBottles(adding = 1, currentTotal = 50))

        val m = manager(FakeBackend(free))
        assertTrue(m.isMonetizationActive())
        assertTrue(m.canAddBottles(adding = 1, currentTotal = 49))
        assertTrue(m.wouldExceedCap(adding = 1, currentTotal = 50))
        m.onCustomerUpdated(pro)
        assertTrue(m.canAddBottles(adding = 1, currentTotal = 50))

        val disabled = manager(FakeBackend(free), monetizationEnabled = false)
        assertFalse(disabled.isMonetizationActive())
        assertTrue(disabled.hasProAccess())
        assertTrue(disabled.canAddBottles(adding = 1, currentTotal = 500))
    }

    @Test
    fun productIdsMapToPlans() {
        assertEquals(ProPackageKind.MONTHLY, ProPackageKind.fromProductId("vincent_pro_monthly:monthly"))
        assertEquals(ProPackageKind.LIFETIME, ProPackageKind.fromProductId("vincent_pro_lifetime"))
        assertNull(ProPackageKind.fromProductId("unknown"))
    }
}
