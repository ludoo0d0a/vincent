package fr.geoking.vincent.data

/**
 * Play Core [com.google.android.play.core.install.model.InstallStatus] values,
 * mirrored as plain ints so commonMain stays free of the Play dependency.
 */
object UpdateInstallStatus {
    const val UNKNOWN = 0
    const val PENDING = 1
    const val DOWNLOADING = 2
    const val INSTALLING = 3
    const val INSTALLED = 4
    const val FAILED = 5
    const val CANCELED = 6
    const val DOWNLOADED = 11
}

/** Which copy / a11y string the update banner should show. */
enum class UpdateBannerPhase {
    Hidden,
    Pending,
    Downloading,
    Installing,
}

/**
 * UI snapshot for the flexible-update info banner.
 *
 * @param visible whether the banner should be shown
 * @param progress determinate fraction in 0f..1f, or null for an indeterminate bar
 * @param phase drives the banner text (pending / downloading / installing)
 */
data class UpdateBannerUi(
    val visible: Boolean,
    val progress: Float?,
    val phase: UpdateBannerPhase,
) {
    companion object {
        val Hidden = UpdateBannerUi(
            visible = false,
            progress = null,
            phase = UpdateBannerPhase.Hidden,
        )
    }
}

/**
 * Maps a Play install status (and optional byte counts) to banner UI state.
 *
 * Rules:
 * - Pending, or downloading with unknown/non-positive total → indeterminate
 *   (but a later status-only event must not wipe a known [previousProgress]).
 * - Downloading with a known total → clamped 0..1 fraction that never goes
 *   backwards within the same download.
 * - Downloaded / installing → full bar.
 * - Failed / cancelled / idle → hidden, progress cleared for a clean retry.
 *
 * Pass [bytesDownloaded] / [totalBytesToDownload] as null when only the status
 * is known (e.g. the shared helper's [installStatus] flow).
 */
fun mapUpdateDownload(
    installStatus: Int,
    bytesDownloaded: Long? = null,
    totalBytesToDownload: Long? = null,
    previousProgress: Float? = null,
): UpdateBannerUi = when (installStatus) {
    UpdateInstallStatus.PENDING -> UpdateBannerUi(
        visible = true,
        progress = null,
        phase = UpdateBannerPhase.Pending,
    )
    UpdateInstallStatus.DOWNLOADING -> mapDownloading(
        bytesDownloaded = bytesDownloaded,
        totalBytesToDownload = totalBytesToDownload,
        previousProgress = previousProgress,
    )
    UpdateInstallStatus.DOWNLOADED,
    UpdateInstallStatus.INSTALLING,
    -> UpdateBannerUi(
        visible = true,
        progress = 1f,
        phase = UpdateBannerPhase.Installing,
    )
    UpdateInstallStatus.FAILED,
    UpdateInstallStatus.CANCELED,
    UpdateInstallStatus.INSTALLED,
    UpdateInstallStatus.UNKNOWN,
    -> UpdateBannerUi.Hidden
    else -> UpdateBannerUi.Hidden
}

private fun mapDownloading(
    bytesDownloaded: Long?,
    totalBytesToDownload: Long?,
    previousProgress: Float?,
): UpdateBannerUi {
    // Status-only update (no byte counts): keep a known fraction so the shared
    // helper's installStatus emission cannot reset progress to null.
    if (bytesDownloaded == null || totalBytesToDownload == null) {
        return UpdateBannerUi(
            visible = true,
            progress = previousProgress,
            phase = UpdateBannerPhase.Downloading,
        )
    }
    // Known event with unknown size → animated indeterminate bar (no %).
    if (totalBytesToDownload <= 0L) {
        return UpdateBannerUi(
            visible = true,
            progress = null,
            phase = UpdateBannerPhase.Downloading,
        )
    }
    val raw = (bytesDownloaded.toDouble() / totalBytesToDownload.toDouble()).toFloat()
    val clamped = raw.coerceIn(0f, 1f)
    val progress = when (previousProgress) {
        null -> clamped
        else -> maxOf(previousProgress, clamped)
    }
    return UpdateBannerUi(
        visible = true,
        progress = progress,
        phase = UpdateBannerPhase.Downloading,
    )
}
