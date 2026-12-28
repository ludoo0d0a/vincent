package fr.geoking.vincent.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocalDining
import androidx.compose.material.icons.filled.WineBar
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.BottleMatch
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.DishCategory
import fr.geoking.vincent.data.FoodPairingEngine
import fr.geoking.vincent.data.WineStyleSuggestion
import fr.geoking.vincent.getCurrentYear
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.BottleThumb
import fr.geoking.vincent.ui.ColorTag
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*

/**
 * Dedicated offline Accords mets-vins screen: search a dish / pick a category,
 * see matching cellar bottles + recommended wine styles.
 */
@Composable
fun FoodPairingsScreen(
    onBack: () -> Unit,
    onOpenBottle: (Bottle) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    val activeQuery = selectedCategoryId
        ?.let { id -> FoodPairingEngine.dishCategories.firstOrNull { it.id == id }?.label }
        ?: query

    val result = remember(activeQuery, Cellar.bottles.toList()) {
        if (activeQuery.isBlank()) null
        else FoodPairingEngine.matchForDish(
            query = activeQuery,
            bottles = Cellar.bottles.toList(),
            currentYear = getCurrentYear(),
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg)
            .imePadding(),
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
            Column {
                Text(
                    stringResource(Res.string.pairings_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                )
                Text(
                    stringResource(Res.string.pairings_subtitle),
                    fontSize = 11.5.sp,
                    color = VincentColors.Muted,
                )
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SearchField(
                placeholder = stringResource(Res.string.pairings_search_placeholder),
                value = query,
                onValueChange = {
                    query = it
                    if (it.isNotBlank()) selectedCategoryId = null
                },
                onClear = {
                    query = ""
                    selectedCategoryId = null
                },
            )

            Spacer(Modifier.height(12.dp))
            DishCategoryChips(
                categories = FoodPairingEngine.dishCategories,
                selectedId = selectedCategoryId,
                onSelect = { id ->
                    selectedCategoryId = if (selectedCategoryId == id) null else id
                    if (selectedCategoryId != null) query = ""
                },
            )

            if (result == null) {
                Text(
                    stringResource(Res.string.pairings_hint),
                    fontSize = 13.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(top = 28.dp, bottom = 12.dp),
                )
            } else {
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(Res.string.pairings_cellar_section),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Fg,
                )
                Spacer(Modifier.height(8.dp))
                if (result.cellarMatches.isEmpty()) {
                    Text(
                        stringResource(Res.string.pairings_cellar_empty),
                        fontSize = 12.5.sp,
                        color = VincentColors.Muted,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    result.cellarMatches.forEach { match ->
                        CellarMatchRow(match, onOpenBottle)
                        Spacer(Modifier.height(8.dp))
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(Res.string.pairings_styles_section),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Fg,
                )
                Spacer(Modifier.height(8.dp))
                result.recommendedStyles.forEach { style ->
                    StyleRow(style)
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun DishCategoryChips(
    categories: List<DishCategory>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        categories.forEach { cat ->
            val on = cat.id == selectedId
            Text(
                cat.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.W600,
                color = if (on) VincentColors.Bg else VincentColors.Fg,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) VincentColors.Fg else VincentColors.Surface)
                    .border(1.dp, if (on) VincentColors.Fg else VincentColors.Border, RoundedCornerShape(20.dp))
                    .clickable { onSelect(cat.id) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun CellarMatchRow(match: BottleMatch, onOpenBottle: (Bottle) -> Unit) {
    val b = match.bottle
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(VincentColors.Surface)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(13.dp))
            .clickable { onOpenBottle(b) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottleThumb(b, Modifier.size(width = 26.dp, height = 54.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${b.domain} ${b.vintage}",
                fontSize = 13.sp,
                fontWeight = FontWeight.W700,
                color = VincentColors.Fg,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ColorTag(b.color)
                Text(
                    if (b.quantity > 0) {
                        stringResource(Res.string.pairings_in_stock, b.quantity)
                    } else {
                        stringResource(Res.string.pairings_out_of_stock)
                    },
                    fontSize = 10.5.sp,
                    color = if (b.quantity > 0) VincentColors.Green else VincentColors.Muted,
                )
            }
            if (match.reasons.isNotEmpty()) {
                Text(
                    match.reasons.joinToString(" · "),
                    fontSize = 10.5.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        Icon(
            Icons.Filled.WineBar,
            contentDescription = null,
            tint = VincentColors.Accent,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun StyleRow(style: WineStyleSuggestion) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(VincentColors.Surface)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.LocalDining,
            contentDescription = null,
            tint = VincentColors.Accent,
            modifier = Modifier.size(18.dp).padding(top = 1.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(style.label, fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
            Text(
                style.reason,
                fontSize = 11.5.sp,
                color = VincentColors.Muted,
                modifier = Modifier.padding(top = 3.dp),
                lineHeight = 16.sp,
            )
        }
    }
}
