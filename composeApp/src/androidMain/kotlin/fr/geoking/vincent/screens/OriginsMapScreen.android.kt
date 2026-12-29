package fr.geoking.vincent.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.geoking.vincent.data.Appellations
import fr.geoking.vincent.data.CellarOrigins
import fr.geoking.vincent.data.OriginAggregate
import fr.geoking.vincent.data.OriginGeocoder
import fr.geoking.vincent.data.OriginKind
import fr.geoking.vincent.data.isMapPackInstalled
import fr.geoking.vincent.data.loadBundledMacroRegionsGeoJson
import fr.geoking.vincent.data.loadBundledOriginCentroids
import fr.geoking.vincent.data.readAppellationGeoJson
import fr.geoking.vincent.model.Appellation
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.DataScreenHeader
import fr.geoking.vincent.ui.RecentRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun OriginsMapScreen(
    onBack: () -> Unit,
    initialTab: OriginsMapTab,
    highlightOriginKey: String?,
    onOpenBottle: (Bottle) -> Unit,
    onOpenMapPackSettings: () -> Unit,
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(initialTab) }
    var assetsReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        loadBundledOriginCentroids()
        assetsReady = true
    }

    Column(Modifier.fillMaxSize().background(VincentColors.Bg)) {
        DataScreenHeader(
            title = stringResource(Res.string.origins_map_title),
            subtitle = when (tab) {
                OriginsMapTab.Cellar -> stringResource(
                    Res.string.origins_map_cellar_subtitle,
                    CellarOrigins.distinctOriginCount(),
                )
                OriginsMapTab.Reference -> stringResource(
                    Res.string.origins_map_subtitle,
                    Appellations.all.size,
                )
            },
            onBack = onBack,
        )

        TabRow(selectedTabIndex = tab.ordinal, containerColor = VincentColors.Surface) {
            Tab(
                selected = tab == OriginsMapTab.Cellar,
                onClick = { tab = OriginsMapTab.Cellar },
                text = { Text(stringResource(Res.string.origins_map_tab_cellar)) },
            )
            Tab(
                selected = tab == OriginsMapTab.Reference,
                onClick = { tab = OriginsMapTab.Reference },
                text = { Text(stringResource(Res.string.origins_map_tab_reference)) },
            )
        }

        if (!assetsReady) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.origins_map_loading), color = VincentColors.Muted, fontSize = 13.sp)
            }
            return@Column
        }

        when (tab) {
            OriginsMapTab.Cellar -> CellarOriginsTab(
                context = context,
                highlightOriginKey = highlightOriginKey,
                onOpenBottle = onOpenBottle,
                onOpenMapPackSettings = onOpenMapPackSettings,
            )
            OriginsMapTab.Reference -> ReferenceOriginsTab(
                context = context,
                onOpenMapPackSettings = onOpenMapPackSettings,
            )
        }
    }
}

private data class ChoroplethOverlay(
    val agg: OriginAggregate,
    val points: List<GeoPoint>,
)

private data class PinOverlay(
    val agg: OriginAggregate,
    val point: GeoPoint,
)

/** Geometry shown on the reference map (detailed polygon, macro fallback, or pin). */
private sealed class ReferenceGeometry {
    data class Polygon(val points: List<GeoPoint>, val approximate: Boolean) : ReferenceGeometry()
    data class Pin(val point: GeoPoint, val approximate: Boolean) : ReferenceGeometry()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CellarOriginsTab(
    context: Context,
    highlightOriginKey: String?,
    onOpenBottle: (Bottle) -> Unit,
    onOpenMapPackSettings: () -> Unit,
) {
    var colorFilter by remember { mutableStateOf<WineColor?>(null) }
    var selectedOriginKey by remember { mutableStateOf(highlightOriginKey) }
    var sheetAggregate by remember { mutableStateOf<OriginAggregate?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mapPackReady = isMapPackInstalled(context)
    val bottleCount = fr.geoking.vincent.data.Cellar.bottles.size
    val aggregates = remember(bottleCount, colorFilter) { CellarOrigins.aggregate(colorFilter) }
    var macroGeoJson by remember { mutableStateOf<String?>(null) }
    var choropleths by remember { mutableStateOf<List<ChoroplethOverlay>>(emptyList()) }
    var pins by remember { mutableStateOf<List<PinOverlay>>(emptyList()) }

    LaunchedEffect(Unit) {
        macroGeoJson = loadBundledMacroRegionsGeoJson()
    }

    LaunchedEffect(aggregates, macroGeoJson, mapPackReady) {
        choropleths = aggregates
            .filter { it.origin.kind == OriginKind.Appellation || it.origin.kind == OriginKind.MacroRegion }
            .mapNotNull { agg ->
                val points = loadChoroplethPoints(context, agg, macroGeoJson, mapPackReady)
                if (points.isEmpty()) null else ChoroplethOverlay(agg, points)
            }
        pins = aggregates
            .filter { it.origin.kind == OriginKind.Country || it.origin.kind == OriginKind.Unmapped }
            .mapNotNull { agg ->
                val latLon = agg.origin.latLon ?: return@mapNotNull null
                PinOverlay(agg, GeoPoint(latLon.first, latLon.second))
            }
    }

    LaunchedEffect(highlightOriginKey) {
        if (highlightOriginKey != null) selectedOriginKey = highlightOriginKey
    }

    val unmapped = remember(aggregates) {
        aggregates.filter { it.origin.kind == OriginKind.Unmapped && it.origin.latLon == null }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(VincentColors.Bg)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            if (!mapPackReady) {
                MapPackHintBanner(onOpenSettings = onOpenMapPackSettings)
                Spacer(Modifier.height(8.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ColorFilterChip(
                    label = stringResource(Res.string.origins_map_filter_all),
                    selected = colorFilter == null,
                    onClick = { colorFilter = null },
                )
                WineColor.entries.forEach { color ->
                    ColorFilterChip(
                        label = stringResource(color.label),
                        selected = colorFilter == color,
                        onClick = { colorFilter = if (colorFilter == color) null else color },
                    )
                }
            }
        }

        OsmMapView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp)),
            update = { map ->
                map.overlays.clear()
                val maxCount = aggregates.maxOfOrNull { it.bottleCount }?.coerceAtLeast(1) ?: 1
                val allPoints = mutableListOf<GeoPoint>()

                choropleths.forEach { overlay ->
                    val agg = overlay.agg
                    val points = overlay.points
                    allPoints.addAll(points)
                    val alpha = (0x33 + (agg.bottleCount.toFloat() / maxCount * 0x99).toInt()).coerceIn(0x33, 0xCC)
                    val polygon = Polygon(map).apply {
                        this.points = points
                        fillPaint.color = (alpha shl 24) or 0xA04040
                        outlinePaint.color = if (agg.origin.key == selectedOriginKey) 0xFF6B1515.toInt() else 0xFFA04040.toInt()
                        outlinePaint.strokeWidth = if (agg.origin.key == selectedOriginKey) 5f else 2f
                        title = "${agg.origin.label} (${agg.bottleCount})"
                        setOnClickListener { _, _, _ ->
                            selectedOriginKey = agg.origin.key
                            sheetAggregate = agg
                            true
                        }
                    }
                    map.overlays.add(polygon)
                }

                pins.forEach { overlay ->
                    val agg = overlay.agg
                    val point = overlay.point
                    allPoints.add(point)
                    val marker = Marker(map).apply {
                        position = point
                        title = "${agg.origin.label} (${agg.bottleCount})"
                        icon = countMarkerDrawable(context, agg.bottleCount, agg.origin.key == selectedOriginKey)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setOnMarkerClickListener { _, _ ->
                            selectedOriginKey = agg.origin.key
                            sheetAggregate = agg
                            true
                        }
                    }
                    map.overlays.add(marker)
                }

                when {
                    selectedOriginKey != null -> {
                        val highlight = choropleths.firstOrNull { it.agg.origin.key == selectedOriginKey }
                            ?: pins.firstOrNull { it.agg.origin.key == selectedOriginKey }
                        when (highlight) {
                            is ChoroplethOverlay -> zoomToPoints(map, highlight.points, 80)
                            is PinOverlay -> map.controller.animateTo(highlight.point, 6.0, 400L)
                            null -> Unit
                        }
                    }
                    allPoints.isNotEmpty() -> zoomToPoints(map, allPoints, 64)
                }

                map.invalidate()
            },
        )

        if (unmapped.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VincentColors.Surface)
                    .border(1.dp, VincentColors.Border)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 132.dp),
            ) {
                Text(
                    stringResource(Res.string.origins_map_unmapped),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                LazyColumn {
                    items(unmapped, key = { it.origin.key }) { agg ->
                        Text(
                            "${agg.origin.label} (${agg.bottleCount})",
                            fontSize = 12.sp,
                            color = VincentColors.Fg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sheetAggregate = agg }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    sheetAggregate?.let { agg ->
        ModalBottomSheet(onDismissRequest = { sheetAggregate = null }, sheetState = sheetState) {
            OriginDetailSheet(
                aggregate = agg,
                onOpenBottle = { bottle ->
                    sheetAggregate = null
                    onOpenBottle(bottle)
                },
            )
        }
    }
}

@Composable
private fun OriginDetailSheet(
    aggregate: OriginAggregate,
    onOpenBottle: (Bottle) -> Unit,
) {
    val domains = aggregate.domains
    val provenances = aggregate.provenances
    val groups = remember(aggregate) { aggregate.bottlesByDomain() }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            aggregate.origin.label,
            fontSize = 18.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Fg,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(
                Res.string.origins_map_sheet_summary,
                aggregate.bottleCount,
                aggregate.domainCount,
            ),
            fontSize = 13.sp,
            color = VincentColors.Muted,
        )
        if (provenances.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    Res.string.origins_map_sheet_provenances,
                    provenances.take(4).joinToString(" · ") +
                        if (provenances.size > 4) " (+${provenances.size - 4})" else "",
                ),
                fontSize = 12.sp,
                color = VincentColors.Fg,
                lineHeight = 16.sp,
            )
        }
        if (domains.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    Res.string.origins_map_sheet_domains,
                    domains.take(6).joinToString(" · ") +
                        if (domains.size > 6) " (+${domains.size - 6})" else "",
                ),
                fontSize = 12.sp,
                color = VincentColors.Muted,
                lineHeight = 16.sp,
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(Res.string.origins_map_bottles_title, aggregate.bottleCount),
            fontSize = 14.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Fg,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        groups.forEach { (domain, bottles) ->
            if (groups.size > 1) {
                Text(
                    domain,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.AccentDeep,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            bottles.forEach { bottle ->
                RecentRow(bottle, onOpenBottle = { onOpenBottle(bottle) })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ReferenceOriginsTab(
    context: Context,
    onOpenMapPackSettings: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Appellation?>(null) }
    val filtered = remember(query, Appellations.all.size) {
        Appellations.search(query, limit = 200)
    }
    var geometry by remember { mutableStateOf<ReferenceGeometry?>(null) }
    var macroGeoJson by remember { mutableStateOf<String?>(null) }
    val mapPackReady = isMapPackInstalled(context)

    LaunchedEffect(Unit) {
        macroGeoJson = loadBundledMacroRegionsGeoJson()
    }

    LaunchedEffect(selected, mapPackReady, macroGeoJson) {
        geometry = null
        val app = selected ?: return@LaunchedEffect
        geometry = resolveReferenceGeometry(context, app, mapPackReady, macroGeoJson)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            placeholder = { Text(stringResource(Res.string.origins_map_search)) },
            singleLine = true,
        )

        if (!mapPackReady) {
            Spacer(Modifier.height(8.dp))
            MapPackHintBanner(onOpenSettings = onOpenMapPackSettings)
        }

        selected?.let { app ->
            Spacer(Modifier.height(8.dp))
            Text(
                buildString {
                    append(app.name)
                    if (app.sign.isNotBlank()) append(" · ${app.sign}")
                    if (app.department.isNotBlank()) append(" · ${app.department}")
                },
                fontSize = 13.sp,
                color = VincentColors.Fg,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            val approx = when (val g = geometry) {
                is ReferenceGeometry.Polygon -> g.approximate
                is ReferenceGeometry.Pin -> g.approximate
                null -> false
            }
            if (approx) {
                Text(
                    stringResource(Res.string.origins_map_approx_location),
                    fontSize = 11.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        ReferenceMapPanel(
            context = context,
            geometry = geometry,
            hasSelection = selected != null,
            macroGeoJson = macroGeoJson,
        )

        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(filtered, key = { it.id }) { app ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { selected = app }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                ) {
                    Text(app.name, fontSize = 14.sp, color = VincentColors.Fg)
                    val meta = listOf(app.sign, app.category, app.department)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(meta, fontSize = 11.sp, color = VincentColors.Muted)
                    }
                }
            }
        }

        Text(
            stringResource(Res.string.appellations_attribution),
            fontSize = 10.sp,
            color = VincentColors.Muted,
            modifier = Modifier
                .fillMaxWidth()
                .background(VincentColors.Bg)
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun MapPackHintBanner(onOpenSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(VincentColors.AccentSoft)
            .padding(12.dp),
    ) {
        Text(
            stringResource(Res.string.origins_map_pack_hint),
            fontSize = 12.sp,
            color = VincentColors.AccentDeep,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.origins_map_open_settings),
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Accent,
            modifier = Modifier
                .clickable(onClick = onOpenSettings)
                .padding(vertical = 2.dp),
        )
    }
}

@Composable
private fun ReferenceMapPanel(
    context: Context,
    geometry: ReferenceGeometry?,
    hasSelection: Boolean,
    macroGeoJson: String?,
) {
    val panelModifier = Modifier
        .fillMaxWidth()
        .height(220.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(VincentColors.Surface2)

    // Always host a live map so browsing works without the optional pack.
    // Overlays show selection geometry / overview macros when available.
    Box(panelModifier) {
        OsmMapView(
            modifier = Modifier.fillMaxSize(),
            update = { map ->
                map.overlays.clear()
                when (val geo = geometry) {
                    is ReferenceGeometry.Polygon -> {
                        val polygon = Polygon(map).apply {
                            points = geo.points
                            fillPaint.color = if (geo.approximate) 0x22808080 else 0x33A04040
                            outlinePaint.color = if (geo.approximate) 0xFF808080.toInt() else 0xFFA04040.toInt()
                            outlinePaint.strokeWidth = 3f
                        }
                        map.overlays.add(polygon)
                        zoomToPoints(map, geo.points, 48)
                    }
                    is ReferenceGeometry.Pin -> {
                        val marker = Marker(map).apply {
                            position = geo.point
                            title = selectedTitlePlaceholder
                            icon = countMarkerDrawable(context, 1, highlighted = true)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        }
                        map.overlays.add(marker)
                        map.controller.animateTo(geo.point, if (geo.approximate) 6.5 else 8.0, 400L)
                    }
                    null -> {
                        // Overview: draw bundled macro regions when nothing is selected,
                        // or when selection has no geometry yet / failed to resolve.
                        val overviewJson = macroGeoJson
                        if (!hasSelection && overviewJson != null) {
                            GeoJsonParser.parseFeatures(overviewJson).forEach { feature ->
                                if (feature.points.isEmpty()) return@forEach
                                map.overlays.add(
                                    Polygon(map).apply {
                                        points = feature.points
                                        fillPaint.color = 0x18808080
                                        outlinePaint.color = 0xFFB0B0B0.toInt()
                                        outlinePaint.strokeWidth = 1.5f
                                        title = feature.label
                                    },
                                )
                            }
                        }
                        map.controller.setZoom(5.5)
                        map.controller.setCenter(GeoPoint(46.6, 2.2))
                    }
                }
                map.invalidate()
            },
        )

        if (hasSelection && geometry == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(VincentColors.Surface2.copy(alpha = 0.55f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.origins_map_no_geometry),
                    fontSize = 12.sp,
                    color = VincentColors.Muted,
                    lineHeight = 16.sp,
                )
            }
        } else if (!hasSelection) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(VincentColors.Surface.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    stringResource(Res.string.origins_map_select_appellation),
                    fontSize = 11.sp,
                    color = VincentColors.Muted,
                )
            }
        }
    }
}

/** Unused title placeholder — Marker requires a title field. */
private const val selectedTitlePlaceholder = ""

/**
 * Compose-friendly osmdroid [MapView] that wires lifecycle [MapView.onResume] /
 * [MapView.onPause] and detaches cleanly to avoid tile provider leaks.
 */
@Composable
private fun OsmMapView(
    modifier: Modifier = Modifier,
    update: (MapView) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        val map = mapView
        if (map == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> map.onResume()
                    Lifecycle.Event.ON_PAUSE -> map.onPause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                map.onResume()
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                map.onPause()
                map.onDetach()
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            Configuration.getInstance().userAgentValue = ctx.packageName
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(5.5)
                controller.setCenter(GeoPoint(46.6, 2.2))
                mapView = this
            }
        },
        update = update,
        onRelease = { map ->
            if (mapView === map) mapView = null
            map.onPause()
            map.onDetach()
        },
    )
}

@Composable
private fun ColorFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) VincentColors.AccentSoft else VincentColors.Surface2
    val fg = if (selected) VincentColors.Accent else VincentColors.Muted
    Text(
        label,
        fontSize = 12.sp,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private fun zoomToPoints(map: MapView, points: List<GeoPoint>, paddingPx: Int) {
    if (points.isEmpty()) return
    val lats = points.map { it.latitude }
    val lons = points.map { it.longitude }
    map.zoomToBoundingBox(
        BoundingBox(lats.max(), lons.max(), lats.min(), lons.min()),
        true,
        paddingPx,
    )
}

private suspend fun loadChoroplethPoints(
    context: Context,
    agg: OriginAggregate,
    macroGeoJson: String?,
    mapPackReady: Boolean,
): List<GeoPoint> {
    val origin = agg.origin
    val geoAsset = origin.geoAsset
    if (origin.kind == OriginKind.Appellation && mapPackReady && !geoAsset.isNullOrBlank()) {
        val json = withContext(Dispatchers.IO) { readAppellationGeoJson(context, geoAsset) }
        if (json != null) return GeoJsonParser.parsePoints(json)
    }
    if (origin.macroRegionKey != null && macroGeoJson != null) {
        val feature = GeoJsonParser.parseFeatures(macroGeoJson)
            .firstOrNull { it.key == origin.macroRegionKey }
        if (feature != null) return feature.points
    }
    return origin.latLon?.let { (lat, lon) -> listOf(GeoPoint(lat, lon)) } ?: emptyList()
}

private suspend fun resolveReferenceGeometry(
    context: Context,
    app: Appellation,
    mapPackReady: Boolean,
    macroGeoJson: String?,
): ReferenceGeometry? {
    if (mapPackReady && app.geoAsset.isNotBlank()) {
        val points = withContext(Dispatchers.IO) {
            readAppellationGeoJson(context, app.geoAsset)?.let { GeoJsonParser.parsePoints(it) }
        }
        if (!points.isNullOrEmpty()) return ReferenceGeometry.Polygon(points, approximate = false)
    }

    val macroKey = OriginGeocoder.macroKeyForDepartment(app.department)
    if (macroKey != null && macroGeoJson != null) {
        val feature = GeoJsonParser.parseFeatures(macroGeoJson).firstOrNull { it.key == macroKey }
        if (feature != null && feature.points.isNotEmpty()) {
            return ReferenceGeometry.Polygon(feature.points, approximate = true)
        }
    }

    val centroid = macroKey?.let { OriginGeocoder.centroidForMacro(it) }
    if (centroid != null) {
        return ReferenceGeometry.Pin(GeoPoint(centroid.first, centroid.second), approximate = true)
    }
    return null
}

/**
 * Circular pin with the bottle [count] drawn centered in white.
 * Caps display at "99+" so the glyph stays readable on the map.
 */
internal fun countMarkerDrawable(context: Context, count: Int, highlighted: Boolean): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (36 * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (highlighted) 0xFF6B1515.toInt() else 0xFFA04040.toInt()
        style = Paint.Style.FILL
    }
    val cx = size / 2f
    val cy = size / 2f
    canvas.drawCircle(cx, cy, size / 2f, fill)

    if (highlighted) {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        canvas.drawCircle(cx, cy, size / 2f - ring.strokeWidth, ring)
    }

    val label = if (count > 99) "99+" else count.coerceAtLeast(0).toString()
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = when {
            label.length >= 3 -> 10f * density
            label.length == 2 -> 12f * density
            else -> 14f * density
        }
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}
