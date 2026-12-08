package com.example.player

import android.content.Context
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.TrackDao
import com.example.data.local.toEntity
import com.example.data.remote.CatalogEngine
import com.example.domain.model.AudioQuality
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

class RevenDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val downloadDao: DownloadDao,
    private val trackDao: TrackDao,
    private val catalogEngine: CatalogEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    val downloads: Flow<List<DownloadItem>> = downloadDao.observeDownloads().map { list ->
        list.map { it.toDomain() }
    }

    private fun downloadsDir(): File = File(context.filesDir, "downloads/tracks").apply { mkdirs() }

    fun getStorageUsedBytes(): Long {
        return downloadsDir().walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun isTrackEligibleForDownload(track: Track): Boolean {
        return track.isDownloadable || track.downloadUrl.isNotBlank() || track.streamUrl.isNotBlank()
    }

    fun enqueueTrack(track: Track) {
        if (!isTrackEligibleForDownload(track)) {
            scope.launch {
                downloadDao.upsertDownload(
                    DownloadEntity(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        artworkUrl = track.artworkUrl,
                        status = DownloadStatus.FAILED.name,
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                        localPath = null,
                        errorMessage = "Source unavailable for offline download.",
                    )
                )
            }
            return
        }
        if (activeJobs[track.id]?.isActive == true) return
        val job = scope.launch {
            startOrResumeDownload(track)
        }
        activeJobs[track.id] = job
    }

    fun enqueueCollection(tracks: List<Track>): Int {
        val eligible = tracks.filter { isTrackEligibleForDownload(it) }
        eligible.forEach { enqueueTrack(it) }
        return eligible.size
    }

    fun pauseOrCancelDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        scope.launch {
            val existing = downloadDao.getDownload(trackId) ?: return@launch
            if (existing.status != DownloadStatus.COMPLETED.name) {
                downloadDao.upsertDownload(existing.copy(status = DownloadStatus.PAUSED.name))
            }
        }
    }

    fun deleteDownload(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        scope.launch {
            val existing = downloadDao.getDownload(trackId)
            existing?.localPath?.let { path -> runCatching { File(path).delete() } }
            File(downloadsDir(), "${sanitizeId(trackId)}.mp3").delete()
            File(downloadsDir(), "${sanitizeId(trackId)}.m4a").delete()
            File(downloadsDir(), "${sanitizeId(trackId)}.part").delete()
            trackDao.setLocalFilePath(trackId, null)
            downloadDao.deleteDownload(trackId)
        }
    }

    private suspend fun startOrResumeDownload(track: Track) {
        val resolvedTrack = catalogEngine.resolvePlayableTrack(track, AudioQuality.HIGH)
        val existingTrack = trackDao.getTrackById(resolvedTrack.id)
        trackDao.upsertTrack(
            resolvedTrack.toEntity(
                existingLiked = existingTrack?.isLiked ?: resolvedTrack.isLiked,
                existingLikedAt = existingTrack?.likedAtMs ?: 0L,
                existingLocalPath = existingTrack?.localFilePath,
            )
        )

        val url = resolvedTrack.downloadUrl.ifBlank { resolvedTrack.streamUrl }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            downloadDao.upsertDownload(
                DownloadEntity(
                    trackId = resolvedTrack.id,
                    title = resolvedTrack.title,
                    artist = resolvedTrack.artist,
                    artworkUrl = resolvedTrack.artworkUrl,
                    status = DownloadStatus.FAILED.name,
                    bytesDownloaded = 0L,
                    totalBytes = 0L,
                    localPath = null,
                    errorMessage = "Could not resolve a direct download stream.",
                )
            )
            activeJobs.remove(resolvedTrack.id)
            return
        }

        val safeName = sanitizeId(resolvedTrack.id)
        val ext = if (url.contains(".mp4", true) || url.contains(".m4a", true) || url.contains("mime=audio/mp4", true)) "m4a" else "mp3"
        val partFile = File(downloadsDir(), "$safeName.part")
        val finalFile = File(downloadsDir(), "$safeName.$ext")
        if (finalFile.exists() && finalFile.length() > 1024L) {
            trackDao.setLocalFilePath(resolvedTrack.id, finalFile.absolutePath)
            downloadDao.upsertDownload(
                DownloadEntity(
                    trackId = resolvedTrack.id,
                    title = resolvedTrack.title,
                    artist = resolvedTrack.artist,
                    artworkUrl = resolvedTrack.artworkUrl,
                    status = DownloadStatus.COMPLETED.name,
                    bytesDownloaded = finalFile.length(),
                    totalBytes = finalFile.length(),
                    localPath = finalFile.absolutePath,
                    errorMessage = null,
                )
            )
            activeJobs.remove(resolvedTrack.id)
            return
        }

        val existingBytes = if (partFile.exists()) partFile.length() else 0L

        downloadDao.upsertDownload(
            DownloadEntity(
                trackId = resolvedTrack.id,
                title = resolvedTrack.title,
                artist = resolvedTrack.artist,
                artworkUrl = resolvedTrack.artworkUrl,
                status = DownloadStatus.DOWNLOADING.name,
                bytesDownloaded = existingBytes,
                totalBytes = 0L,
                localPath = null,
                errorMessage = null,
            )
        )

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/128.0.0.0 Mobile Safari/537.36")
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        runCatching {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    error("HTTP ${resp.code}")
                }
                val isResumed = resp.code == 206
                val body = resp.body ?: error("Empty download stream")
                val contentLength = body.contentLength()
                val startOffset = if (isResumed) existingBytes else 0L
                val totalBytes = if (contentLength > 0L) contentLength + startOffset else 0L

                if (!isResumed && partFile.exists()) {
                    partFile.delete()
                }

                RandomAccessFile(partFile, "rw").use { raf ->
                    raf.seek(startOffset)
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = startOffset
                        var lastUiUpdate = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            raf.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate > 250L) {
                                lastUiUpdate = now
                                downloadDao.upsertDownload(
                                    DownloadEntity(
                                        trackId = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        artworkUrl = track.artworkUrl,
                                        status = DownloadStatus.DOWNLOADING.name,
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                        localPath = null,
                                        errorMessage = null,
                                    )
                                )
                            }
                        }
                    }
                }

                if (partFile.renameTo(finalFile) || partFile.copyTo(finalFile, overwrite = true).let { partFile.delete(); true }) {
                    val size = finalFile.length()
                    trackDao.setLocalFilePath(track.id, finalFile.absolutePath)
                    downloadDao.upsertDownload(
                        DownloadEntity(
                            trackId = track.id,
                            title = track.title,
                            artist = track.artist,
                            artworkUrl = track.artworkUrl,
                            status = DownloadStatus.COMPLETED.name,
                            bytesDownloaded = size,
                            totalBytes = size,
                            localPath = finalFile.absolutePath,
                            errorMessage = null,
                        )
                    )
                }
            }
        }.onFailure { err ->
            downloadDao.upsertDownload(
                DownloadEntity(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    artworkUrl = track.artworkUrl,
                    status = DownloadStatus.FAILED.name,
                    bytesDownloaded = if (partFile.exists()) partFile.length() else 0L,
                    totalBytes = 0L,
                    localPath = null,
                    errorMessage = err.message ?: "Download error",
                )
            )
        }
        activeJobs.remove(track.id)
    }

    private fun sanitizeId(id: String): String = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}
