package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.domain.model.AudioQuality
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Zero-permission local audio file importer using Android's Storage Access Framework (SAF).
 * Extracts ID3 tags and embedded cover artwork cleanly without READ_MEDIA_AUDIO / READ_EXTERNAL_STORAGE.
 */
class LocalAudioImporter(private val context: Context) {

    suspend fun importLocalAudioUris(uris: List<Uri>): List<Track> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            extractTrack(uri)
        }
    }

    private fun extractTrack(uri: Uri): Track? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val fallbackTitle = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Local Track"
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
                ?: "Local Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
                ?: "Device Audio"
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.takeIf { it.isNotBlank() }
                ?: "Local"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L

            val artFile = retriever.embeddedPicture?.let { bytes ->
                val dir = File(context.filesDir, "local_art").apply { mkdirs() }
                val out = File(dir, "art_${uri.toString().hashCode()}.jpg")
                FileOutputStream(out).use { it.write(bytes) }
                out.toURI().toString()
            }.orEmpty()

            Track(
                id = "local_${uri.toString().hashCode()}",
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                durationMs = durationMs,
                artworkUrl = artFile,
                streamUrl = uri.toString(),
                localFilePath = null,
                isDownloadable = false,
                sourceProvider = "Local Device",
                supportedQualities = listOf(AudioQuality.HIGH),
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
