package fr.geoking.vincent.data

/**
 * Platform billing entry point (RevenueCat on Android).
 *
 * Call [start] once at app launch. When the API key is blank or monetization is
 * disabled, methods no-op and the app stays in free fallback without crashing.
 */
expect object BillingManager {
    /** True when monetization is on and RevenueCat was configured. */
    val isReady: Boolean

    /** Configure SDK (no-op when key blank / monetization off). Safe to call once. */
    fun start()

    /** Refresh customer info + offerings (no-op when not ready). */
    suspend fun refresh()

    /** Launch Play Billing for [packageId] (RevenueCat package id). */
    suspend fun purchase(packageId: String): PurchaseOutcome

    /** Restore previous purchases and refresh entitlement. */
    suspend fun restorePurchases(): PurchaseOutcome

    /** Sync RevenueCat app user id with Firebase Auth uid (null = anonymous / logOut). */
    fun syncUser(uid: String?)
}
