package fr.geoking.vincent.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.FeatureFlags
import fr.geoking.vincent.data.ProEntitlementManager
import fr.geoking.vincent.data.PurchaseOutcome
import fr.geoking.vincent.theme.VincentColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

enum class PaywallReason { UPGRADE, BOTTLE_LIMIT }

/** Opens the Vincent Pro paywall above the current screen. Provided by `App`. */
val LocalOpenPaywall = staticCompositionLocalOf<(PaywallReason) -> Unit> { {} }

/** True when the free-tier cap and Pro paywall/gates are live (flag on + billing configured). */
@Composable
fun isMonetizationActive(): Boolean {
    val configured by ProEntitlementManager.isConfigured.collectAsState()
    return FeatureFlags.MONETIZATION_ENABLED && configured
}

@Composable
fun hasProAccess(): Boolean {
    val isPro by ProEntitlementManager.isPro.collectAsState()
    val configured by ProEntitlementManager.isConfigured.collectAsState()
    // Read [configured] so Compose recomposes when billing attaches at runtime.
    return if (!FeatureFlags.MONETIZATION_ENABLED || !configured) true
    else ProEntitlementManager.hasProAccess(isPro)
}

/** Returns a gate that opens the paywall and yields false when adding bottles would exceed the free cap. */
@Composable
fun rememberBottleCapGate(): (adding: Int) -> Boolean {
    val openPaywall = LocalOpenPaywall.current
    return { adding ->
        val allowed = ProEntitlementManager.canAddBottles(adding)
        if (!allowed) openPaywall(PaywallReason.BOTTLE_LIMIT)
        allowed
    }
}

/** Discreet locked-feature card that leads Free users to the paywall. */
@Composable
fun ProCtaCard(title: String, description: String, modifier: Modifier = Modifier) {
    val openPaywall = LocalOpenPaywall.current
    VCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { openPaywall(PaywallReason.UPGRADE) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
                Text(description, fontSize = 11.5.sp, color = VincentColors.Muted, lineHeight = 15.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text(stringResource(Res.string.pro_cta_action), fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
        }
    }
}

fun PurchaseOutcome.purchaseMessage(): StringResource? = when (this) {
    PurchaseOutcome.Success, PurchaseOutcome.Cancelled -> null
    PurchaseOutcome.Unavailable -> Res.string.billing_unavailable
    PurchaseOutcome.NotEntitled -> Res.string.billing_pending
    PurchaseOutcome.Error -> Res.string.billing_error
}

fun PurchaseOutcome.restoreMessage(): StringResource? = when (this) {
    PurchaseOutcome.Success -> Res.string.settings_plan_restore_ok
    PurchaseOutcome.Cancelled -> null
    PurchaseOutcome.Unavailable -> Res.string.billing_unavailable
    PurchaseOutcome.NotEntitled -> Res.string.settings_plan_restore_none
    PurchaseOutcome.Error -> Res.string.billing_error
}
