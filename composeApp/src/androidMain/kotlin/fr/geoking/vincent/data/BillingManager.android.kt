package fr.geoking.vincent.data

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Package as RcPackage
import com.revenuecat.purchases.PackageType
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
import fr.geoking.vincent.BuildConfig
import fr.geoking.vincent.debug.InternalLog
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val TAG = "VincentBilling"

actual object BillingManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var activityRef: WeakReference<Activity> = WeakReference(null)
    private var rcPackagesById: Map<String, RcPackage> = emptyMap()

    actual val isReady: Boolean
        get() = started &&
            Features.monetizationEnabled &&
            Features.revenueCatGoogleApiKey.isNotBlank() &&
            Purchases.isConfigured

    fun bindActivity(activity: Activity) {
        activityRef = WeakReference(activity)
        activity.application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (a === activity) activityRef = WeakReference(a)
            }
            override fun onActivityCreated(a: Activity, s: Bundle?) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) {
                if (a === activity) activityRef.clear()
            }
        })
    }

    actual fun start() {
        if (started) return
        started = true

        if (!Features.monetizationEnabled) {
            InternalLog.i(TAG, "Monetization disabled — free unlimited mode")
            ProEntitlementManager.setConfigured(false)
            ProEntitlementManager.setPro(false)
            ProEntitlementManager.setPackages(ProPackageFallbacks.all())
            return
        }

        val apiKey = Features.revenueCatGoogleApiKey.trim()
        if (apiKey.isBlank()) {
            InternalLog.i(TAG, "REVENUECAT_GOOGLE_API_KEY blank — free fallback (no SDK)")
            ProEntitlementManager.setConfigured(false)
            ProEntitlementManager.setPro(false)
            ProEntitlementManager.setPackages(ProPackageFallbacks.all())
            return
        }

        val activity = activityRef.get()
        val appContext = activity?.applicationContext
        if (appContext == null) {
            InternalLog.e(TAG, "No activity bound — cannot configure RevenueCat")
            ProEntitlementManager.setConfigured(false)
            return
        }

        try {
            Purchases.logLevel = if (BuildConfig.DEBUG) LogLevel.DEBUG else LogLevel.INFO
            if (!Purchases.isConfigured) {
                Purchases.configure(
                    PurchasesConfiguration.Builder(appContext, apiKey).build(),
                )
            }
            ProEntitlementManager.setConfigured(true)
            InternalLog.i(TAG, "RevenueCat configured")
            scope.launch { refreshQuietly() }
        } catch (t: Throwable) {
            InternalLog.e(TAG, "RevenueCat configure failed: ${t.message}")
            ProEntitlementManager.setConfigured(false)
            ProEntitlementManager.setPackages(ProPackageFallbacks.all())
        }
    }

    actual suspend fun refresh() {
        if (!isReady) {
            ProEntitlementManager.setPackages(ProPackageFallbacks.all())
            return
        }
        refreshQuietly()
    }

    private suspend fun refreshQuietly() {
        try {
            val info = Purchases.sharedInstance.awaitCustomerInfo()
            applyCustomerInfo(info)
            val offerings = Purchases.sharedInstance.awaitOfferings()
            val current = offerings.current
            val mapped = current?.availablePackages
                ?.mapNotNull { it.toProPackage() }
                ?.ifEmpty { null }
                ?: ProPackageFallbacks.all()
            rcPackagesById = current?.availablePackages
                ?.associateBy { it.identifier }
                .orEmpty()
            ProEntitlementManager.setPackages(mapped)
        } catch (t: Throwable) {
            InternalLog.e(TAG, "refresh failed: ${t.message}")
            ProEntitlementManager.setPackages(ProPackageFallbacks.all())
        }
    }

    actual suspend fun purchase(packageId: String): PurchaseOutcome {
        if (!isReady) return PurchaseOutcome.Unavailable
        val activity = activityRef.get() ?: return PurchaseOutcome.Error("Activité indisponible")
        val pkg = rcPackagesById[packageId]
            ?: Purchases.sharedInstance.awaitOfferings().current?.availablePackages
                ?.firstOrNull { it.identifier == packageId }
            ?: return PurchaseOutcome.Unavailable
        return try {
            val result = Purchases.sharedInstance.awaitPurchase(
                PurchaseParams.Builder(activity, pkg).build(),
            )
            applyCustomerInfo(result.customerInfo)
            PurchaseOutcome.Success
        } catch (e: PurchasesTransactionException) {
            when {
                e.userCancelled -> PurchaseOutcome.Cancelled
                e.error.code == PurchasesErrorCode.ProductAlreadyPurchasedError -> restorePurchases()
                else -> PurchaseOutcome.Error(e.message.ifBlank { e.error.message })
            }
        } catch (e: PurchasesException) {
            PurchaseOutcome.Error(e.message.ifBlank { e.error.message })
        } catch (t: Throwable) {
            PurchaseOutcome.Error(t.message ?: "Erreur d'achat")
        }
    }

    actual suspend fun restorePurchases(): PurchaseOutcome {
        if (!isReady) return PurchaseOutcome.Unavailable
        return try {
            val info = Purchases.sharedInstance.awaitRestore()
            applyCustomerInfo(info)
            if (info.entitlements[PRO_ENTITLEMENT_ID]?.isActive == true) {
                PurchaseOutcome.Success
            } else {
                PurchaseOutcome.Error("Aucun achat à restaurer")
            }
        } catch (e: PurchasesException) {
            PurchaseOutcome.Error(e.message.ifBlank { e.error.message })
        } catch (t: Throwable) {
            PurchaseOutcome.Error(t.message ?: "Restauration impossible")
        }
    }

    actual fun syncUser(uid: String?) {
        if (!isReady) return
        scope.launch {
            try {
                if (uid.isNullOrBlank()) {
                    Purchases.sharedInstance.awaitLogOut()
                } else {
                    Purchases.sharedInstance.awaitLogIn(uid)
                }
                refreshQuietly()
            } catch (t: Throwable) {
                InternalLog.e(TAG, "syncUser failed: ${t.message}")
            }
        }
    }

    private fun applyCustomerInfo(info: CustomerInfo) {
        val pro = info.entitlements[PRO_ENTITLEMENT_ID]?.isActive == true
        ProEntitlementManager.setPro(pro)
    }

    private fun RcPackage.toProPackage(): ProPackage? {
        val kind = when (packageType) {
            PackageType.MONTHLY -> ProPackageKind.MONTHLY
            PackageType.ANNUAL -> ProPackageKind.ANNUAL
            PackageType.LIFETIME -> ProPackageKind.LIFETIME
            else -> null
        } ?: return null
        val title = when (kind) {
            ProPackageKind.MONTHLY -> "Mensuel"
            ProPackageKind.ANNUAL -> "Annuel"
            ProPackageKind.LIFETIME -> "À vie"
        }
        val price = product.price.formatted
        val label = when (kind) {
            ProPackageKind.MONTHLY -> "$price/mois"
            ProPackageKind.ANNUAL -> "$price/an"
            ProPackageKind.LIFETIME -> "$price à vie"
        }
        return ProPackage(
            id = identifier,
            kind = kind,
            title = title,
            priceLabel = label,
            storeProductId = product.id,
        )
    }
}
