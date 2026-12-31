package com.example.data

/** Only the official release repo and one exact asset name are ever trusted. */
data class AppUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val packageName: String,
    val sha256: String,
    val sizeBytes: Long,
    val notes: String
) {
    val tag: String get() = "tractorbook-v$versionCode"
    val downloadUrl: String get() = "$RELEASE_ROOT/download/$tag/TractorBook.apk"
    fun isNewerThan(installedCode: Long) = versionCode > installedCode

    companion object {
        const val RELEASE_ROOT = "https://github.com/jyotisingh2018bst-creator/Tractor-bookk/releases"
        const val LATEST_MANIFEST = "$RELEASE_ROOT/latest/download/update.json"
        const val MAX_APK_BYTES = 150L * 1024 * 1024
        fun validate(code: Long,name: String,pkg: String,hash: String,size: Long,notes: String,expectedPackage: String): AppUpdateInfo? {
            if (code !in 1..2100000000L || name.length !in 1..64 ||
                !name.matches(Regex("[0-9A-Za-z][0-9A-Za-z. _+\\-]*")) || pkg!=expectedPackage ||
                !hash.matches(Regex("[0-9a-fA-F]{64}")) || size !in 1..MAX_APK_BYTES) return null
            return AppUpdateInfo(code,name,pkg,hash.lowercase(java.util.Locale.ROOT),size,notes.take(1000))
        }
        fun trustedHost(host: String): Boolean =
            host=="github.com" || host=="api.github.com" ||
            host=="release-assets.githubusercontent.com" || host=="objects.githubusercontent.com" ||
            host=="github-releases.githubusercontent.com"
    }
}
