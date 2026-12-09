package com.example.data.remote

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioQuality
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Local device audio importer & MediaStore scanner.
 * Supports:
 * - Storage Access Framework (SAF) individual files & persistent folder trees (zero permissions).
 * - Device-wide MediaStore scan & ContentObserver auto-refresh using READ_MEDIA_AUDIO / READ_EXTERNAL_STORAGE (API <=32).
 */
class LocalAudioImporter(private val context: Context) {

    private var mediaObserver: ContentObserver? = null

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

    suspend fun scanFolderTreeUri(treeUri: Uri, maxFiles: Int = 500): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val collectedUris = mutableListOf<Uri>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext emptyList()
        val queue = ArrayDeque<String>()
        queue.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

        while (queue.isNotEmpty() && collectedUris.size < maxFiles) {
            val parentDocId = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext() && collectedUris.size < maxFiles) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                        if (docId.isNullOrBlank()) continue
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(docId)
                        } else if (isSupportedAudioFileName(mime) || isSupportedAudioFileName(name)) {
                            collectedUris.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                        }
                    }
                }
            }
        }

        collectedUris.mapNotNull { extractTrack(it) }
    }

    suspend fun scanDeviceMediaStore(limit: Int = 600): List<Track> = withContext(Dispatchers.IO) {
        if (!hasAudioScanPermission(context)) return@withContext emptyList()

        val results = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 8000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext() && results.size < limit) {
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    if (mime.isNotBlank() || displayName.isNotBlank()) {
                        if (!isSupportedAudioFileName(mime) && !isSupportedAudioFileName(displayName)) {
                            continue
                        }
                    }

                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val albumId = cursor.getLong(albumIdCol)
                    val albumArtUri = if (albumId > 0L) {
                        Uri.parse("content://media/external/audio/albumart/$albumId").toString()
                    } else ""

                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: displayName.substringBeforeLast('.').ifBlank { "Local Track" }
                    val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Local Artist"
                    val album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Device Audio"
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)

                    results.add(
                        Track(
                            id = "local_ms_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            genre = "Local",
                            durationMs = durationMs,
                            artworkUrl = albumArtUri,
                            streamUrl = contentUri.toString(),
                            localFilePath = contentUri.toString(),
                            isDownloadable = false,
                            sourceProvider = "Local Device",
                            supportedQualities = listOf(AudioQuality.HIGH),
                        )
                    )
                }
            }
        }
        results
    }

    fun registerMediaObserver(onChanged: () -> Unit) {
        if (!hasAudioScanPermission(context)) return
        if (mediaObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onChanged()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            mediaObserver = observer
        }
    }

    fun unregisterMediaObserver() {
        val current = mediaObserver ?: return
        runCatching { context.contentResolver.unregisterContentObserver(current) }
        mediaObserver = null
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
                localFilePath = uri.toString(),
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

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "aac", "m4a", "wav", "ogg", "opus")
        private val SUPPORTED_MIME_PREFIXES = setOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/flac",
            "audio/x-flac",
            "audio/aac",
            "audio/mp4",
            "audio/m4a",
            "audio/x-m4a",
            "audio/wav",
            "audio/x-wav",
            "audio/vnd.wave",
            "audio/ogg",
            "audio/opus",
            "application/ogg",
        )

        fun requiredAudioPermission(): String {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
        }

        fun hasAudioScanPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                requiredAudioPermission(),
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun isSupportedAudioFileName(nameOrMime: String): Boolean {
            val lower = nameOrMime.trim().lowercase()
            if (lower.isBlank()) return false
            if (lower.startsWith("audio/")) {
                return SUPPORTED_MIME_PREFIXES.any { lower.startsWith(it) } ||
                    lower.contains("mp3") || lower.contains("flac") || lower.contains("aac") ||
                    lower.contains("mp4") || lower.contains("wav") || lower.contains("ogg") ||
                    lower.contains("opus")
            }
            if (lower == "application/ogg") return true
            val ext = lower.substringAfterLast('.', "")
            return ext in SUPPORTED_EXTENSIONS
        }
    }
}
