package com.example

import com.example.data.remote.LrcParser
import com.example.data.remote.PlaylistImporter
import com.example.data.remote.VersionComparator
import com.example.ui.components.buildUpiUri
import com.example.ui.components.formatDurationMs
import com.example.ui.components.generateQrBitmap
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RevenCoreTests {

    @Test
    fun `version comparator accurately compares against 8_70_00`() {
        assertTrue(VersionComparator.isNewer("8.70.01", "8.70.00"))
        assertTrue(VersionComparator.isNewer("v8.80.00", "8.70.00"))
        assertTrue(VersionComparator.isNewer("v9.0.0", "8.70.00"))
        assertFalse(VersionComparator.isNewer("8.70.00", "8.70.00"))
        assertFalse(VersionComparator.isNewer("v8.70.00", "8.70.00"))
        assertFalse(VersionComparator.isNewer("v8.69.99", "8.70.00"))
    }

    @Test
    fun `lrc parser parses synced timestamps and sorts chronologically`() {
        val raw = """
            [00:12.50]First line
            [01:05.20]Second line
            [00:04.00]Intro line
        """.trimIndent()
        val parsed = LrcParser.parse(raw)
        assertEquals(3, parsed.size)
        assertEquals(4_000L, parsed[0].timestampMs)
        assertEquals("Intro line", parsed[0].text)
        assertEquals(12_500L, parsed[1].timestampMs)
        assertEquals(65_200L, parsed[2].timestampMs)
    }

    @Test
    fun `playlist importer parses M3U and CSV formats`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val importer = PlaylistImporter(
            context = app,
            okHttpClient = OkHttpClient(),
            catalogEngine = com.example.data.remote.CatalogEngine(
                com.example.data.remote.JioSaavnProvider(OkHttpClient()),
                com.example.data.remote.AudiusProvider(OkHttpClient()),
                com.example.data.remote.DeezerProvider(OkHttpClient()),
                com.example.data.remote.PipedYouTubeProvider(OkHttpClient()),
                com.example.data.remote.InternetArchiveProvider(OkHttpClient()),
                com.example.data.remote.ItunesMetadataProvider(OkHttpClient()),
                com.example.data.local.RevenDatabase.getInstance(app).trackDao(),
            ),
        )

        val m3u = """
            #EXTM3U
            #EXTINF:210,Daft Punk - Horizon
            https://example.com/horizon.mp3
        """.trimIndent()
        val m3uEntries = importer.parseM3u(m3u)
        assertEquals(1, m3uEntries.size)
        assertEquals("Daft Punk", m3uEntries[0].artist)
        assertEquals("Horizon", m3uEntries[0].title)
        assertEquals("https://example.com/horizon.mp3", m3uEntries[0].directUrl)

        val csv = """
            Track Name,Artist Name,Album Name
            "Midnight City","M83","Hurry Up"
        """.trimIndent()
        val csvEntries = importer.parseCsv(csv)
        assertEquals(1, csvEntries.size)
        assertEquals("Midnight City", csvEntries[0].title)
        assertEquals("M83", csvEntries[0].artist)
    }

    @Test
    fun `upi uri and zxing qr code generation succeed for aaryaveer1@fam`() {
        val uri = buildUpiUri(RevenConfig.SUPPORT_UPI_ID, RevenConfig.SUPPORT_UPI_NAME, 99)
        assertTrue(uri.startsWith("upi://pay?pa=aaryaveer1@fam"))
        assertTrue(uri.contains("am=99"))
        assertTrue(uri.contains("cu=INR"))

        val qrBitmap = generateQrBitmap(uri, 256)
        assertNotNull(qrBitmap)
        assertEquals(256, qrBitmap!!.width)
    }

    @Test
    fun `duration formatter formats minutes and seconds`() {
        assertEquals("0:00", formatDurationMs(0L))
        assertEquals("3:05", formatDurationMs(185_000L))
    }

    @Test
    fun `player styles include modern vinyl and bedside modes`() {
        val names = com.example.domain.model.PlayerStyle.entries.map { it.name }
        assertTrue(names.containsAll(listOf("MODERN", "VINYL", "BEDSIDE")))
    }

    @Test
    fun `piped youtube provider extracts video ids and selects stream quality by bitrate`() {
        val provider = com.example.data.remote.PipedYouTubeProvider(OkHttpClient())
        assertEquals("dQw4w9WgXcQ", provider.extractVideoId("/watch?v=dQw4w9WgXcQ"))
        assertEquals("abc123XYZ90", provider.extractVideoId("https://youtu.be/abc123XYZ90?si=foo"))

        val streams = org.json.JSONArray(
            """
            [
              {"url": "https://cdn.example/low_opus", "mimeType": "audio/webm", "bitrate": 52000},
              {"url": "https://cdn.example/std_m4a", "mimeType": "audio/mp4", "bitrate": 129000},
              {"url": "https://cdn.example/high_m4a", "mimeType": "audio/mp4", "bitrate": 256000}
            ]
            """.trimIndent(),
        )
        assertEquals("https://cdn.example/high_m4a", provider.pickBestAudioStream(streams, com.example.domain.model.AudioQuality.HIGH))
        assertEquals("https://cdn.example/std_m4a", provider.pickBestAudioStream(streams, com.example.domain.model.AudioQuality.STANDARD))
        assertEquals("https://cdn.example/low_opus", provider.pickBestAudioStream(streams, com.example.domain.model.AudioQuality.DATA_SAVER))
    }

    @Test
    fun `catalog engine identifies preview and placeholder streams for full-length upgrade`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val engine = com.example.data.remote.CatalogEngine(
            com.example.data.remote.JioSaavnProvider(OkHttpClient()),
            com.example.data.remote.AudiusProvider(OkHttpClient()),
            com.example.data.remote.DeezerProvider(OkHttpClient()),
            com.example.data.remote.PipedYouTubeProvider(OkHttpClient()),
            com.example.data.remote.InternetArchiveProvider(OkHttpClient()),
            com.example.data.remote.ItunesMetadataProvider(OkHttpClient()),
            com.example.data.local.RevenDatabase.getInstance(app).trackDao(),
        )

        val pipedTrack = com.example.domain.model.Track(
            id = "yt_1",
            title = "Payal",
            artist = "Yo Yo Honey Singh",
            durationMs = 226_000L,
            streamUrl = "piped://abc123XYZ90",
            sourceProvider = "YouTube Music",
        )
        assertTrue(engine.isShortPreviewOrPlaceholder(pipedTrack))

        val saavnPlaceholder = pipedTrack.copy(
            id = "saavn_1",
            streamUrl = "jiosaavn://abc123",
            sourceProvider = "JioSaavn",
        )
        assertTrue(engine.isShortPreviewOrPlaceholder(saavnPlaceholder))

        val deezerPreview = com.example.domain.model.Track(
            id = "dz_1",
            title = "Payal",
            artist = "Yo Yo Honey Singh",
            durationMs = 226_000L,
            streamUrl = "https://cdns-preview-a.dzcdn.net/stream/c-123.mp3",
            sourceProvider = "Deezer",
        )
        assertTrue(engine.isShortPreviewOrPlaceholder(deezerPreview))

        val itunesPreview = com.example.domain.model.Track(
            id = "it_1",
            title = "Rade Rapate",
            artist = "YUNG DSA",
            durationMs = 166_000L,
            streamUrl = "https://audio-ssl.itunes.apple.com/itunes-assets/preview.m4a",
            sourceProvider = "iTunes Preview",
        )
        assertTrue(engine.isShortPreviewOrPlaceholder(itunesPreview))

        val shortClip = com.example.domain.model.Track(
            id = "short_1",
            title = "Short",
            artist = "Artist",
            durationMs = 30_000L,
            streamUrl = "https://cdn.example.com/full.mp3",
            sourceProvider = "Audius",
        )
        assertTrue(engine.isShortPreviewOrPlaceholder(shortClip))

        val fullAudiusTrack = com.example.domain.model.Track(
            id = "au_1",
            title = "Midnight",
            artist = "Synth",
            durationMs = 215_000L,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/1/stream",
            sourceProvider = "Audius",
        )
        assertFalse(engine.isShortPreviewOrPlaceholder(fullAudiusTrack))

        val downloadedPreviewTrack = deezerPreview.copy(localFilePath = "/storage/emulated/0/Music/payal.m4a")
        assertFalse(engine.isShortPreviewOrPlaceholder(downloadedPreviewTrack))
    }

    @Test
    fun `track display codec badge infers OPUS M4A FLAC and MP3 accurately`() {
        val opusTrack = com.example.domain.model.Track(
            id = "1",
            title = "One",
            artist = "Artist",
            streamUrl = "https://rr3.googlevideo.com/videoplayback?mime=audio%2Fwebm&itag=251",
            sourceProvider = "YouTube Music",
        )
        assertEquals("OPUS", opusTrack.displayCodecBadge)

        val m4aTrack = opusTrack.copy(streamUrl = "https://rr3.googlevideo.com/videoplayback?mime=audio/mp4&itag=140")
        assertEquals("M4A", m4aTrack.displayCodecBadge)

        val flacTrack = opusTrack.copy(streamUrl = "https://archive.org/download/set/track.flac", sourceProvider = "Internet Archive")
        assertEquals("FLAC", flacTrack.displayCodecBadge)

        val mp3Track = opusTrack.copy(streamUrl = "https://discoveryprovider.audius.co/v1/tracks/99/stream", sourceProvider = "Audius")
        assertEquals("MP3", mp3Track.displayCodecBadge)
    }

    @Test
    fun `jiosaavn provider adjusts bitrate suffixes and decrypts DES-ECB media urls`() {
        val sampleUrl = "https://aac.saavncdn.com/123/track_96.mp4"
        assertEquals(
            "https://aac.saavncdn.com/123/track_320.mp4",
            com.example.data.remote.JioSaavnProvider.adjustSaavnBitrateSuffix(
                sampleUrl,
                com.example.domain.model.AudioQuality.HIGH,
            ),
        )
        assertEquals(
            "https://aac.saavncdn.com/123/track_160.mp4",
            com.example.data.remote.JioSaavnProvider.adjustSaavnBitrateSuffix(
                sampleUrl,
                com.example.domain.model.AudioQuality.STANDARD,
            ),
        )
        assertEquals(
            "https://aac.saavncdn.com/123/track_96.mp4",
            com.example.data.remote.JioSaavnProvider.adjustSaavnBitrateSuffix(
                "https://aac.saavncdn.com/123/track_320.mp4",
                com.example.domain.model.AudioQuality.DATA_SAVER,
            ),
        )

        val keySpec = javax.crypto.spec.DESKeySpec("38346591".toByteArray(Charsets.UTF_8))
        val secretKey = javax.crypto.SecretKeyFactory.getInstance("DES").generateSecret(keySpec)
        val cipher = javax.crypto.Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey)
        val cipherBytes = cipher.doFinal(sampleUrl.toByteArray(Charsets.UTF_8))

        val decryptedHigh = com.example.data.remote.JioSaavnProvider.decryptDesEcbBytes(
            cipherBytes,
            com.example.domain.model.AudioQuality.HIGH,
        )
        assertEquals("https://aac.saavncdn.com/123/track_320.mp4", decryptedHigh)
    }
}
