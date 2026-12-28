package fr.geoking.vincent.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Common entitlement façade used by UI and free-tier gates.
 *
 * Platform [BillingManager] updates [isPro] / [packages] after RevenueCat
 * configure, purchase, restore, and auth sync. Unit tests call [setProForTests].
 */
object ProEntitlementManager {
    private val _isPro = MutableStateFlow(false)
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _packages = MutableStateFlow(ProPackageFallbacks.all())
    val packages: StateFlow<List<ProPackage>> = _packages.asStateFlow()

    private val _configured = MutableStateFlow(false)
    /** True when RevenueCat was configured with a non-blank API key. */
    val isConfigured: StateFlow<Boolean> = _configured.asStateFlow()

    fun setPro(value: Boolean) {
        _isPro.value = value
    }

    fun setPackages(value: List<ProPackage>) {
        _packages.value = value.ifEmpty { ProPackageFallbacks.all() }
    }

    fun setConfigured(value: Boolean) {
        _configured.value = value
    }

    /** Test helper — resets entitlement state between unit tests. */
    fun resetForTests(isPro: Boolean = false) {
        _isPro.value = isPro
        _packages.value = ProPackageFallbacks.all()
        _configured.value = false
    }

    fun setProForTests(value: Boolean) = setPro(value)

    fun canAddBottles(adding: Int, currentTotal: Int = Cellar.totalBottles()): Boolean {
        if (!Features.monetizationEnabled) return true
        return FreeTier.canAddBottles(currentTotal, adding, _isPro.value)
    }

    fun wouldExceedCap(adding: Int, currentTotal: Int = Cellar.totalBottles()): Boolean {
        if (!Features.monetizationEnabled) return false
        return FreeTier.wouldExceedCap(currentTotal, adding, _isPro.value)
    }
}
