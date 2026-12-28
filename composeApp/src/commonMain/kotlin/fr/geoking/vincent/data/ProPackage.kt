package fr.geoking.vincent.data

/** Paywall package kinds mapped from RevenueCat PackageType. */
enum class ProPackageKind {
    MONTHLY,
    ANNUAL,
    LIFETIME,
}

/**
 * Display model for a purchasable Vincent Pro package.
 * [id] is the RevenueCat package identifier (or a stable fallback id when offline).
 * [priceLabel] is a localized store price when available, else a FR fallback.
 */
data class ProPackage(
    val id: String,
    val kind: ProPackageKind,
    val title: String,
    val priceLabel: String,
    val storeProductId: String = "",
)

/** Fallback copy shown when offerings cannot be fetched / key not configured. */
object ProPackageFallbacks {
    val MONTHLY = ProPackage(
        id = "fallback_monthly",
        kind = ProPackageKind.MONTHLY,
        title = "Mensuel",
        priceLabel = "2,99 €/mois",
    )
    val ANNUAL = ProPackage(
        id = "fallback_annual",
        kind = ProPackageKind.ANNUAL,
        title = "Annuel",
        priceLabel = "19,99 €/an",
    )
    val LIFETIME = ProPackage(
        id = "fallback_lifetime",
        kind = ProPackageKind.LIFETIME,
        title = "À vie",
        priceLabel = "49,99 € à vie",
    )

    fun all(): List<ProPackage> = listOf(MONTHLY, ANNUAL, LIFETIME)
}

/** RevenueCat entitlement identifier for Vincent Pro. */
const val PRO_ENTITLEMENT_ID = "pro"

sealed class PurchaseOutcome {
    data object Success : PurchaseOutcome()
    data object Cancelled : PurchaseOutcome()
    data object Unavailable : PurchaseOutcome()
    data class Error(val message: String) : PurchaseOutcome()
}
