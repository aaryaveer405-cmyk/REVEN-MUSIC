package com.example.data.remote

import com.example.data.local.LyricsCacheDao
import com.example.data.local.LyricsCacheEntity
import com.example.domain.model.LyricLine
import com.example.domain.model.LyricsResult
import com.example.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")

    fun parse(rawLrc: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        rawLrc.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = lineRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val text = matches.last().groupValues[4].trim()
                matches.forEach { m ->
                    val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val millis = when (fracStr.length) {
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        3 -> fracStr.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                    if (text.isNotEmpty()) {
                        result.add(LyricLine(timestampMs = totalMs, text = text))
                    }
                }
            }
        }
        return result.sortedBy { it.timestampMs ?: 0L }
    }

    fun parsePlain(rawPlain: String): List<LyricLine> {
        return rawPlain.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(timestampMs = null, text = it) }
    }
}

interface LyricsProvider {
    val name: String
    suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): FetchedLyrics?
}

data class FetchedLyrics(
    val syncedLrc: String?,
    val plainLyrics: String?,
    val providerName: String,
)

class LrclibLyricsProvider(private val okHttpClient: OkHttpClient) : LyricsProvider {
    override val name: String = "LRCLIB"

    override suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): FetchedLyrics? =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanQuery(title)
            val cleanArtist = cleanQuery(artist)
            val durationSec = (durationMs / 1000L).takeIf { it > 0L }

            // 1. Exact match endpoint
            val exactUrl = buildString {
                append("https://lrclib.net/api/get?track_name=")
                append(URLEncoder.encode(cleanTitle, "UTF-8"))
                append("&artist_name=")
                append(URLEncoder.encode(cleanArtist, "UTF-8"))
                if (durationSec != null) append("&duration=$durationSec")
            }
            val exact = runRequest(exactUrl)
            if (exact != null) return@withContext exact

            // 2. Search fallback
            val searchUrl = "https://lrclib.net/api/search?track_name=${
                URLEncoder.encode(cleanTitle, "UTF-8")
            }&artist_name=${URLEncoder.encode(cleanArtist, "UTF-8")}"
            val req = Request.Builder().url(searchUrl).header("User-Agent", "REVEN/8.70.00").build()
            runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                        if (synced != null || plain != null) {
                            return@use FetchedLyrics(synced, plain, name)
                        }
                    }
                    null
                }
            }.getOrNull()
        }

    private fun runRequest(url: String): FetchedLyrics? {
        val req = Request.Builder().url(url).header("User-Agent", "REVEN/8.70.00").build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = JSONObject(resp.body?.string().orEmpty())
                val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                if (synced != null || plain != null) FetchedLyrics(synced, plain, name) else null
            }
        }.getOrNull()
    }

    private fun cleanQuery(raw: String): String =
        raw.replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s*\[[^]]*]"""), "")
            .trim()
}

class LyricsOvhProvider(private val okHttpClient: OkHttpClient) : LyricsProvider {
    override val name: String = "Lyrics.ovh"

    override suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): FetchedLyrics? =
        withContext(Dispatchers.IO) {
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8").replace("+", "%20")
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8").replace("+", "%20")
            val req = Request.Builder().url("https://api.lyrics.ovh/v1/$encArtist/$encTitle").build()
            runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val plain = json.optString("lyrics").takeIf { it.isNotBlank() && it != "null" }
                    if (plain != null) FetchedLyrics(null, plain, name) else null
                }
            }.getOrNull()
        }
}

class LyricsEngine(
    private val providers: List<LyricsProvider>,
    private val lyricsCacheDao: LyricsCacheDao,
) {
    suspend fun loadLyrics(track: Track): LyricsResult {
        val cacheKey = "${track.artist.lowercase().trim()}::${track.title.lowercase().trim()}"
        val cached = lyricsCacheDao.getCachedLyrics(cacheKey)
        if (cached != null) {
            return toResult(track.id, cached.syncedLrc, cached.plainLyrics, cached.providerName)
        }

        for (provider in providers) {
            val fetched = provider.fetchLyrics(track.title, track.artist, track.durationMs)
            if (fetched != null) {
                lyricsCacheDao.upsertLyrics(
                    LyricsCacheEntity(
                        trackKey = cacheKey,
                        syncedLrc = fetched.syncedLrc,
                        plainLyrics = fetched.plainLyrics,
                        providerName = fetched.providerName,
                        fetchedAtMs = System.currentTimeMillis(),
                    )
                )
                return toResult(track.id, fetched.syncedLrc, fetched.plainLyrics, fetched.providerName)
            }
        }

        return LyricsResult(
            trackId = track.id,
            lines = emptyList(),
            isSynced = false,
            providerName = "None",
            isUnavailable = true,
            errorMessage = "Lyrics are not available for this track yet.",
        )
    }

    private fun toResult(
        trackId: String,
        syncedLrc: String?,
        plainLyrics: String?,
        providerName: String,
    ): LyricsResult {
        val syncedLines = syncedLrc?.let { LrcParser.parse(it) }.orEmpty()
        if (syncedLines.isNotEmpty()) {
            return LyricsResult(
                trackId = trackId,
                lines = syncedLines,
                isSynced = true,
                providerName = providerName,
            )
        }
        val plainLines = plainLyrics?.let { LrcParser.parsePlain(it) }.orEmpty()
        return if (plainLines.isNotEmpty()) {
            LyricsResult(
                trackId = trackId,
                lines = plainLines,
                isSynced = false,
                providerName = providerName,
            )
        } else {
            LyricsResult(
                trackId = trackId,
                lines = emptyList(),
                isSynced = false,
                providerName = providerName,
                isUnavailable = true,
                errorMessage = "Lyrics are not available for this track.",
            )
        }
    }
}
