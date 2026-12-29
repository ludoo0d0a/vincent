package fr.geoking.vincent.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Active entitlement identifiers for the current billing user. */
data class BillingCustomer(val activeEntitlements: Set<String>) {
    val isPro: Boolean get() = PRO_ENTITLEMENT_ID in activeEntitlements
}

sealed interface BackendPurchase {
    data class Completed(val customer: BillingCustomer) : BackendPurchase
    data object Cancelled : BackendPurchase
    data object Unavailable : BackendPurchase
}

/** Store-facing billing calls. Implemented by RevenueCat on Android and by fakes in tests. */
interface BillingBackend {
    suspend fun customer(): BillingCustomer
    suspend fun packages(): List<ProPackage>
    suspend fun purchase(packageId: String): BackendPurchase
    suspend fun restore(): BillingCustomer

    /** Identifier of a signed-in (non-anonymous) user, or null for an anonymous one. */
    fun identifiedUserId(): String?
    suspend fun logIn(userId: String): BillingCustomer
    suspend fun logOut(): BillingCustomer
}

/** Application-wide Vincent billing and entitlement state. */
object ProEntitlementManager : BillingManager({ Features.monetizationEnabled })

/**
 * Owns Vincent Pro entitlement state. Without a [BillingBackend] (blank API key)
 * the app stays fully unrestricted and never throws — safe to ship before
 * RevenueCat is configured. Caps and Pro gates activate only once a backend
 * is attached while monetization remains enabled.
 */
open class BillingManager(private val monetizationEnabled: () -> Boolean = { true }) {
    private val _isPro = MutableStateFlow(false)
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _packages = MutableStateFlow(ProPackageFallbacks.all())
    val packages: StateFlow<List<ProPackage>> = _packages.asStateFlow()

    private val _configured = MutableStateFlow(false)
    /** True once a store backend with a real API key is attached. */
    val isConfigured: StateFlow<Boolean> = _configured.asStateFlow()

    private var backend: BillingBackend? = null
    private var userId: String? = null
    private val identityLock = Mutex()

    fun attach(backend: BillingBackend) {
        this.backend = backend
        _configured.value = true
    }

    /** Pushes a customer update received from the store listener. */
    fun onCustomerUpdated(customer: BillingCustomer) {
        _isPro.value = customer.isPro
    }

    suspend fun refresh() {
        val b = backend ?: return
        attempt { refreshCustomer(b) }
        attempt {
            val live = b.packages()
                .distinctBy { it.kind }
                .sortedBy { it.kind.ordinal }
            _packages.value = live.ifEmpty { ProPackageFallbacks.all() }
        }
    }

    suspend fun purchase(packageId: String): PurchaseOutcome {
        val b = backend ?: return PurchaseOutcome.Unavailable
        return attempt(PurchaseOutcome.Error) {
            val pkg = _packages.value.firstOrNull { it.id == packageId }
            if (pkg == null || !pkg.purchasable) {
                // Reload live prices so the user confirms the real store price on the next tap.
                refresh()
                return@attempt PurchaseOutcome.Unavailable
            }
            when (val result = b.purchase(pkg.id)) {
                BackendPurchase.Cancelled -> PurchaseOutcome.Cancelled
                BackendPurchase.Unavailable -> PurchaseOutcome.Unavailable
                is BackendPurchase.Completed -> applyOutcome(result.customer)
            }
        }
    }

    suspend fun restorePurchases(): PurchaseOutcome {
        val b = backend ?: return PurchaseOutcome.Unavailable
        return attempt(PurchaseOutcome.Error) { applyOutcome(b.restore()) }
    }

    /** Aligns the store identity with the Firebase Auth uid; null returns to an anonymous user. */
    suspend fun syncUser(uid: String?) {
        userId = uid?.takeIf { it.isNotBlank() }
        val b = backend ?: return
        attempt { refreshCustomer(b) }
    }

    private suspend fun refreshCustomer(b: BillingBackend) = identityLock.withLock {
        val target = userId
        val current = b.identifiedUserId()
        val customer = when {
            target == current -> b.customer()
            target == null -> b.logOut()
            else -> b.logIn(target)
        }
        onCustomerUpdated(customer)
    }

    private fun applyOutcome(customer: BillingCustomer): PurchaseOutcome {
        onCustomerUpdated(customer)
        return if (customer.isPro) PurchaseOutcome.Success else PurchaseOutcome.NotEntitled
    }

    /**
     * Free-tier caps and Pro gates are live only when monetization is on **and**
     * a billing backend is configured. A blank RevenueCat key keeps the app
     * unrestricted so `main` can ship before the secret is plugged in.
     */
    fun isMonetizationActive(): Boolean = monetizationEnabled() && _configured.value

    /** Whether Pro features are available (always, when monetization is inactive). */
    fun hasProAccess(isPro: Boolean = _isPro.value): Boolean = !isMonetizationActive() || isPro

    fun canAddBottles(adding: Int, currentTotal: Int = Cellar.totalBottles()): Boolean =
        FreeTier.canAddBottles(currentTotal, adding, hasProAccess())

    fun wouldExceedCap(adding: Int, currentTotal: Int = Cellar.totalBottles()): Boolean =
        !canAddBottles(adding, currentTotal)

    private suspend fun attempt(block: suspend () -> Unit) = attempt(Unit, block)

    private suspend fun <T> attempt(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        fallback
    }
}
