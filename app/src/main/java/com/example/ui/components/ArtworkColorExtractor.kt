package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val artworkAccentCache = LruCache<String, Color>(128)

fun clearArtworkAccentCache() {
    artworkAccentCache.evictAll()
}

/**
 * Lightweight, low-end-device-friendly dominant artwork accent extractor.
 * Reuses the app's singleton Coil ImageLoader and an in-memory bounded LruCache
 * to avoid per-item ImageLoader allocations and frame drops on older devices.
 */
@Composable
fun rememberArtworkAccentColor(
    artworkUrl: String?,
    fallbackColor: Color = Color.White,
): Color {
    val context = LocalContext.current
    var accent by remember(artworkUrl) {
        mutableStateOf(artworkUrl?.let { artworkAccentCache.get(it) } ?: fallbackColor)
    }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            accent = fallbackColor
            return@LaunchedEffect
        }
        artworkAccentCache.get(artworkUrl)?.let {
            accent = it
            return@LaunchedEffect
        }
        val sampled = extractDominantAccent(context, artworkUrl)
        if (sampled != null) {
            artworkAccentCache.put(artworkUrl, sampled)
            accent = sampled
        } else {
            accent = fallbackColor
        }
    }
    return accent
}

private suspend fun extractDominantAccent(context: Context, url: String): Color? =
    withContext(Dispatchers.IO) {
        runCatching {
            val loader = context.imageLoader
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(20, 20)
                .allowHardware(false)
                .build()
            val result = loader.execute(request) as? SuccessResult ?: return@runCatching null
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            computeRichAccentFromBitmap(bitmap)
        }.getOrNull()
    }

private fun computeRichAccentFromBitmap(bitmap: Bitmap): Color? {
    var bestScore = -1f
    var bestColor: Int? = null
    val hsv = FloatArray(3)
    val w = bitmap.width
    val h = bitmap.height
    for (y in 0 until h step 2) {
        for (x in 0 until w step 2) {
            val pixel = bitmap.getPixel(x, y)
            val alpha = android.graphics.Color.alpha(pixel)
            if (alpha < 180) continue
            android.graphics.Color.colorToHSV(pixel, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (value < 0.18f || value > 0.95f) continue
            val score = sat * 2.2f + value * 0.6f
            if (score > bestScore) {
                bestScore = score
                bestColor = pixel
            }
        }
    }
    return bestColor?.let { Color(it) }
}
