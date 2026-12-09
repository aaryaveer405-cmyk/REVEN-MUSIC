package com.example.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.RevenConfig
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.UpdateDownloadState
import com.example.domain.model.UpdateReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest

object VersionComparator {
    fun parseParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".")
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }
    }

    /**
     * Derives canonical integer versionCode from MAJOR.MINOR.PATCH (e.g. 8.70.00 -> 87000, 8.71.00 -> 87100).
     */
    fun deriveVersionCode(version: String): Int {
        val parts = parseParts(version)
        val major = parts.getOrElse(0) { 0 }.coerceAtLeast(0)
        val minor = parts.getOrElse(1) { 0 }.coerceIn(0, 99)
        val patch = parts.getOrElse(2) { 0 }.coerceIn(0, 99)
        return (major * 10_000) + (minor * 100) + patch
    }

    /**
     * Returns > 0 if candidate is newer than installed, 0 if equal, < 0 if older.
     */
    fun compare(candidate: String, installed: String): Int {
        val a = parseParts(candidate)
        val b = parseParts(installed)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isNewer(candidate: String, installed: String): Boolean = compare(candidate, installed) > 0

    fun isReleaseNewer(
        candidateVersionCode: Int,
        candidateVersionName: String,
        installedVersionCode: Int,
        installedVersionName: String,
    ): Boolean {
        if (candidateVersionCode > 0 && installedVersionCode > 0) {
            if (candidateVersionCode != installedVersionCode) {
                return candidateVersionCode > installedVersionCode
            }
        }
        return isNewer(candidateVersionName, installedVersionName)
    }
}

object GitHubReleaseParser {
    private val VERSION_CODE_REGEX = Regex(
        pattern = """(?:<!--\s*)?(?:\[)?version[_ ]?code\s*[:=]\s*(\d+)(?:\])?(?:\s*-->)?""",
        option = RegexOption.IGNORE_CASE,
    )
    private val MANDATORY_MARKER_REGEX = Regex(
        pattern = """(?:<!--\s*(?:mandatory\s*[:=]\s*true|update_type\s*[:=]\s*mandatory)\s*-->|^\[mandatory\]$|^update[-_ ]?type\s*[:=]\s*mandatory$|^mandatory\s*[:=]\s*true$)""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val HTML_COMMENT_REGEX = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
    private val METADATA_LINE_REGEX = Regex(
        pattern = """^\s*(?:\[?(?:version[_ ]?code|mandatory|update[-_ ]?type)\s*[:=].*|\[mandatory\])\s*$""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )

    private val TRUSTED_ASSET_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "codeload.github.com",
    )

    fun isTrustedGitHubUrl(
        url: String?,
        expectedOwner: String = RevenConfig.GITHUB_OWNER,
        expectedRepo: String = RevenConfig.GITHUB_REPO,
    ): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in TRUSTED_ASSET_HOSTS) return false
        if (host == "github.com") {
            val expectedPrefix = "/${expectedOwner.lowercase()}/${expectedRepo.lowercase()}"
            val path = uri.path?.lowercase().orEmpty()
            return path == expectedPrefix || path.startsWith("$expectedPrefix/")
        }
        return true
    }

    fun extractExplicitVersionCode(body: String): Int? {
        val match = VERSION_CODE_REGEX.find(body) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    fun isMandatoryRelease(body: String): Boolean = MANDATORY_MARKER_REGEX.containsMatchIn(body)

    fun cleanReleaseNotes(body: String): String {
        val withoutComments = HTML_COMMENT_REGEX.replace(body, "")
        val withoutMetaLines = METADATA_LINE_REGEX.replace(withoutComments, "")
        val trimmed = withoutMetaLines.lines()
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }
            .joinToString("\n")
            .trim()
        return trimmed.ifBlank { "Performance improvements and stability updates." }
    }

    fun pickBestApkAsset(
        assets: JSONArray?,
        expectedOwner: String = RevenConfig.GITHUB_OWNER,
        expectedRepo: String = RevenConfig.GITHUB_REPO,
    ): Triple<String, String, Long?>? {
        if (assets == null || assets.length() == 0) return null
        val candidates = mutableListOf<Triple<String, String, Long?>>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val url = asset.optString("browser_download_url").trim()
            if (name.endsWith(".apk", ignoreCase = true) &&
                isTrustedGitHubUrl(url, expectedOwner, expectedRepo)
            ) {
                val size = asset.optLong("size", 0L).takeIf { it > 0L }
                candidates.add(Triple(url, name, size))
            }
        }
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { (_, name, _) ->
            name.contains("release", ignoreCase = true)
        } ?: candidates.firstOrNull { (_, name, _) ->
            name.startsWith("REVEN-", ignoreCase = true)
        } ?: candidates.firstOrNull { (_, name, _) ->
            name.equals("REVEN.apk", ignoreCase = true)
        } ?: candidates.first()
    }

    fun parseReleaseJson(
        rawJson: String,
        installedVersionCode: Int = RevenConfig.installedVersionCode(),
        installedVersionName: String = RevenConfig.installedVersionName(),
    ): UpdateReleaseInfo? {
        if (rawJson.isBlank()) return null
        val json = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        if (json.optBoolean("draft", false)) return null
        val isPrerelease = json.optBoolean("prerelease", false)
        if (isPrerelease) return null

        val tagName = json.optString("tag_name").trim().takeIf { it.isNotBlank() } ?: return null
        val cleanVersion = tagName.removePrefix("v").removePrefix("V").trim()
        val rawHtmlUrl = json.optString("html_url").trim()
        val releaseHtmlUrl = if (isTrustedGitHubUrl(rawHtmlUrl)) {
            rawHtmlUrl
        } else {
            RevenConfig.GITHUB_RELEASES_PAGE_URL
        }

        val rawBody = json.optString("body", "")
        val versionCode = extractExplicitVersionCode(rawBody) ?: VersionComparator.deriveVersionCode(cleanVersion)
        val isMandatory = isMandatoryRelease(rawBody)
        val cleanNotes = cleanReleaseNotes(rawBody)
        val apkAsset = pickBestApkAsset(json.optJSONArray("assets"))

        val isNewer = VersionComparator.isReleaseNewer(
            candidateVersionCode = versionCode,
            candidateVersionName = cleanVersion,
            installedVersionCode = installedVersionCode,
            installedVersionName = installedVersionName,
        )

        return UpdateReleaseInfo(
            tagName = tagName,
            versionName = cleanVersion,
            versionCode = versionCode,
            releaseTitle = json.optString("name").ifBlank { "REVEN $cleanVersion" },
            releaseNotes = cleanNotes,
            releaseHtmlUrl = releaseHtmlUrl,
            apkDownloadUrl = apkAsset?.first,
            apkFileName = apkAsset?.second,
            apkSizeBytes = apkAsset?.third,
            publishedAt = json.optString("published_at", ""),
            isMandatory = isMandatory,
            isPrerelease = false,
            isNewerThanInstalled = isNewer,
        )
    }

    fun shouldShowPromptAfterDismissal(
        release: UpdateReleaseInfo,
        dismissedTag: String?,
        dismissedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        snoozeDurationMs: Long = RevenConfig.UPDATE_DISMISS_SNOOZE_MS,
        manual: Boolean = false,
    ): Boolean {
        if (manual) return true
        if (release.isMandatory) return true
        if (dismissedTag.isNullOrBlank() || dismissedTag != release.tagName) return true
        if (dismissedAtMs <= 0L) return true
        return (nowMs - dismissedAtMs) >= snoozeDurationMs
    }
}

class UpdateCheckException(
    message: String,
    val isOffline: Boolean = false,
    val isRateLimited: Boolean = false,
) : Exception(message)

data class ApkVerificationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val isSignatureMismatch: Boolean = false,
)

class GitHubUpdateService(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val preferences: UserPreferencesRepository? = null,
) {
    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkLatestRelease(
        installedVersionCode: Int = RevenConfig.installedVersionCode(),
        installedVersionName: String = RevenConfig.installedVersionName(),
        forceNetwork: Boolean = false,
    ): Result<UpdateReleaseInfo?> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val cachedTriple = preferences?.getCachedRelease() ?: Triple(null, null, 0L)
        val cachedJson = cachedTriple.first
        val cachedEtag = cachedTriple.second
        val cachedAtMs = cachedTriple.third

        val cachedInfo = cachedJson?.let {
            GitHubReleaseParser.parseReleaseJson(it, installedVersionCode, installedVersionName)
        }

        if (!forceNetwork && cachedInfo != null && (nowMs - cachedAtMs) < RevenConfig.UPDATE_CACHE_TTL_MS) {
            return@withContext Result.success(cachedInfo)
        }

        if (!isOnline()) {
            return@withContext if (cachedInfo != null) {
                Result.success(cachedInfo)
            } else {
                Result.failure(UpdateCheckException("Offline", isOffline = true))
            }
        }

        val requestBuilder = Request.Builder()
            .url(RevenConfig.GITHUB_LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "REVEN-Android/${RevenConfig.installedVersionName()}")
        if (!forceNetwork && !cachedEtag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", cachedEtag)
        }

        val networkAttempt = runCatching {
            okHttpClient.newCall(requestBuilder.build()).execute().use { resp ->
                when (resp.code) {
                    304 -> {
                        if (!cachedJson.isNullOrBlank()) {
                            preferences?.saveCachedRelease(cachedJson, cachedEtag, nowMs)
                        }
                        return@use cachedInfo
                    }
                    404 -> return@use null // No published release yet
                    403, 429 -> {
                        val remaining = resp.header("X-RateLimit-Remaining")
                        if (resp.code == 429 || remaining == "0") {
                            throw UpdateCheckException(
                                "GitHub API rate limit reached. Try again later.",
                                isRateLimited = true,
                            )
                        }
                        throw UpdateCheckException("GitHub API returned HTTP ${resp.code}")
                    }
                }
                if (!resp.isSuccessful) {
                    throw UpdateCheckException("GitHub API returned HTTP ${resp.code}")
                }
                val rawBody = resp.body?.string().orEmpty()
                val parsed = GitHubReleaseParser.parseReleaseJson(
                    rawJson = rawBody,
                    installedVersionCode = installedVersionCode,
                    installedVersionName = installedVersionName,
                )
                if (parsed != null) {
                    preferences?.saveCachedRelease(rawBody, resp.header("ETag"), nowMs)
                }
                parsed
            }
        }

        if (networkAttempt.isSuccess) {
            networkAttempt
        } else {
            val err = networkAttempt.exceptionOrNull()
            if (cachedInfo != null && !forceNetwork) {
                Result.success(cachedInfo)
            } else if (err is UpdateCheckException && err.isRateLimited && cachedInfo != null) {
                Result.success(cachedInfo)
            } else {
                networkAttempt
            }
        }
    }

    suspend fun downloadApk(release: UpdateReleaseInfo) = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank() || !GitHubReleaseParser.isTrustedGitHubUrl(url)) {
            _downloadState.value = UpdateDownloadState.Failed(
                message = "No trusted APK asset is attached to this release. Open GitHub Releases to download manually.",
                fallbackReleaseUrl = release.releaseHtmlUrl,
            )
            return@withContext
        }
        val safeName = (release.apkFileName ?: "REVEN-${release.versionName}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        _downloadState.value = UpdateDownloadState.Downloading(0f, 0L, release.apkSizeBytes ?: 0L)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "REVEN-Android/${RevenConfig.installedVersionName()}")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty download body")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: (release.apkSizeBytes ?: 0L)

                val updatesDir = File(context.cacheDir, "apk_updates").apply { mkdirs() }
                // Clean old cached APKs to keep storage lean
                updatesDir.listFiles()?.forEach { old ->
                    if (old.name != safeName) old.delete()
                }
                val outFile = File(updatesDir, safeName)
                FileOutputStream(outFile).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(8192)
                        var downloaded = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            downloaded += read
                            val prog = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                            _downloadState.value = UpdateDownloadState.Downloading(prog, downloaded, totalBytes)
                        }
                    }
                }

                val verification = verifyDownloadedApk(outFile)
                if (!verification.isValid) {
                    outFile.delete()
                    _downloadState.value = UpdateDownloadState.Failed(
                        message = verification.errorMessage ?: "Downloaded APK failed verification.",
                        fallbackReleaseUrl = release.releaseHtmlUrl,
                        isSignatureMismatch = verification.isSignatureMismatch,
                    )
                    return@use
                }

                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile,
                )
                _downloadState.value = UpdateDownloadState.ReadyToInstall(
                    filePath = outFile.absolutePath,
                    contentUriString = contentUri.toString(),
                    displayName = safeName,
                    releaseUrl = release.releaseHtmlUrl,
                    requiresInstallPermission = !canInstallPackages(),
                )
            }
        }.onFailure { err ->
            _downloadState.value = UpdateDownloadState.Failed(
                message = err.message ?: "APK download failed.",
                fallbackReleaseUrl = release.releaseHtmlUrl,
            )
        }
    }

    @Suppress("DEPRECATION")
    fun verifyDownloadedApk(apkFile: File): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() < 1024L) {
            return ApkVerificationResult(false, "Downloaded APK is incomplete or empty.")
        }
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
        }.getOrNull() ?: return ApkVerificationResult(false, "Downloaded file is not a valid Android APK package.")

        if (archiveInfo.packageName != context.packageName) {
            return ApkVerificationResult(
                isValid = false,
                errorMessage = "Security check failed: package '${archiveInfo.packageName}' does not match REVEN.",
            )
        }

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageInfo(context.packageName, flags)
            }
        }.getOrNull()

        if (installedInfo != null) {
            val installedDigests = extractSigningCertificateDigests(installedInfo)
            val archiveDigests = extractSigningCertificateDigests(archiveInfo)
            if (installedDigests.isNotEmpty() && archiveDigests.isNotEmpty() &&
                installedDigests.intersect(archiveDigests).isEmpty()
            ) {
                return ApkVerificationResult(
                    isValid = false,
                    errorMessage = "Signing certificate mismatch: this APK was signed with a different key and cannot update over your current build without losing data.",
                    isSignatureMismatch = true,
                )
            }
        }

        return ApkVerificationResult(isValid = true)
    }

    @Suppress("DEPRECATION")
    private fun extractSigningCertificateDigests(info: PackageInfo): Set<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                signingInfo.apkContentsSigners ?: signingInfo.signingCertificateHistory ?: emptyArray()
            } else {
                emptyArray()
            }
        } else {
            info.signatures ?: emptyArray()
        }
        return signatures.mapNotNull { sig ->
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun buildInstallApkIntent(contentUriString: String): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(contentUriString), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildUnknownSourcesSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun refreshInstallPermissionState() {
        val current = _downloadState.value
        if (current is UpdateDownloadState.ReadyToInstall) {
            val needsPermission = !canInstallPackages()
            if (current.requiresInstallPermission != needsPermission) {
                _downloadState.value = current.copy(requiresInstallPermission = needsPermission)
            }
        }
    }

    fun resetDownloadState() {
        _downloadState.value = UpdateDownloadState.Idle
    }

    fun showUpdateAvailableNotification(release: UpdateReleaseInfo) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_UPDATE_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.update_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseHtmlUrl))
        val pending = PendingIntent.getActivity(
            context,
            8700,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("REVEN ${release.versionName} Available")
            .setContentText("A new version of REVEN is available on GitHub Releases.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(8701, notification) }
    }

    companion object {
        private const val CHANNEL_UPDATE_ID = "reven_updates"
    }
}
