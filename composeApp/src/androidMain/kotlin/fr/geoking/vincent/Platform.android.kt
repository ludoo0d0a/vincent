package fr.geoking.vincent

actual fun getAppVersion(): String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

actual fun formatShortDateTime(epochMs: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        .format(java.util.Date(epochMs))

actual fun getCurrentYear(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

actual fun getCurrentTimeMillis(): Long = System.currentTimeMillis()

actual fun isDebugBuild(): Boolean = BuildConfig.DEBUG
