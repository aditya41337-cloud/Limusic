package com.simohypers.limusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.simohypers.limusic.expect.ui.isLyricsBlurSupported

/**
 * YouTube-style ambient lighting + blur driven by the currently playing song's artwork.
 *
 * Uses GPU [Modifier.blur] on API 31+ / Desktop and a soft tinted glow fallback on older Android.
 * Drawn as a purely visual, non-interactive layer so touches and gestures pass straight through.
 */
@Composable
fun AmbientArtworkBackdrop(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    blurDp: Int = 80,
    isLight: Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f,
) {
    if (thumbnailUrl.isNullOrBlank()) return
    val canBlur = remember { isLyricsBlurSupported() }
    val bg = MaterialTheme.colorScheme.background

    Box(modifier) {
        AsyncImage(
            model = ImageRequest.Builder(LocalPlatformContext.current)
                .data(thumbnailUrl)
                .diskCachePolicy(CachePolicy.ENABLED)
                .diskCacheKey(thumbnailUrl)
                .crossfade(700)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (canBlur) Modifier.blur(blurDp.dp) else Modifier)
                .alpha(if (canBlur) (if (isLight) 0.42f else 0.62f) else 0.24f),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to bg.copy(alpha = if (isLight) 0.55f else 0.35f),
                        0.45f to bg.copy(alpha = if (isLight) 0.68f else 0.48f),
                        1.0f to bg.copy(alpha = if (isLight) 0.78f else 0.62f),
                    )
                )
        )
    }
}

/**
 * App-wide ambient light halo rendered subtly above opaque screen backgrounds so the playing
 * song's blurred colors bleed across Home, Library, Search, Settings, and every other screen —
 * mirroring YouTube's Ambient Mode while keeping text and thumbnails crisp.
 */
@Composable
fun AmbientScreenGlowOverlay(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    isLight: Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f,
) {
    if (thumbnailUrl.isNullOrBlank()) return
    val canBlur = remember { isLyricsBlurSupported() }
    val bg = MaterialTheme.colorScheme.background

    Box(modifier.fillMaxSize()) {
        AsyncImage(
            model = ImageRequest.Builder(LocalPlatformContext.current)
                .data(thumbnailUrl)
                .diskCachePolicy(CachePolicy.ENABLED)
                .diskCacheKey(thumbnailUrl)
                .crossfade(700)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (canBlur) Modifier.blur(90.dp) else Modifier)
                .alpha(if (canBlur) (if (isLight) 0.16f else 0.24f) else 0.10f),
        )
        // Soft breathing frame: richer ambient light around the top and bottom edges,
        // lighter in the middle so titles and cards stay super legible.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.28f to bg.copy(alpha = if (isLight) 0.22f else 0.18f),
                        0.55f to bg.copy(alpha = if (isLight) 0.26f else 0.22f),
                        0.82f to bg.copy(alpha = if (isLight) 0.12f else 0.10f),
                        1.0f to Color.Transparent,
                    )
                )
        )
    }
}
