package com.simohypers.limusic.media3.utils

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.TypedValue
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SizeLimitedBitmapLoader
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutionException
import kotlin.math.max
import kotlin.math.roundToInt

@UnstableApi
class CoilBitmapLoader(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        coroutineScope.future(Dispatchers.IO) {
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
                ?: error("Could not decode image data")
            ensureSoftwareArgbAndCap(bmp)
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        coroutineScope.future(Dispatchers.IO) {
            val raw = uri.toString().trim()
            if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) {
                throw ExecutionException(IllegalArgumentException("Empty or null artwork URI"))
            }

            val normalizedUrl = raw.replaceFirst("http://", "https://")
            val candidates = buildList {
                add(normalizedUrl)
                if (normalizedUrl.contains("maxresdefault.jpg")) {
                    add(normalizedUrl.replace("maxresdefault.jpg", "sddefault.jpg"))
                    add(normalizedUrl.replace("maxresdefault.jpg", "hqdefault.jpg"))
                    add(normalizedUrl.replace("maxresdefault.jpg", "mqdefault.jpg"))
                } else if (normalizedUrl.contains("hq720.jpg")) {
                    add(normalizedUrl.replace("hq720.jpg", "hqdefault.jpg"))
                    add(normalizedUrl.replace("hq720.jpg", "mqdefault.jpg"))
                }
            }.distinct()

            var lastError: Throwable? = null
            for (url in candidates) {
                try {
                    val result = context.imageLoader.execute(
                        ImageRequest.Builder(context)
                            .data(url)
                            .allowHardware(false)
                            .build(),
                    )
                    if (result is ErrorResult) {
                        lastError = result.throwable
                    } else {
                        val bmp = result.image?.toBitmap()
                        if (bmp != null) return@future ensureSoftwareArgbAndCap(bmp)
                    }
                } catch (e: Throwable) {
                    lastError = e
                }

                try {
                    val bmp = fetchDirect(url)
                    if (bmp != null) return@future ensureSoftwareArgbAndCap(bmp)
                } catch (e: Throwable) {
                    lastError = e
                }
            }

            Logger.w("CoilBitmapLoader", "Failed to load artwork $uri: ${lastError?.message}")
            throw ExecutionException(lastError ?: IllegalStateException("Artwork load failed"))
        }

    private fun fetchDirect(urlStr: String): Bitmap? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun ensureSoftwareArgbAndCap(bmp: Bitmap): Bitmap {
        val maxSide = max(bmp.width, bmp.height)
        val scaled = if (maxSide > MAX_NOTIFICATION_ART_PX) {
            val ratio = MAX_NOTIFICATION_ART_PX.toFloat() / maxSide.toFloat()
            val w = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
            val h = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bmp, w, h, true)
        } else {
            bmp
        }
        if (scaled.config == Bitmap.Config.ARGB_8888) return scaled
        return scaled.copy(Bitmap.Config.ARGB_8888, false) ?: scaled
    }

    companion object {
        private const val MAX_NOTIFICATION_ART_PX = 512
    }
}

private const val ARTWORK_LIMIT_DP = 320f

@UnstableApi
fun sizeLimitedForSession(
    context: Context,
    loader: BitmapLoader,
): BitmapLoader =
    try {
        val limit = platformArtworkLimitPx(context)
        if (limit > 0) SizeLimitedBitmapLoader(loader, limit, /* makeShared = */ false) else loader
    } catch (e: Throwable) {
        Logger.w("CoilBitmapLoader", "Artwork size cap unavailable, using the plain loader: ${e.message}")
        loader
    }

@SuppressLint("DiscouragedApi")
private fun platformArtworkLimitPx(context: Context): Int {
    val resources = context.resources
    val id = resources.getIdentifier("config_mediaMetadataBitmapMaxSize", "dimen", "android")
    if (id != 0) {
        val fromRom = resources.getDimensionPixelSize(id)
        if (fromRom > 0) return fromRom
    }
    return TypedValue
        .applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            ARTWORK_LIMIT_DP,
            resources.displayMetrics,
        ).roundToInt()
}
