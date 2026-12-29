package fr.geoking.vincent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import fr.geoking.vincent.data.UpdateBannerPhase
import fr.geoking.vincent.theme.VincentTheme

@Preview(name = "Update banner — indeterminate", showBackground = true, backgroundColor = 0xFFF4F5F7)
@Composable
private fun UpdateDownloadBannerIndeterminatePreview() {
    VincentTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UpdateDownloadBanner(
                progress = null,
                phase = UpdateBannerPhase.Downloading,
            )
        }
    }
}

@Preview(name = "Update banner — 42%", showBackground = true, backgroundColor = 0xFFF4F5F7)
@Composable
private fun UpdateDownloadBannerPercentPreview() {
    VincentTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UpdateDownloadBanner(
                progress = 0.42f,
                phase = UpdateBannerPhase.Downloading,
            )
        }
    }
}

@Preview(name = "Update banner — installing", showBackground = true, backgroundColor = 0xFFF4F5F7)
@Composable
private fun UpdateDownloadBannerInstallingPreview() {
    VincentTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UpdateDownloadBanner(
                progress = 1f,
                phase = UpdateBannerPhase.Installing,
            )
        }
    }
}
