package fr.geoking.vincent.data

/** Paywall plan kinds, mapped from the RevenueCat package type or the Play product ID. */
enum class ProPackageKind(val productId: String, val fallbackPrice: String) {
    MONTHLY("vincent_pro_monthly", "2,99 €"),
    ANNUAL("vincent_pro_annual", "19,99 €"),
    LIFETIME("vincent_pro_lifetime", "49,99 €"),
    ;

    companion object {
        /** Play subscription IDs may carry a base plan suffix (`product:basePlan`). */
        fun fromProductId(storeProductId: String): ProPackageKind? {
            val base = storeProductId.substringBefore(':')
            return entries.firstOrNull { it.productId == base }
        }
    }
}

/**
 * A purchasable Vincent Pro plan.
 * [id] is the RevenueCat package identifier. [price] is the localized store price;
 * fallback plans ([purchasable] = false) only display indicative prices.
 */
data class ProPackage(
    val id: String,
    val kind: ProPackageKind,
    val price: String,
    val storeProductId: String,
    val purchasable: Boolean = true,
)

object ProPackageFallbacks {
    fun forKind(kind: ProPackageKind) = ProPackage(
        id = "fallback_${kind.name.lowercase()}",
        kind = kind,
        price = kind.fallbackPrice,
        storeProductId = kind.productId,
        purchasable = false,
    )

    fun all(): List<ProPackage> = ProPackageKind.entries.map(::forKind)
}

/** RevenueCat entitlement identifier for Vincent Pro. */
const val PRO_ENTITLEMENT_ID = "pro"

sealed interface PurchaseOutcome {
    data object Success : PurchaseOutcome
    data object Cancelled : PurchaseOutcome
    data object Unavailable : PurchaseOutcome
    /** The operation completed but the `pro` entitlement is not active (pending payment, nothing to restore). */
    data object NotEntitled : PurchaseOutcome
    data object Error : PurchaseOutcome
}
