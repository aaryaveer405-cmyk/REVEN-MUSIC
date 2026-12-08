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
                com.example.data.remote.AudiusProvider(OkHttpClient()),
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
}
