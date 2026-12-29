package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.agingStatus
import fr.geoking.vincent.data.drinkWindow
import fr.geoking.vincent.getCurrentYear
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.theme.MonoNumber
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.AgingStatusChip
import fr.geoking.vincent.ui.BottleThumb
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.open_soon_back
import vincent.composeapp.generated.resources.open_soon_empty
import vincent.composeapp.generated.resources.open_soon_section_past
import vincent.composeapp.generated.resources.open_soon_section_urgent
import vincent.composeapp.generated.resources.open_soon_subtitle
import vincent.composeapp.generated.resources.open_soon_title

/**
 * Dedicated view of in-stock bottles at peak or near the end of their window,
 * plus a separate section for past-window bottles. No push notifications.
 */
@Composable
fun OpenSoonScreen(
    onBack: () -> Unit,
    onOpenBottle: (Bottle) -> Unit,
) {
    val year = getCurrentYear()
    val urgent = remember(Cellar.bottles.toList(), year) { Cellar.toOpenSoon(year) }
    val past = remember(Cellar.bottles.toList(), year) { Cellar.pastWindow(year) }

    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(Res.string.open_soon_back),
                tint = VincentColors.Fg,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
                    .padding(8.dp),
            )
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.open_soon_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                )
                Text(
                    stringResource(Res.string.open_soon_subtitle),
                    fontSize = 12.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (urgent.isEmpty() && past.isEmpty()) {
                Text(
                    stringResource(Res.string.open_soon_empty),
                    fontSize = 13.sp,
                    color = VincentColors.Muted,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }

            if (urgent.isNotEmpty()) {
                Text(
                    stringResource(Res.string.open_soon_section_urgent),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                urgent.forEach { b ->
                    OpenSoonRow(b, year, onOpenBottle)
                }
            }

            if (past.isNotEmpty()) {
                Text(
                    stringResource(Res.string.open_soon_section_past),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W800,
                    color = VincentColors.Fg,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                past.forEach { b ->
                    OpenSoonRow(b, year, onOpenBottle)
                }
            }

            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun OpenSoonRow(
    bottle: Bottle,
    year: Int,
    onOpenBottle: (Bottle) -> Unit,
) {
    val status = bottle.agingStatus(year)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 9.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(VincentColors.Surface)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(13.dp))
            .clickable { onOpenBottle(bottle) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottleThumb(bottle, Modifier.size(width = 26.dp, height = 54.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "${bottle.domain} ${bottle.vintage}",
                fontSize = 13.sp,
                fontWeight = FontWeight.W700,
                color = VincentColors.Fg,
            )
            Text(
                listOfNotNull(
                    bottle.appellation.takeIf { it.isNotBlank() },
                    bottle.drinkWindow()?.let { "${it.from}–${it.to}" },
                ).joinToString(" · "),
                fontSize = 11.sp,
                color = VincentColors.Muted,
            )
            if (status != null) {
                AgingStatusChip(
                    status = status,
                    estimated = bottle.drinkWindow()?.isEstimate == true,
                )
            }
        }
        Text(
            "×${bottle.quantity}",
            style = MonoNumber,
            fontSize = 12.sp,
            color = VincentColors.Fg,
        )
    }
}
