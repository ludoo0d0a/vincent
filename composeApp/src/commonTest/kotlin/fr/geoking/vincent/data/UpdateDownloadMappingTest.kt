package fr.geoking.vincent.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateDownloadMappingTest {

    @Test
    fun pending_isIndeterminate() {
        val ui = mapUpdateDownload(UpdateInstallStatus.PENDING)
        assertTrue(ui.visible)
        assertNull(ui.progress)
        assertEquals(UpdateBannerPhase.Pending, ui.phase)
    }

    @Test
    fun downloading_unknownTotal_isIndeterminate() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 1_000L,
            totalBytesToDownload = 0L,
            previousProgress = null,
        )
        assertTrue(ui.visible)
        assertNull(ui.progress)
        assertEquals(UpdateBannerPhase.Downloading, ui.phase)
    }

    @Test
    fun downloading_negativeTotal_isIndeterminate() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 500L,
            totalBytesToDownload = -1L,
        )
        assertNull(ui.progress)
    }

    @Test
    fun downloading_normalProgress_fraction() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 42L,
            totalBytesToDownload = 100L,
        )
        assertTrue(ui.visible)
        assertEquals(0.42f, ui.progress!!, absoluteTolerance = 1e-5f)
        assertEquals(UpdateBannerPhase.Downloading, ui.phase)
    }

    @Test
    fun downloading_clampsAboveOne() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 150L,
            totalBytesToDownload = 100L,
        )
        assertEquals(1f, ui.progress)
    }

    @Test
    fun downloading_clampsBelowZero() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = -10L,
            totalBytesToDownload = 100L,
        )
        assertEquals(0f, ui.progress)
    }

    @Test
    fun downloading_neverGoesBackwards() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 30L,
            totalBytesToDownload = 100L,
            previousProgress = 0.5f,
        )
        assertEquals(0.5f, ui.progress)
    }

    @Test
    fun statusOnly_downloading_preservesKnownProgress() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = null,
            totalBytesToDownload = null,
            previousProgress = 0.42f,
        )
        assertTrue(ui.visible)
        assertEquals(0.42f, ui.progress)
        assertEquals(UpdateBannerPhase.Downloading, ui.phase)
    }

    @Test
    fun statusOnly_downloading_staysIndeterminateWhenUnknown() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = null,
            totalBytesToDownload = null,
            previousProgress = null,
        )
        assertNull(ui.progress)
    }

    @Test
    fun downloaded_andInstalling_showFullBar() {
        for (status in listOf(UpdateInstallStatus.DOWNLOADED, UpdateInstallStatus.INSTALLING)) {
            val ui = mapUpdateDownload(status)
            assertTrue(ui.visible)
            assertEquals(1f, ui.progress)
            assertEquals(UpdateBannerPhase.Installing, ui.phase)
        }
    }

    @Test
    fun failed_hidesAndClearsProgress() {
        val ui = mapUpdateDownload(
            installStatus = UpdateInstallStatus.FAILED,
            previousProgress = 0.7f,
        )
        assertFalse(ui.visible)
        assertNull(ui.progress)
        assertEquals(UpdateBannerPhase.Hidden, ui.phase)
    }

    @Test
    fun canceled_hidesBanner() {
        val ui = mapUpdateDownload(UpdateInstallStatus.CANCELED, previousProgress = 0.3f)
        assertEquals(UpdateBannerUi.Hidden, ui)
    }

    @Test
    fun failureThenRetry_startsFresh() {
        val afterFail = mapUpdateDownload(
            installStatus = UpdateInstallStatus.FAILED,
            previousProgress = 0.8f,
        )
        assertEquals(UpdateBannerUi.Hidden, afterFail)

        val retry = mapUpdateDownload(
            installStatus = UpdateInstallStatus.DOWNLOADING,
            bytesDownloaded = 5L,
            totalBytesToDownload = 100L,
            previousProgress = afterFail.progress,
        )
        assertEquals(0.05f, retry.progress!!, absoluteTolerance = 1e-5f)
        assertEquals(UpdateBannerPhase.Downloading, retry.phase)
    }

    @Test
    fun idleStatuses_hideBanner() {
        for (status in listOf(
            UpdateInstallStatus.UNKNOWN,
            UpdateInstallStatus.INSTALLED,
            99,
        )) {
            assertEquals(UpdateBannerUi.Hidden, mapUpdateDownload(status, previousProgress = 0.2f))
        }
    }
}
