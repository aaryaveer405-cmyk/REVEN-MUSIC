package com.example

object RevenConfig {
    const val APP_NAME = "REVEN"
    const val VERSION_NAME = "8.70.01"
    const val VERSION_CODE = 87001

    fun installedVersionName(): String = runCatching { BuildConfig.VERSION_NAME }.getOrDefault(VERSION_NAME)
    fun installedVersionCode(): Int = runCatching { BuildConfig.VERSION_CODE }.getOrDefault(VERSION_CODE)

    // Central GitHub Releases configuration
    const val GITHUB_OWNER = "aaryaveer405-cmyk"
    const val GITHUB_REPO = "Reven"
    const val GITHUB_REPO_WEB_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val GITHUB_RELEASES_PAGE_URL = "$GITHUB_REPO_WEB_URL/releases"
    const val GITHUB_LATEST_RELEASE_WEB_URL = "$GITHUB_REPO_WEB_URL/releases/latest"
    const val GITHUB_LATEST_APK_DOWNLOAD_URL = "$GITHUB_REPO_WEB_URL/releases/latest/download/REVEN.apk"
    const val GITHUB_LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val GITHUB_RELEASES_LIST_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"

    const val UPDATE_CACHE_TTL_MS = 30 * 60_000L
    const val UPDATE_DISMISS_SNOOZE_MS = 24 * 60 * 60_000L

    // Developer & Support metadata
    const val DEVELOPER_NAME = "Aaryaveer"
    const val DEVELOPER_INSTAGRAM_HANDLE = "@aaryaveer_gargote"
    const val DEVELOPER_INSTAGRAM_URL = "https://www.instagram.com/aaryaveer_gargote/"
    const val CO_DEVELOPER_NAME = "sami"
    const val CO_DEVELOPER_INSTAGRAM_URL = "https://www.instagram.com/notyourdemonop/"
    const val SUPPORT_UPI_ID = "aaryaveer1@fam"
    const val SUPPORT_UPI_NAME = "Aaryaveer"

    // Listening & Wrapped thresholds
    const val WRAPPED_REQUIRED_UNIQUE_SONGS = 10
    const val MEANINGFUL_PLAY_MIN_MS = 15_000L
    const val MEANINGFUL_PLAY_MIN_RATIO = 0.25f

    // Terms version
    const val TERMS_VERSION = 1
}
