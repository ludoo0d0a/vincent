package fr.geoking.vincent.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Observable state of an in-app (flexible) update download, surfaced to the UI as a
 * non-blocking overlay. Platform code (the Play update listener) feeds it; Compose reads it.
 */
object UpdateState {
    /** True while a flexible update is pending/downloading (or finishing before restart). */
    var downloading by mutableStateOf(false)
        private set

    /** Download progress in 0f..1f, or null when not yet known (indeterminate). */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** Which banner copy to show (pending / downloading / installing). */
    var phase by mutableStateOf(UpdateBannerPhase.Hidden)
        private set

    /**
     * Apply a full install-state update (status + byte counts) from Vincent's
     * [InstallStateUpdatedListener].
     */
    fun onInstallProgress(
        installStatus: Int,
        bytesDownloaded: Long,
        totalBytesToDownload: Long,
    ) {
        apply(
            mapUpdateDownload(
                installStatus = installStatus,
                bytesDownloaded = bytesDownloaded,
                totalBytesToDownload = totalBytesToDownload,
                previousProgress = progress,
            ),
        )
    }

    /**
     * Apply a status-only change (e.g. the shared helper's [installStatus] flow).
     * Preserves a known [progress] so a later status emission cannot wipe it to null.
     */
    fun onInstallStatus(installStatus: Int) {
        apply(
            mapUpdateDownload(
                installStatus = installStatus,
                bytesDownloaded = null,
                totalBytesToDownload = null,
                previousProgress = progress,
            ),
        )
    }

    fun onIdle() {
        apply(UpdateBannerUi.Hidden)
    }

    private fun apply(ui: UpdateBannerUi) {
        downloading = ui.visible
        progress = ui.progress
        phase = ui.phase
    }
}
