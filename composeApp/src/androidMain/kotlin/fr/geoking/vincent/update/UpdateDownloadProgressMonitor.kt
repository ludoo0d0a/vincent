package fr.geoking.vincent.update

import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.InstallStateUpdatedListener
import fr.geoking.vincent.data.UpdateState

/**
 * Vincent-side Play Core listener that feeds real download byte counts into
 * [UpdateState]. Complements the shared [InAppUpdateHelper] listener (status /
 * completeUpdate only) without modifying geoking-tools.
 *
 * Register once per Activity lifetime (application [Context]); unregister in
 * [android.app.Activity.onDestroy] to avoid leaks and duplicate listeners after
 * rotation.
 */
class UpdateDownloadProgressMonitor(
    context: Context,
    private val appUpdateManager: AppUpdateManager =
        AppUpdateManagerFactory.create(context.applicationContext),
) {
    private var registered = false

    private val listener = InstallStateUpdatedListener { state ->
        UpdateState.onInstallProgress(
            installStatus = state.installStatus(),
            bytesDownloaded = state.bytesDownloaded(),
            totalBytesToDownload = state.totalBytesToDownload(),
        )
    }

    fun register() {
        if (registered) return
        appUpdateManager.registerListener(listener)
        registered = true
    }

    fun unregister() {
        if (!registered) return
        appUpdateManager.unregisterListener(listener)
        registered = false
    }
}
