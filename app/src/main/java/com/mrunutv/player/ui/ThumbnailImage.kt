package com.mrunutv.player.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

private object ThumbnailCache {
    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(8 * 1024, 32 * 1024)
    val lru: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
}

@Composable
fun ThumbnailImage(
    url: String?,
    contentDescription: String?,
    type: ContentType,
    modifier: Modifier = Modifier,
    // Decode size: small for list rows, larger for posters and backdrops (v22).
    decodeWidth: Int = 160,
    decodeHeight: Int = 100,
    contentScale: ContentScale = ContentScale.Crop
) {
    val cleanUrl = url?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
    val cacheKey = cleanUrl?.let { "$it@${decodeWidth}x$decodeHeight" }
    var bitmap by remember(cacheKey) { mutableStateOf(cacheKey?.let { ThumbnailCache.lru.get(it) }) }

    LaunchedEffect(cacheKey) {
        if (cleanUrl == null || cacheKey == null || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(cleanUrl).header("User-Agent", "MrunuTv/10.0").build()
                HttpClientProvider.shared.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body?.bytes() ?: return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val sample = calculateInSampleSize(bounds, decodeWidth, decodeHeight)
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                }
            } catch (_: Exception) {
                null
            }
        }
        if (loaded != null) {
            ThumbnailCache.lru.put(cacheKey, loaded)
            bitmap = loaded
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F2746)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize()
            )
        } else {
            val icon = when (type) {
                ContentType.LIVE -> Icons.Default.LiveTv
                ContentType.MOVIE -> Icons.Default.Movie
                ContentType.SERIES -> Icons.Default.Tv
            }
            Icon(icon, contentDescription = null, tint = Color(0xFF7F8BB8))
        }
    }
}

private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    val height = options.outHeight
    val width = options.outWidth
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
        val halfHeight = height / 2
        val halfWidth = width / 2
        while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize.coerceAtLeast(1)
}
