package fr.geoking.vincent.data

import fr.geoking.vincent.BuildConfig

actual object Features {
    actual val aiEnabled: Boolean get() = BuildConfig.AI_ENABLED
    actual val arEnabled: Boolean get() = BuildConfig.AR_ENABLED
    actual val originsMapEnabled: Boolean get() = BuildConfig.ORIGINS_MAP_ENABLED
    actual val referenceCatalogsEnabled: Boolean get() = BuildConfig.REFERENCE_CATALOGS_ENABLED
    actual val cloudSync: Boolean get() = BuildConfig.CLOUD_SYNC
    actual val monetizationEnabled: Boolean get() = BuildConfig.MONETIZATION_ENABLED
    actual val revenueCatGoogleApiKey: String get() = BuildConfig.REVENUECAT_GOOGLE_API_KEY
    actual val affiliateAmazonTag: String get() = BuildConfig.AFFILIATE_AMAZON_TAG
    actual val affiliateComparatorParams: String get() = BuildConfig.AFFILIATE_COMPARATOR_PARAMS
}
