package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.FeatureFlags
import fr.geoking.vincent.getCurrentYear
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*
import fr.geoking.vincent.ai.PriceSearchResult
import fr.geoking.vincent.ai.foodPairer
import fr.geoking.vincent.ai.priceSearcher
import fr.geoking.vincent.ai.rememberPhotoCapture
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.PriceCompareLink
import fr.geoking.vincent.data.PriceRetailer
import fr.geoking.vincent.data.PriceRetailerRole
import fr.geoking.vincent.data.Tastings
import fr.geoking.vincent.data.bottlePriceCompareLinks
import fr.geoking.vincent.data.bottleQuickBuyLinks
import fr.geoking.vincent.data.rememberLabelImageSaver
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.BottlePhotoKind
import fr.geoking.vincent.data.drinkWindow
import fr.geoking.vincent.data.agingStatus
import fr.geoking.vincent.data.effectiveDrinkFrom
import fr.geoking.vincent.data.effectiveDrinkNow
import fr.geoking.vincent.data.effectiveDrinkTo
import fr.geoking.vincent.data.effectivePeakFrom
import fr.geoking.vincent.data.effectivePeakTo
import fr.geoking.vincent.data.hasDrinkWindow
import fr.geoking.vincent.model.photo
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import fr.geoking.vincent.theme.MonoNumber
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.rememberBottleCapGate
import fr.geoking.vincent.ui.BottlePhotosRow
import fr.geoking.vincent.ui.BottleThumb
import fr.geoking.vincent.ui.AgingStatusChip
import fr.geoking.vincent.ui.ColorTag
import fr.geoking.vincent.ui.DrinkPeakBar
import fr.geoking.vincent.ui.DrinkWindowTimeline
import fr.geoking.vincent.ui.Stars
import fr.geoking.vincent.ui.VCard

@Composable
fun BottleDetailScreen(
    bottle: Bottle,
    onBack: () -> Unit,
    onEdit: (Bottle) -> Unit,
    onOpenTastings: (Bottle) -> Unit,
    onMove: (Bottle) -> Unit,
    onOpenOnMap: (Bottle) -> Unit = {},
) {
    val live = Cellar.bottle(bottle.id) ?: bottle
    val qty = live.quantity
    val fav = live.favorite
    val aiEnabled = FeatureFlags.AI_ENABLED
    val allowAdding = rememberBottleCapGate()
    val originsMapEnabled = FeatureFlags.ORIGINS_MAP_ENABLED
    val pairer = if (aiEnabled) foodPairer() else null
    val searcher = if (aiEnabled) priceSearcher() else null
    val scope = rememberCoroutineScope()
    val labelSaver = rememberLabelImageSaver()
    var pendingKind by remember { mutableStateOf<BottlePhotoKind?>(null) }
    val capture = rememberPhotoCapture { bytes ->
        val kind = pendingKind ?: return@rememberPhotoCapture
        scope.launch {
            val path = labelSaver.save(bytes, live.id, kind)
            Cellar.updatePhoto(live.id, kind, path)
            pendingKind = null
        }
    }
    var suggested by remember { mutableStateOf<List<String>>(emptyList()) }
    var pairingBusy by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PriceSearchResult>>(emptyList()) }

    val uriHandler = LocalUriHandler.current
    val compareLinks = remember(live.domain, live.vintage, live.appellation) { bottlePriceCompareLinks(live) }
    val quickBuyLinks = remember(live.domain, live.vintage, live.appellation) { bottleQuickBuyLinks(live) }
    val partnerLinks = remember(compareLinks) {
        compareLinks
            .filter { it.retailer.role == PriceRetailerRole.PARTNER }
            .sortedByDescending { it.retailer.priority }
    }
    val comparatorLinks = remember(compareLinks) {
        compareLinks
            .filter { it.retailer.role == PriceRetailerRole.COMPARATOR }
            .sortedByDescending { it.retailer.priority }
    }
    var showRestockSheet by remember { mutableStateOf(false) }
    var partnersExpanded by remember { mutableStateOf(false) }
    val needsRestock = qty <= 1 && quickBuyLinks.isNotEmpty()

    if (showRestockSheet && quickBuyLinks.isNotEmpty()) {
        QuickBuyPartnerSheet(
            links = quickBuyLinks,
            onOpen = { url ->
                showRestockSheet = false
                uriHandler.openUri(url)
            },
            onDismiss = { showRestockSheet = false },
        )
    }

    Column(Modifier.fillMaxSize().background(VincentColors.Bg).verticalScroll(rememberScrollState())) {
        // Top actions
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconChip(Icons.AutoMirrored.Filled.ArrowBack, onClick = onBack, contentDescription = stringResource(Res.string.back))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconChip(
                    Icons.Filled.Edit,
                    onClick = { onEdit(live) },
                    contentDescription = stringResource(Res.string.edit_bottle),
                )
                IconChip(
                    if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    onClick = { Cellar.toggleFavorite(live.id) },
                    tint = VincentColors.Accent,
                    bg = if (fav) VincentColors.AccentSoft else VincentColors.Surface2,
                    borderColor = VincentColors.Accent,
                )
            }
        }

        // Hero
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFF6EAEA), Color(0xFFEFD9DC))))
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BottleThumb(live, Modifier.size(width = 62.dp, height = 150.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                ColorTag(live.color, label = "${stringResource(live.color.label)} · ${stringResource(live.category.label)}")
                live.agingStatus(getCurrentYear())?.let { status ->
                    Spacer(Modifier.height(6.dp))
                    AgingStatusChip(
                        status = status,
                        estimated = live.drinkWindow()?.isEstimate == true,
                    )
                }
                Spacer(Modifier.height(7.dp))
                val title = listOfNotNull(live.domain.takeIf { it.isNotBlank() }, live.vintage.takeIf { it != "NM" }).joinToString(" ")
                Text(title.ifBlank { stringResource(Res.string.add_default_domain) }, fontSize = 20.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
                val sub = listOfNotNull(
                    live.cuvee.takeIf { it.isNotBlank() && it.trim() != live.domain.trim() },
                    live.appellation.takeIf { it.isNotBlank() && it.trim() != live.domain.trim() },
                    live.provenance.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(sub, fontSize = 12.sp, color = VincentColors.Muted, modifier = Modifier.padding(top = 4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 9.dp)) {
                    Stars(live.rating, onClick = { onOpenTastings(live) })
                }
                if (qty > 1 || live.price > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        if (qty > 1) {
                            HeroBadge(stringResource(Res.string.detail_qty), "×$qty")
                        }
                        if (live.price > 0) {
                            HeroBadge(stringResource(Res.string.detail_value), "${live.price * qty} €")
                        }
                    }
                }
            }
        }

        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val photos = BottlePhotoKind.entries.associateWith { live.photo(it) }
            val hasPhotos = photos.values.any { !it.isNullOrBlank() }
            var photosExpanded by remember(live.id) { mutableStateOf(hasPhotos) }
            LaunchedEffect(hasPhotos) {
                if (hasPhotos) photosExpanded = true
            }
            CollapsibleSection(
                title = stringResource(Res.string.detail_photos),
                expanded = photosExpanded,
                onToggle = { photosExpanded = !photosExpanded },
            ) {
                BottlePhotosRow(
                    photos = photos,
                    onCapture = { kind -> pendingKind = kind; capture() },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (live.grapes.isNotEmpty()) {
                Section(stringResource(Res.string.detail_grapes)) {
                    live.grapes.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 7.dp)) {
                            rowItems.forEach { Pairing(it) }
                        }
                    }
                }
            }

            Section(stringResource(Res.string.detail_source_purchase)) {
                VCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column {
                        if (live.cellarSpot.isNotBlank()) {
                            InfoRow(Icons.Filled.Place, stringResource(Res.string.detail_spot), live.cellarSpot, divider = true)
                        }
                        InfoRow(Icons.Filled.Place, stringResource(Res.string.detail_source_label), live.provenance, divider = true)
                        if (originsMapEnabled && (live.provenance.isNotBlank() || live.appellation.isNotBlank())) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOnMap(live) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Place, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(Res.string.detail_view_on_map),
                                    fontSize = 13.sp,
                                    color = VincentColors.Accent,
                                    fontWeight = FontWeight.W600,
                                )
                            }
                        }
                        if (live.alcoholLevel > 0.0) {
                            InfoRow(Icons.Filled.LocalBar, stringResource(Res.string.detail_alcohol_label), "${live.alcoholLevel}%", divider = true)
                        }
                        InfoRow(Icons.Filled.LocalBar, stringResource(Res.string.detail_sugar_label), stringResource(live.sugarLevel.label), divider = true)
                        InfoRow(Icons.Filled.Storefront, stringResource(Res.string.detail_merchant_label), live.merchant, divider = true)
                        InfoRow(Icons.Filled.CalendarMonth, stringResource(Res.string.detail_purchase_date_label), live.purchaseDate, divider = true)
                        InfoRow(Icons.Filled.LocalBar, stringResource(Res.string.detail_occasion_label), live.occasion, divider = false)
                    }
                }
            }

            Section(stringResource(Res.string.detail_compare_prices)) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(Res.string.detail_compare_desc),
                        fontSize = 11.sp,
                        color = VincentColors.Muted,
                        lineHeight = 15.sp,
                    )

                    if (needsRestock) {
                        RestockBanner(
                            quantity = qty,
                            onClick = { showRestockSheet = true },
                        )
                    }

                    if (partnerLinks.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.detail_partners_label),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.W700,
                            color = VincentColors.Muted,
                        )
                        val visiblePartners = if (partnersExpanded) {
                            partnerLinks
                        } else {
                            partnerLinks.take(PriceRetailer.PARTNER_PREVIEW_COUNT)
                        }
                        RetailerChipFlow(visiblePartners) { uriHandler.openUri(it) }
                        if (partnerLinks.size > PriceRetailer.PARTNER_PREVIEW_COUNT) {
                            Text(
                                if (partnersExpanded) {
                                    stringResource(Res.string.detail_partners_see_less)
                                } else {
                                    stringResource(Res.string.detail_partners_see_more)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.W700,
                                color = VincentColors.Accent,
                                modifier = Modifier
                                    .clickable { partnersExpanded = !partnersExpanded }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }

                    if ((aiEnabled && searcher != null) || comparatorLinks.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.detail_comparators_label),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.W700,
                            color = VincentColors.Muted,
                        )
                        RetailerChipFlow(
                            links = comparatorLinks,
                            leading = {
                                if (aiEnabled && searcher != null) {
                                    OutlinedButton(
                                        onClick = {
                                            searchResults = emptyList()
                                            scope.launch {
                                                searcher.search(live)
                                                    .onStart { searching = true }
                                                    .onCompletion { searching = false }
                                                    .collect { res ->
                                                        searchResults = searchResults + res
                                                    }
                                            }
                                        },
                                        modifier = Modifier.height(34.dp),
                                        enabled = !searching,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = VincentColors.Accent),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    ) {
                                        if (searching) {
                                            androidx.compose.material3.CircularProgressIndicator(
                                                Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = VincentColors.Accent,
                                            )
                                        } else {
                                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(Res.string.detail_price_auto), fontSize = 11.sp, fontWeight = FontWeight.W700)
                                    }
                                }
                            },
                            onOpen = { uriHandler.openUri(it) },
                        )
                    }

                    if (aiEnabled && (searching || searchResults.isNotEmpty())) {
                        VCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                if (searching) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = VincentColors.Muted)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(Res.string.detail_price_searching), fontSize = 11.sp, color = VincentColors.Muted)
                                    }
                                }
                                searchResults.forEach { res ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(res.label, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
                                            if (res.isFound) {
                                                Text(res.url, fontSize = 10.sp, color = VincentColors.Muted, maxLines = 1)
                                            } else {
                                                Text(stringResource(Res.string.detail_price_not_found), fontSize = 10.sp, color = VincentColors.Muted)
                                            }
                                        }
                                        if (res.isFound) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("${res.price} €", fontSize = 13.sp, fontWeight = FontWeight.W800, color = VincentColors.Accent)
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    stringResource(Res.string.detail_price_update),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.W700,
                                                    color = VincentColors.Accent,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(VincentColors.AccentSoft)
                                                        .clickable { Cellar.updateBottle(live.copy(price = res.price)) }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (res != searchResults.last() || searching) {
                                        Box(Modifier.fillMaxWidth().height(1.dp).background(VincentColors.Border).padding(vertical = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val bottleTastings = remember(live.id, Tastings.all.toList()) {
                Tastings.all.filter { it.bottleId == live.id }
            }
            Section(stringResource(Res.string.detail_tasting)) {
                VCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clickable { onOpenTastings(live) },
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.LocalBar, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.detail_tasting_open), fontSize = 12.5.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
                            Text(
                                if (bottleTastings.isEmpty()) stringResource(Res.string.detail_tasting_empty)
                                else pluralStringResource(Res.plurals.tastings_subtitle, bottleTastings.size, bottleTastings.size),
                                fontSize = 11.sp, color = VincentColors.Muted,
                            )
                        }
                        if (live.rating > 0) Stars(live.rating)
                        Spacer(Modifier.width(8.dp))
                        Text("›", fontSize = 18.sp, color = VincentColors.Muted)
                    }
                }
            }

            if (live.description.isNotBlank()) {
                Section(stringResource(Res.string.detail_description)) {
                    Text(live.description, fontSize = 12.5.sp, color = VincentColors.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }

            live.flavorProfile?.let { fp ->
                Section(stringResource(Res.string.detail_flavor_profile)) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlavorBar(stringResource(Res.string.detail_fp_sweetness), fp.sweetness)
                        FlavorBar(stringResource(Res.string.detail_fp_acidity), fp.acidity)
                        FlavorBar(stringResource(Res.string.detail_fp_tannins), fp.tannins)
                        FlavorBar(stringResource(Res.string.detail_fp_alcohol), fp.alcohol)
                        FlavorBar(stringResource(Res.string.detail_fp_body), fp.body)
                        FlavorBar(stringResource(Res.string.detail_fp_finish), fp.finish)
                    }
                }
            }

            Section(stringResource(Res.string.detail_pairings_title)) {
                if (live.pairingNotes.isNotBlank()) {
                    Text(live.pairingNotes, fontSize = 12.sp, color = VincentColors.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
                val offlineSuggestions = remember(live.id, live.color, live.category, live.grapes, live.appellation, live.sugarLevel, live.pairings) {
                    fr.geoking.vincent.data.FoodPairingEngine.suggestPairings(live)
                }
                // Manual pairings first, then offline engine, then optional AI — case-insensitive dedupe.
                val all = (live.pairings + offlineSuggestions + suggested)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                if (all.isNotEmpty()) {
                    if (live.pairings.isEmpty() && offlineSuggestions.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.detail_pairings_auto),
                            fontSize = 10.5.sp,
                            color = VincentColors.Muted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    all.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 7.dp)) {
                            rowItems.forEach { Pairing(it) }
                        }
                    }
                }
                if (aiEnabled && pairer != null) {
                    OutlinedButton(
                        onClick = {
                            pairingBusy = true
                            scope.launch {
                                val res = pairer.pairings(live)
                                if (res.isNotEmpty()) suggested = res
                                pairingBusy = false
                            }
                        },
                        enabled = !pairingBusy,
                        modifier = Modifier.fillMaxWidth().padding(top = 9.dp).height(40.dp),
                        shape = RoundedCornerShape(11.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(if (pairingBusy) stringResource(Res.string.detail_analyzing) else stringResource(Res.string.detail_suggest_ai), fontSize = 12.5.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
                    }
                }
            }

            if (live.hasDrinkWindow() || live.maturity.isNotBlank()) {
                val year = getCurrentYear()
                val window = live.drinkWindow()
                val drinkFrom = live.effectiveDrinkFrom()
                val drinkTo = live.effectiveDrinkTo()
                val peakFrom = live.effectivePeakFrom()
                val peakTo = live.effectivePeakTo()
                val drinkNow = live.effectiveDrinkNow(year)
                val status = live.agingStatus(year)
                Section(stringResource(Res.string.detail_drink_peak)) {
                    if (status != null) {
                        AgingStatusChip(
                            status = status,
                            estimated = window?.isEstimate == true,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (live.hasDrinkWindow()) {
                        DrinkPeakBar(
                            from = drinkFrom,
                            to = drinkTo,
                            now = drinkNow,
                            peakFrom = peakFrom,
                            peakTo = peakTo,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        DrinkWindowTimeline(
                            from = drinkFrom,
                            peakFrom = peakFrom,
                            peakTo = peakTo,
                            to = drinkTo,
                            currentYear = year,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Text(live.tastingNotes.ifBlank { stringResource(Res.string.detail_no_notes) }, fontSize = 12.sp, color = VincentColors.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                    if (live.maturity.isNotBlank()) {
                        Text(live.maturity, fontSize = 12.sp, color = VincentColors.Muted, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedButton(onClick = { Cellar.adjustQuantity(live.id, -1) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.detail_serve_minus)) }
                Button(
                    onClick = { if (allowAdding(1)) Cellar.adjustQuantity(live.id, +1) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = VincentColors.Accent, contentColor = Color.White),
                ) { Text(stringResource(Res.string.detail_add_plus)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RestockBanner(quantity: Int, onClick: () -> Unit) {
    val hint = if (quantity <= 0) {
        stringResource(Res.string.detail_restock_hint_empty)
    } else {
        stringResource(Res.string.detail_restock_hint_last)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VincentColors.AccentSoft)
            .border(1.dp, VincentColors.Accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.ShoppingCart,
                contentDescription = null,
                tint = VincentColors.Accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(Res.string.detail_restock_cta),
                fontSize = 13.sp,
                fontWeight = FontWeight.W800,
                color = VincentColors.AccentDeep,
                modifier = Modifier.weight(1f),
            )
            Text("›", fontSize = 18.sp, color = VincentColors.Accent)
        }
        Text(hint, fontSize = 11.sp, color = VincentColors.Muted, lineHeight = 15.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RetailerChipFlow(
    links: List<PriceCompareLink>,
    leading: @Composable () -> Unit = {},
    onOpen: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leading()
        links.forEach { link -> RetailerChip(link) { onOpen(link.url) } }
    }
}

@Composable
private fun RetailerChip(link: PriceCompareLink, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        // Wrap labels fully — no ellipsis at ~360dp phone width.
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = VincentColors.Accent),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    link.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Accent,
                    softWrap = true,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = VincentColors.Accent,
                    modifier = Modifier.size(12.dp),
                )
            }
            if (link.affiliated) {
                Text(
                    stringResource(Res.string.detail_affiliate_disclosure),
                    fontSize = 9.sp,
                    color = VincentColors.Muted,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickBuyPartnerSheet(
    links: List<PriceCompareLink>,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expanded by remember { mutableStateOf(false) }
    val previewCount = PriceRetailer.PARTNER_PREVIEW_COUNT
    val visible = if (expanded) links else links.take(previewCount)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VincentColors.Surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = VincentColors.Border) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(Res.string.detail_restock_sheet_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.W800,
                color = VincentColors.Fg,
            )
            Spacer(Modifier.height(8.dp))
            visible.forEach { link ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpen(link.url) }
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = VincentColors.Accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            link.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W700,
                            color = VincentColors.Fg,
                            softWrap = true,
                        )
                        if (link.affiliated) {
                            Text(
                                stringResource(Res.string.detail_affiliate_disclosure),
                                fontSize = 10.sp,
                                color = VincentColors.Muted,
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = VincentColors.Muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(VincentColors.Border))
            }
            if (links.size > previewCount) {
                Text(
                    if (expanded) {
                        stringResource(Res.string.detail_partners_see_less)
                    } else {
                        stringResource(Res.string.detail_partners_see_more)
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Accent,
                    modifier = Modifier
                        .clickable { expanded = !expanded }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun HeroBadge(label: String, value: String) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label.uppercase(), fontSize = 9.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun IconChip(
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color = VincentColors.Fg,
    bg: Color = VincentColors.Surface2,
    borderColor: Color = VincentColors.Border,
    contentDescription: String? = null,
) {
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
        content()
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
            Text(if (expanded) "▾" else "▸", fontSize = 12.sp, color = VincentColors.Muted)
        }
        if (expanded) content()
    }
}

/** A 0–10 aroma/structure axis rendered as a labelled progress bar. */
@Composable
private fun FlavorBar(label: String, value: Int) {
    val v = value.coerceIn(0, 10)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = VincentColors.Muted, modifier = Modifier.width(78.dp))
        Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(VincentColors.Border)) {
            Box(Modifier.fillMaxWidth(v / 10f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(VincentColors.Accent))
        }
        Spacer(Modifier.width(8.dp))
        Text("$v", style = MonoNumber, fontSize = 10.sp, color = VincentColors.Muted)
    }
}

@Composable
private fun Pairing(label: String) {
    Row(
        Modifier.clip(RoundedCornerShape(9.dp)).background(VincentColors.Surface).border(1.dp, VincentColors.Border, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.LocalBar, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.W600, color = VincentColors.Fg)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, divider: Boolean) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = VincentColors.Muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(7.dp))
                Text(label, fontSize = 12.sp, color = VincentColors.Muted, fontWeight = FontWeight.W500)
            }
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
        }
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(VincentColors.Border))
    }
}
