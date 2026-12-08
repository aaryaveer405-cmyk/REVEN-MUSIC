package com.example.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.RevenConfig
import com.example.domain.model.UpdateDownloadState
import com.example.domain.model.UpdateReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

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
}

class GitHubUpdateService(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkLatestRelease(installedVersion: String = RevenConfig.VERSION_NAME): Result<UpdateReleaseInfo?> =
        withContext(Dispatchers.IO) {
            if (!isOnline()) {
                return@withContext Result.failure(IllegalStateException("Offline"))
            }
            val request = Request.Builder()
                .url(RevenConfig.GITHUB_LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "REVEN-Android/${RevenConfig.VERSION_NAME}")
                .build()

            runCatching {
                okHttpClient.newCall(request).execute().use { resp ->
                    if (resp.code == 404) return@use null // No published releases yet
                    if (!resp.isSuccessful) error("GitHub API returned HTTP ${resp.code}")
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val tagName = json.optString("tag_name").takeIf { it.isNotBlank() } ?: return@use null
                    val cleanVersion = tagName.removePrefix("v").removePrefix("V")
                    val assets = json.optJSONArray("assets")
                    var apkUrl: String? = null
                    var apkName: String? = null
                    var apkSize: Long? = null
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url")
                                apkName = name
                                apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                                break
                            }
                        }
                    }

                    UpdateReleaseInfo(
                        tagName = tagName,
                        versionName = cleanVersion,
                        releaseTitle = json.optString("name").ifBlank { "REVEN $cleanVersion" },
                        releaseNotes = json.optString("body").ifBlank { "Performance improvements and stability updates." },
                        releaseHtmlUrl = json.optString("html_url").ifBlank { RevenConfig.GITHUB_RELEASES_PAGE_URL },
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
                        publishedAt = json.optString("published_at", ""),
                        isNewerThanInstalled = VersionComparator.isNewer(cleanVersion, installedVersion),
                    )
                }
            }
        }

    suspend fun downloadApk(release: UpdateReleaseInfo) = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _downloadState.value = UpdateDownloadState.Failed("No APK asset attached to this release. Open the release page instead.")
            return@withContext
        }
        val fileName = release.apkFileName ?: "REVEN-${release.versionName}.apk"
        _downloadState.value = UpdateDownloadState.Downloading(0f, 0L, release.apkSizeBytes ?: 0L)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "REVEN-Android/${RevenConfig.VERSION_NAME}")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty response body")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: (release.apkSizeBytes ?: 0L)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/REVEN")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create Downloads entry")
                    resolver.openOutputStream(uri)?.use { out ->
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
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    _downloadState.value = UpdateDownloadState.Downloaded(
                        displayPath = "Downloads/REVEN/$fileName",
                        contentUriString = uri.toString(),
                        releaseUrl = release.releaseHtmlUrl,
                    )
                } else {
                    val dir = File(context.filesDir, "downloads").apply { mkdirs() }
                    val outFile = File(dir, fileName)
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
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                    _downloadState.value = UpdateDownloadState.Downloaded(
                        displayPath = outFile.name,
                        contentUriString = uri.toString(),
                        releaseUrl = release.releaseHtmlUrl,
                    )
                }
            }
        }.onFailure { err ->
            _downloadState.value = UpdateDownloadState.Failed(err.message ?: "APK download failed.")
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
