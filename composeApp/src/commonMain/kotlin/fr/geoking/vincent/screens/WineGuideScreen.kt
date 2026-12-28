package fr.geoking.vincent.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.back
import vincent.composeapp.generated.resources.color_red
import vincent.composeapp.generated.resources.color_rose
import vincent.composeapp.generated.resources.color_sparkling
import vincent.composeapp.generated.resources.color_white
import vincent.composeapp.generated.resources.wine_guide_acidity
import vincent.composeapp.generated.resources.wine_guide_aging
import vincent.composeapp.generated.resources.wine_guide_aromas
import vincent.composeapp.generated.resources.wine_guide_body
import vincent.composeapp.generated.resources.wine_guide_empty
import vincent.composeapp.generated.resources.wine_guide_filter_all
import vincent.composeapp.generated.resources.wine_guide_filter_grapes
import vincent.composeapp.generated.resources.wine_guide_filter_regions
import vincent.composeapp.generated.resources.wine_guide_kind_grape
import vincent.composeapp.generated.resources.wine_guide_kind_region
import vincent.composeapp.generated.resources.wine_guide_pairings
import vincent.composeapp.generated.resources.wine_guide_search_placeholder
import vincent.composeapp.generated.resources.wine_guide_serving_temp
import vincent.composeapp.generated.resources.wine_guide_subtitle
import vincent.composeapp.generated.resources.wine_guide_sweetness
import vincent.composeapp.generated.resources.wine_guide_tannins
import vincent.composeapp.generated.resources.wine_guide_title

private enum class KindFilter { ALL, GRAPES, REGIONS }

@Composable
fun WineGuideScreen(
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf(KindFilter.ALL) }
    var colorFilter by remember { mutableStateOf<WineColor?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val results = remember(query, kindFilter, colorFilter) {
        val kind = when (kindFilter) {
            KindFilter.ALL -> null
            KindFilter.GRAPES -> WineGuideKind.GRAPE
            KindFilter.REGIONS -> WineGuideKind.REGION
        }
        WineGuideCatalog.search(query = query, kind = kind, color = colorFilter)
    }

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

        Column(Modifier.padding(horizontal = 16.dp)) {
            SearchField(
                placeholder = stringResource(Res.string.wine_guide_search_placeholder),
                value = query,
                onValueChange = { query = it },
                onClear = { query = "" },
            )
            Spacer(Modifier.height(10.dp))
            KindChips(kindFilter) { kindFilter = it }
            Spacer(Modifier.height(8.dp))
            ColorChips(colorFilter) { colorFilter = it }
            Spacer(Modifier.height(12.dp))
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (results.isEmpty()) {
                Text(
                    stringResource(Res.string.wine_guide_empty),
                    fontSize = 13.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                results.forEach { entry ->
                    GuideCard(
                        entry = entry,
                        expanded = expandedId == entry.id,
                        onToggle = {
                            expandedId = if (expandedId == entry.id) null else entry.id
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun KindChips(selected: KindFilter, onSelect: (KindFilter) -> Unit) {
    val items = listOf(
        KindFilter.ALL to stringResource(Res.string.wine_guide_filter_all),
        KindFilter.GRAPES to stringResource(Res.string.wine_guide_filter_grapes),
        KindFilter.REGIONS to stringResource(Res.string.wine_guide_filter_regions),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items.forEach { (value, label) ->
            GuideChip(label = label, selected = selected == value, colorDot = null) {
                onSelect(value)
            }
        }
    }
}

@Composable
private fun ColorChips(selected: WineColor?, onSelect: (WineColor?) -> Unit) {
    val items = listOf(
        null to stringResource(Res.string.wine_guide_filter_all),
        WineColor.RED to stringResource(Res.string.color_red),
        WineColor.WHITE to stringResource(Res.string.color_white),
        WineColor.ROSE to stringResource(Res.string.color_rose),
        WineColor.SPARKLING to stringResource(Res.string.color_sparkling),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items.forEach { (color, label) ->
            GuideChip(
                label = label,
                selected = selected == color,
                colorDot = color?.glass,
            ) { onSelect(color) }
        }
    }
}

@Composable
private fun GuideChip(
    label: String,
    selected: Boolean,
    colorDot: Color?,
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
        if (colorDot != null) {
            Box(
                Modifier
                    .padding(end = 5.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colorDot),
            )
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
    VCard(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.padding(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.W800,
                        color = VincentColors.Fg,
                    )
                    Text(
                        when (entry.kind) {
                            WineGuideKind.GRAPE -> stringResource(Res.string.wine_guide_kind_grape)
                            WineGuideKind.REGION -> stringResource(Res.string.wine_guide_kind_region)
                        },
                        fontSize = 11.sp,
                        color = VincentColors.Muted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    entry.colors.forEach { c ->
                        Box(Modifier.size(10.dp).clip(CircleShape).background(c.glass))
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (expanded) "\u25BE" else "\u25B8",
                    fontSize = 14.sp,
                    color = VincentColors.Muted,
                )
            }

            Text(
                entry.summary,
                fontSize = 12.5.sp,
                color = VincentColors.Muted,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 8.dp),
                maxLines = if (expanded) Int.MAX_VALUE else 3,
            )

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GuideGauges(entry)
                    FactRow(
                        stringResource(Res.string.wine_guide_serving_temp),
                        "${entry.servingTempC.first}\u2013${entry.servingTempC.last} \u00B0C",
                    )
                    FactRow(stringResource(Res.string.wine_guide_aging), entry.aging)
                    TagBlock(stringResource(Res.string.wine_guide_aromas), entry.aromas)
                    TagBlock(stringResource(Res.string.wine_guide_pairings), entry.pairings)
                }
            }
        }
    }
}

@Composable
private fun GuideGauges(entry: WineGuideEntry) {
    val p = entry.profile
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        p.sweetness?.let {
            GaugeRow(stringResource(Res.string.wine_guide_sweetness), it)
        }
        p.body?.let {
            GaugeRow(stringResource(Res.string.wine_guide_body), it)
        }
        p.acidity?.let {
            GaugeRow(stringResource(Res.string.wine_guide_acidity), it)
        }
        p.tannins?.let {
            GaugeRow(stringResource(Res.string.wine_guide_tannins), it)
        }
    }
}

@Composable
private fun GaugeRow(label: String, value: Int) {
    val v = value.coerceIn(0, 5)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = VincentColors.Muted, modifier = Modifier.width(110.dp))
        Box(
            Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(VincentColors.Border),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(v / 5f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(VincentColors.Accent),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("$v/5", style = MonoNumber, fontSize = 10.sp, color = VincentColors.Muted)
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600)
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
            color = VincentColors.Fg,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TagBlock(title: String, tags: List<String>) {
    Column {
        Text(title, fontSize = 12.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600)
        Row(
            Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tags.forEach { tag ->
                Text(
                    tag,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W600,
                    color = VincentColors.Fg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(VincentColors.Surface2)
                        .border(1.dp, VincentColors.Border, RoundedCornerShape(9.dp))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
    }
}
