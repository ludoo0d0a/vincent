package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.FreeTier
import fr.geoking.vincent.data.ProEntitlementManager
import fr.geoking.vincent.data.ProPackage
import fr.geoking.vincent.data.ProPackageKind
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.PaywallReason
import fr.geoking.vincent.ui.purchaseMessage
import fr.geoking.vincent.ui.restoreMessage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

private const val TERMS_URL = "https://vincent.geoking.fr/terms.html"

@Composable
fun PaywallScreen(
    reason: PaywallReason = PaywallReason.UPGRADE,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val isPro by ProEntitlementManager.isPro.collectAsState()
    val packages by ProEntitlementManager.packages.collectAsState()
    var selectedKind by remember { mutableStateOf(ProPackageKind.ANNUAL) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<StringResource?>(null) }
    val close by rememberUpdatedState(onClose)

    LaunchedEffect(Unit) { ProEntitlementManager.refresh() }
    LaunchedEffect(isPro) { if (isPro) close() }

    val selected = packages.firstOrNull { it.kind == selectedKind } ?: packages.firstOrNull()
    val liveOffers = packages.any { it.purchasable }

    fun runBilling(block: suspend () -> StringResource?) {
        if (busy) return
        busy = true
        status = null
        scope.launch {
            try {
                status = block()
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(VincentColors.Bg).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.back), modifier = Modifier.size(18.dp), tint = VincentColors.Fg)
            }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(Res.string.paywall_title), fontSize = 20.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            if (reason == PaywallReason.BOTTLE_LIMIT) {
                Text(
                    stringResource(Res.string.paywall_limit_reached, FreeTier.BOTTLE_LIMIT),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = VincentColors.Fg,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp))
                        .background(VincentColors.AccentSoft).padding(12.dp),
                )
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(VincentColors.AccentDeep, VincentColors.Accent)))
                    .padding(20.dp),
            ) {
                Text(stringResource(Res.string.paywall_hero_title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.W800)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(Res.string.paywall_hero_subtitle), color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
            }

            Spacer(Modifier.height(12.dp))
            listOf(
                Res.string.paywall_benefit_unlimited,
                Res.string.paywall_benefit_valuation,
                Res.string.paywall_benefit_export,
                Res.string.paywall_benefit_support,
            ).forEach { benefit ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(VincentColors.AccentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Check, null, tint = VincentColors.Accent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(benefit), fontSize = 14.sp, fontWeight = FontWeight.W600, color = VincentColors.Fg)
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(stringResource(Res.string.paywall_choose_plan), fontSize = 13.sp, fontWeight = FontWeight.W800, color = VincentColors.Muted)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                packages.forEach { pkg ->
                    PackageRow(pkg, selected = pkg.kind == selected?.kind, enabled = !busy) { selectedKind = pkg.kind }
                }
            }
            if (!liveOffers) {
                Text(
                    stringResource(Res.string.paywall_prices_fallback_hint),
                    fontSize = 11.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            status?.let { msg ->
                Text(
                    stringResource(msg),
                    fontSize = 12.5.sp,
                    color = VincentColors.Accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }

            Button(
                onClick = {
                    val id = selected?.id ?: return@Button
                    runBilling { ProEntitlementManager.purchase(id).purchaseMessage() }
                },
                enabled = !busy && selected != null,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = VincentColors.Accent,
                    contentColor = Color.White,
                    disabledContainerColor = VincentColors.Surface2,
                    disabledContentColor = VincentColors.Faint,
                ),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = VincentColors.Accent, strokeWidth = 2.dp)
                } else {
                    Text(stringResource(Res.string.paywall_subscribe), fontWeight = FontWeight.W700)
                }
            }

            TextButton(
                onClick = { runBilling { ProEntitlementManager.restorePurchases().restoreMessage() } },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.settings_plan_restore), color = VincentColors.Fg, fontWeight = FontWeight.W600)
            }

            if (selected?.kind != ProPackageKind.LIFETIME) Text(
                stringResource(Res.string.paywall_renewal_notice),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = VincentColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Text(
                stringResource(Res.string.paywall_legal),
                fontSize = 11.5.sp,
                color = VincentColors.Accent,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp)
                    .clickable(role = Role.Button) { runCatching { uriHandler.openUri(TERMS_URL) } }
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun PackageRow(pkg: ProPackage, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val (title, price) = when (pkg.kind) {
        ProPackageKind.MONTHLY -> Res.string.paywall_plan_monthly to Res.string.paywall_price_monthly
        ProPackageKind.ANNUAL -> Res.string.paywall_plan_annual to Res.string.paywall_price_annual
        ProPackageKind.LIFETIME -> Res.string.paywall_plan_lifetime to Res.string.paywall_price_lifetime
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) VincentColors.AccentSoft else VincentColors.Surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VincentColors.Accent else VincentColors.Border, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
        Text(stringResource(price, pkg.price), fontSize = 14.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
    }
}
