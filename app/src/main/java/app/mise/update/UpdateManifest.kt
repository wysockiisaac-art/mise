package app.mise.update

/**
 * What the updates release offers: its version.json, with the APK pointed at its asset.
 * [apkSize] is used when the download doesn't say how big it is.
 */
data class UpdateManifest(val versionCode: Long, val versionName: String, val apkUrl: String, val apkSize: Long? = null)
