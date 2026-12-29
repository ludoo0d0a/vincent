package fr.geoking.vincent.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.geoking.vincent.data.UpdateBannerPhase
import fr.geoking.vincent.theme.VincentColors
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.Res
import vincent.composeapp.generated.resources.update_downloading
import vincent.composeapp.generated.resources.update_downloading_percent
import vincent.composeapp.generated.resources.update_installing
import vincent.composeapp.generated.resources.update_pending

/**
 * Compact, non-blocking banner shown while a flexible in-app update downloads.
 * Horizontal progress spans the banner; percentage sits beside the text when known.
 * TalkBack gets a stable phase description plus progress-bar semantics (not every %).
 */
@Composable
fun UpdateDownloadBanner(
    progress: Float?,
    phase: UpdateBannerPhase,
    modifier: Modifier = Modifier,
) {
    val percent = progress
        ?.takeIf { phase == UpdateBannerPhase.Downloading }
        ?.let { (it * 100f).toInt().coerceIn(0, 100) }
    val label = bannerLabel(phase = phase)
    val a11yDescription = bannerContentDescription(phase = phase)
    val determinate = progress != null
    val animatedProgress by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(durationMillis = 280),
        label = "updateDownloadProgress",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
                if (determinate) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = animatedProgress.coerceIn(0f, 1f),
                        range = 0f..1f,
                    )
                } else {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }
            },
        color = VincentColors.Surface,
        contentColor = VincentColors.Fg,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = VincentColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (percent != null) {
                    Text(
                        text = stringResource(Res.string.update_downloading_percent, percent),
                        style = MaterialTheme.typography.labelLarge,
                        color = VincentColors.Accent,
                        maxLines = 1,
                    )
                }
            }
            if (determinate) {
                LinearProgressIndicator(
                    progress = { animatedProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = VincentColors.Accent,
                    trackColor = VincentColors.AccentSoft,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = VincentColors.Accent,
                    trackColor = VincentColors.AccentSoft,
                )
            }
        }
    }
}

@Composable
private fun bannerLabel(phase: UpdateBannerPhase): String = when (phase) {
    UpdateBannerPhase.Pending -> stringResource(Res.string.update_pending)
    // When percent is shown on the right, keep the left label free of digits.
    UpdateBannerPhase.Downloading -> stringResource(Res.string.update_downloading)
    UpdateBannerPhase.Installing -> stringResource(Res.string.update_installing)
    UpdateBannerPhase.Hidden -> stringResource(Res.string.update_downloading)
}

/**
 * Stable TalkBack copy (no changing percent). Progress is exposed via
 * [ProgressBarRangeInfo] so the user can query it without live announcements.
 */
@Composable
private fun bannerContentDescription(phase: UpdateBannerPhase): String = when (phase) {
    UpdateBannerPhase.Pending -> stringResource(Res.string.update_pending)
    UpdateBannerPhase.Downloading -> stringResource(Res.string.update_downloading)
    UpdateBannerPhase.Installing -> stringResource(Res.string.update_installing)
    UpdateBannerPhase.Hidden -> stringResource(Res.string.update_downloading)
}
