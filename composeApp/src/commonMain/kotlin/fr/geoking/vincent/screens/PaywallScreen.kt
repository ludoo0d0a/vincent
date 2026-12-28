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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.BillingManager
import fr.geoking.vincent.data.ProEntitlementManager
import fr.geoking.vincent.data.ProPackage
import fr.geoking.vincent.data.ProPackageKind
import fr.geoking.vincent.data.PurchaseOutcome
import fr.geoking.vincent.theme.VincentColors
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

private const val TERMS_URL = "https://vincent.geoking.fr/terms.html"

@Composable
fun PaywallScreen(
    onBack: () -> Unit,
    onUnlocked: () -> Unit = onBack,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val isPro by ProEntitlementManager.isPro.collectAsState()
    val packages by ProEntitlementManager.packages.collectAsState()
    val configured by ProEntitlementManager.isConfigured.collectAsState()
    var selectedId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        BillingManager.refresh()
    }

    LaunchedEffect(packages) {
        if (selectedId == null || packages.none { it.id == selectedId }) {
            selectedId = packages.firstOrNull { it.kind == ProPackageKind.ANNUAL }?.id
                ?: packages.firstOrNull()?.id
        }
    }

    LaunchedEffect(isPro) {
        if (isPro) onUnlocked()
    }

    val benefits = listOf(
        stringResource(Res.string.paywall_benefit_unlimited),
        stringResource(Res.string.paywall_benefit_valuation),
        stringResource(Res.string.paywall_benefit_export),
        stringResource(Res.string.paywall_benefit_support),
    )
    val unavailableMsg = stringResource(Res.string.paywall_purchase_unavailable)
    val restoreOkMsg = stringResource(Res.string.paywall_restore_success)

    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.back),
                    modifier = Modifier.size(18.dp),
                    tint = VincentColors.Fg,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(Res.string.paywall_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.W800,
                color = VincentColors.Fg,
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(VincentColors.AccentDeep, VincentColors.Accent)))
                .padding(20.dp),
        ) {
            Column {
                Text(
                    stringResource(Res.string.paywall_hero_title),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.W800,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(Res.string.paywall_hero_subtitle),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            benefits.forEach { text ->
                Row(
                    Modifier.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(VincentColors.AccentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Check, null, tint = VincentColors.Accent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(text, fontSize = 14.sp, fontWeight = FontWeight.W600, color = VincentColors.Fg)
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(Res.string.paywall_choose_plan),
                fontSize = 13.sp,
                fontWeight = FontWeight.W800,
                color = VincentColors.Muted,
            )
            Spacer(Modifier.height(10.dp))

            packages.forEach { pkg ->
                PackageRow(
                    pkg = pkg,
                    selected = pkg.id == selectedId,
                    onClick = { selectedId = pkg.id },
                )
                Spacer(Modifier.height(8.dp))
            }

            if (!configured) {
                Text(
                    stringResource(Res.string.paywall_prices_fallback_hint),
                    fontSize = 11.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
            }

            statusMessage?.let { msg ->
                Text(
                    msg,
                    fontSize = 12.sp,
                    color = VincentColors.Accent,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }

            Button(
                onClick = {
                    val id = selectedId ?: return@Button
                    busy = true
                    statusMessage = null
                    scope.launch {
                        when (val outcome = BillingManager.purchase(id)) {
                            PurchaseOutcome.Success -> onUnlocked()
                            PurchaseOutcome.Cancelled -> Unit
                            PurchaseOutcome.Unavailable -> statusMessage = unavailableMsg
                            is PurchaseOutcome.Error -> statusMessage = outcome.message
                        }
                        busy = false
                    }
                },
                enabled = !busy && selectedId != null,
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
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(Res.string.paywall_subscribe), fontWeight = FontWeight.W700)
                }
            }

            TextButton(
                onClick = {
                    busy = true
                    statusMessage = null
                    scope.launch {
                        when (val outcome = BillingManager.restorePurchases()) {
                            PurchaseOutcome.Success -> {
                                statusMessage = restoreOkMsg
                                if (ProEntitlementManager.isPro.value) onUnlocked()
                            }
                            PurchaseOutcome.Cancelled -> Unit
                            PurchaseOutcome.Unavailable -> statusMessage = unavailableMsg
                            is PurchaseOutcome.Error -> statusMessage = outcome.message
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.paywall_restore), color = VincentColors.Fg, fontWeight = FontWeight.W600)
            }

            Text(
                stringResource(Res.string.paywall_legal),
                fontSize = 11.sp,
                color = VincentColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp)
                    .clickable { uriHandler.openUri(TERMS_URL) },
            )
        }
    }
}

@Composable
private fun PackageRow(pkg: ProPackage, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) VincentColors.AccentSoft else VincentColors.Surface)
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) VincentColors.Accent else VincentColors.Border,
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(pkg.title, fontSize = 15.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
            if (pkg.kind == ProPackageKind.ANNUAL) {
                Text(
                    stringResource(Res.string.paywall_best_value),
                    fontSize = 11.sp,
                    color = VincentColors.Accent,
                    fontWeight = FontWeight.W600,
                )
            }
        }
        Text(pkg.priceLabel, fontSize = 14.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
    }
}
