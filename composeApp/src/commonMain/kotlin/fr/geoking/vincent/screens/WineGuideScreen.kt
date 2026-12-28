package fr.geoking.vincent.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.WineGuideCatalog
import fr.geoking.vincent.data.WineGuideEntry
import fr.geoking.vincent.data.WineGuideKind
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.theme.MonoNumber
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.VCard
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

@Composable
fun WineGuideScreen(
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<WineGuideKind?>(null) }
    var color by remember { mutableStateOf<WineColor?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val results = remember(query, kind, color) {
        WineGuideCatalog.search(query = query, kind = kind, color = color)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, kind, color) { listState.scrollToItem(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg)
            .imePadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 6.dp),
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
            Column {
                Text(
                    stringResource(Res.string.wine_guide_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                )
                Text(
                    stringResource(Res.string.wine_guide_subtitle),
                    fontSize = 11.5.sp,
                    color = VincentColors.Muted,
                )
            }
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SearchField(
                placeholder = stringResource(Res.string.wine_guide_search_placeholder),
                value = query,
                onValueChange = { query = it },
                onClear = { query = "" },
            )
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                GuideChip(stringResource(Res.string.wine_guide_filter_all), kind == null && color == null) {
                    kind = null
                    color = null
                }
                GuideChip(stringResource(Res.string.wine_guide_filter_grapes), kind == WineGuideKind.GRAPE) {
                    kind = if (kind == WineGuideKind.GRAPE) null else WineGuideKind.GRAPE
                }
                GuideChip(stringResource(Res.string.wine_guide_filter_regions), kind == WineGuideKind.REGION) {
                    kind = if (kind == WineGuideKind.REGION) null else WineGuideKind.REGION
                }
                WineColor.entries.forEach { c ->
                    GuideChip(stringResource(c.label), color == c, dot = c.glass) {
                        color = if (color == c) null else c
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (results.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.wine_guide_empty),
                        fontSize = 13.sp,
                        color = VincentColors.Muted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(results, key = { it.id }) { entry ->
                val expanded = expandedId == entry.id
                GuideCard(
                    entry = entry,
                    expanded = expanded,
                    onToggle = { expandedId = if (expanded) null else entry.id },
                )
            }
        }
    }
}

@Composable
private fun GuideChip(
    label: String,
    selected: Boolean,
    dot: Color? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) VincentColors.Fg else VincentColors.Surface)
            .border(1.dp, if (selected) VincentColors.Fg else VincentColors.Border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.padding(end = 5.dp).size(8.dp).clip(CircleShape).background(dot))
        }
        Text(
            label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.W600,
            color = if (selected) Color.White else VincentColors.Muted,
        )
    }
}

@Composable
private fun GuideCard(
    entry: WineGuideEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val kindLabel = when (entry.kind) {
        WineGuideKind.GRAPE -> stringResource(Res.string.wine_guide_kind_grape)
        WineGuideKind.REGION -> stringResource(Res.string.wine_guide_kind_region)
    }
    val temperature = "${entry.servingTempC.first}–${entry.servingTempC.last} °C"

    VCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entry.name, fontSize = 15.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
                    Text(
                        "$kindLabel · ${entry.origin}",
                        fontSize = 11.sp,
                        color = VincentColors.Muted,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    entry.colors.forEach { c ->
                        Box(Modifier.size(10.dp).clip(CircleShape).background(c.glass))
                    }
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = VincentColors.Muted,
                    modifier = Modifier.size(18.dp),
                )
            }

            Text(
                entry.summary,
                fontSize = 12.5.sp,
                color = if (expanded) VincentColors.Fg else VincentColors.Muted,
                lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val p = entry.profile
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        RangeGauge(
                            stringResource(Res.string.wine_guide_dry),
                            stringResource(Res.string.wine_guide_mellow),
                            p.sweetness,
                        )
                        RangeGauge(
                            stringResource(Res.string.wine_guide_light),
                            stringResource(Res.string.wine_guide_bold),
                            p.body,
                        )
                        LevelGauge(stringResource(Res.string.wine_guide_acidity), p.acidity)
                        LevelGauge(stringResource(Res.string.wine_guide_tannins), p.tannins)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(VincentColors.Surface2)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FactRow(Icons.Filled.Thermostat, stringResource(Res.string.wine_guide_serving_temp), temperature)
                        FactRow(Icons.Filled.HourglassBottom, stringResource(Res.string.wine_guide_aging), entry.aging)
                    }
                    TagBlock(stringResource(Res.string.wine_guide_aromas), entry.aromas)
                    TagBlock(stringResource(Res.string.wine_guide_pairings), entry.pairings)
                }
            }
        }
    }
}

/** Left-to-right scale with a marker at the given level. */
@Composable
private fun RangeGauge(low: String, high: String, value: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GaugeLabel(low)
            GaugeLabel(high)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(6) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i == value) VincentColors.Accent else VincentColors.Border),
                )
            }
        }
    }
}

/** Intensity scale filled up to the given level. */
@Composable
private fun LevelGauge(label: String, value: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GaugeLabel(label)
            Text("$value/5", style = MonoNumber, fontSize = 10.sp, color = VincentColors.Muted)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(5) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i < value) VincentColors.Accent else VincentColors.Border),
                )
            }
        }
    }
}

@Composable
private fun GaugeLabel(text: String) {
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.W600, color = VincentColors.Muted)
}

@Composable
private fun FactRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, fontSize = 12.sp, color = VincentColors.Muted, fontWeight = FontWeight.W500)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Fg,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagBlock(title: String, tags: List<String>) {
    Column {
        Text(title, fontSize = 12.sp, color = VincentColors.Fg, fontWeight = FontWeight.W700)
        FlowRow(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tags.forEach { tag ->
                Text(
                    tag.replaceFirstChar { it.uppercaseChar() },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W600,
                    color = VincentColors.AccentDeep,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(VincentColors.AccentSoft)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
    }
}
