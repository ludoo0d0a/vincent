package fr.geoking.vincent.data

import android.app.Activity
import com.google.firebase.auth.FirebaseAuth
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Package as RcPackage
import com.revenuecat.purchases.PackageType
import com.revenuecat.purchases.ProductType
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesErrorCode
import com.revenuecat.purchases.PurchasesException
import com.revenuecat.purchases.PurchasesTransactionException
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitLogIn
import com.revenuecat.purchases.awaitLogOut
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.revenuecat.purchases.models.Period
import fr.geoking.vincent.BuildConfig
import fr.geoking.vincent.debug.InternalLog
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val TAG = "VincentBilling"

private val billingScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
private var activityRef = WeakReference<Activity>(null)

/**
 * Binds the activity used for Play purchase flows and configures RevenueCat once
 * per process. Stays in free fallback mode when monetization is off or the key is blank.
 */
fun startBilling(activity: Activity) {
    activityRef = WeakReference(activity)
    if (!Features.monetizationEnabled || ProEntitlementManager.isConfigured.value) return

    val apiKey = Features.revenueCatGoogleApiKey.trim()
    if (apiKey.isBlank()) {
        InternalLog.i(TAG, "REVENUECAT_GOOGLE_API_KEY blank; running in free fallback mode")
        return
    }

    try {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        Purchases.logLevel = if (BuildConfig.DEBUG) LogLevel.DEBUG else LogLevel.WARN
        if (!Purchases.isConfigured) {
            Purchases.configure(
                PurchasesConfiguration.Builder(activity.applicationContext, apiKey)
                    .appUserID(uid)
                    .build(),
            )
        }
        Purchases.sharedInstance.updatedCustomerInfoListener = UpdatedCustomerInfoListener { info ->
            ProEntitlementManager.onCustomerUpdated(info.toBillingCustomer())
        }
    } catch (e: Exception) {
        InternalLog.e(TAG, "RevenueCat configure failed: ${e.message}")
        return
    }

    ProEntitlementManager.attach(RevenueCatBackend)
    billingScope.launch {
        // Read the session here so a later auth change is never overwritten by a stale uid.
        ProEntitlementManager.syncUser(FirebaseAuth.getInstance().currentUser?.uid)
        ProEntitlementManager.refresh()
    }
}

fun stopBilling(activity: Activity) {
    if (activityRef.get() === activity) activityRef.clear()
}

fun syncBillingUser(uid: String?) {
    billingScope.launch { ProEntitlementManager.syncUser(uid) }
}

private object RevenueCatBackend : BillingBackend {
    private var rcPackages: Map<String, RcPackage> = emptyMap()
    private val purchases get() = Purchases.sharedInstance

    private suspend fun <T> logged(op: String, block: suspend () -> T): T = try {
        block()
    } catch (e: PurchasesException) {
        InternalLog.e(TAG, "$op failed: ${e.message}")
        throw e
    }

    override suspend fun customer() = logged("customerInfo") {
        purchases.awaitCustomerInfo().toBillingCustomer()
    }

    override suspend fun packages(): List<ProPackage> = logged("offerings") {
        val available = purchases.awaitOfferings().current?.availablePackages.orEmpty()
        rcPackages = available.associateBy { it.identifier }
        available.mapNotNull { it.toProPackage() }
    }

    override suspend fun purchase(packageId: String): BackendPurchase {
        val activity = activityRef.get() ?: return BackendPurchase.Unavailable
        val pkg = rcPackages[packageId] ?: return BackendPurchase.Unavailable
        return try {
            val result = purchases.awaitPurchase(PurchaseParams.Builder(activity, pkg).build())
            BackendPurchase.Completed(result.customerInfo.toBillingCustomer())
        } catch (e: PurchasesTransactionException) {
            when {
                e.userCancelled -> BackendPurchase.Cancelled
                e.error.code == PurchasesErrorCode.PaymentPendingError ->
                    BackendPurchase.Completed(BillingCustomer(emptySet()))
                e.error.code == PurchasesErrorCode.ProductAlreadyPurchasedError ->
                    BackendPurchase.Completed(restore())
                else -> {
                    InternalLog.e(TAG, "purchase failed: ${e.message}")
                    throw e
                }
            }
        }
    }

    override suspend fun restore() = logged("restore") {
        purchases.awaitRestore().toBillingCustomer()
    }

    override fun identifiedUserId(): String? =
        if (purchases.isAnonymous) null else purchases.appUserID

    override suspend fun logIn(userId: String) = logged("logIn") {
        purchases.awaitLogIn(userId).customerInfo.toBillingCustomer()
    }

    override suspend fun logOut() = logged("logOut") {
        purchases.awaitLogOut().toBillingCustomer()
    }
}

private fun CustomerInfo.toBillingCustomer() = BillingCustomer(entitlements.active.keys.toSet())

private fun RcPackage.toProPackage(): ProPackage? {
    val kind = when (packageType) {
        PackageType.MONTHLY -> ProPackageKind.MONTHLY
        PackageType.ANNUAL -> ProPackageKind.ANNUAL
        PackageType.LIFETIME -> ProPackageKind.LIFETIME
        PackageType.CUSTOM, PackageType.UNKNOWN -> ProPackageKind.fromProductId(product.id) ?: kindFromProduct()
        else -> null
    } ?: return null
    return ProPackage(
        id = identifier,
        kind = kind,
        price = product.price.formatted,
        storeProductId = product.id,
    )
}

private fun RcPackage.kindFromProduct(): ProPackageKind? {
    if (product.type == ProductType.INAPP) return ProPackageKind.LIFETIME
    val period = product.period ?: return null
    return when {
        period.unit == Period.Unit.MONTH && period.value == 1 -> ProPackageKind.MONTHLY
        period.unit == Period.Unit.YEAR && period.value == 1 -> ProPackageKind.ANNUAL
        else -> null
    }
}
