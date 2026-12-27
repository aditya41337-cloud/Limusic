package com.simohypers.limusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
 * Shared ColorOS-inspired frosted glassmorphism tokens matching CinePlayer's dual palette:
 * - Dark: charcoal glass (#0D1017 / #161B26), warm amber (#F59E0B), coral-orange (#FF5A36)
 * - Light: airy mist (#EAF0F6 / #F4F7FB / #FFFFFF), deep teal (#0D9488), soft mint (#99F6E4)
 */
object LimusicGlassTokens {
    val DarkBg = Color(0xFF0D1017)
    val DarkGlass = Color(0xB8161B26)
    val DarkGlassStrong = Color(0xD8161B26)
    val DarkAmber = Color(0xFFF59E0B)
    val DarkCoral = Color(0xFFFF5A36)

    val LightBg = Color(0xFFEAF0F6)
    val LightGlass = Color(0xC8FFFFFF)
    val LightGlassStrong = Color(0xE6FFFFFF)
    val LightTeal = Color(0xFF0D9488)
    val LightMint = Color(0xFF99F6E4)

    fun accentPrimary(isDark: Boolean): Color = if (isDark) DarkAmber else LightTeal
    fun accentHighlight(isDark: Boolean): Color = if (isDark) DarkCoral else LightTeal
    fun accentGradient(isDark: Boolean): Brush =
        Brush.horizontalGradient(
            if (isDark) listOf(DarkCoral, DarkAmber)
            else listOf(LightTeal, Color(0xFF14B8A6))
        )
}

@Composable
fun isLimusicDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() <= 0.5f

/**
 * Layered glass surface modifier: translucent tinted fill + 1dp specular top-edge rim highlight.
 * Zero heavy offscreen drop shadows so scrolling stays silky smooth at 60/120fps.
 */
@Composable
fun Modifier.layeredGlass(
    shape: Shape = RoundedCornerShape(16.dp),
    strong: Boolean = false,
    isDark: Boolean = isLimusicDarkTheme(),
    accentBorder: Boolean = false,
): Modifier {
    val fill = when {
        isDark && strong -> LimusicGlassTokens.DarkGlassStrong
        isDark -> LimusicGlassTokens.DarkGlass
        strong -> LimusicGlassTokens.LightGlassStrong
        else -> LimusicGlassTokens.LightGlass
    }
    val borderBrush = remember(isDark, accentBorder) {
        when {
            accentBorder && isDark ->
                Brush.horizontalGradient(listOf(LimusicGlassTokens.DarkCoral.copy(alpha = 0.7f), LimusicGlassTokens.DarkAmber.copy(alpha = 0.65f)))
            accentBorder ->
                Brush.horizontalGradient(listOf(LimusicGlassTokens.LightTeal.copy(alpha = 0.7f), LimusicGlassTokens.LightMint.copy(alpha = 0.85f)))
            isDark ->
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f)))
            else ->
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0x280D9488)))
        }
    }
    return this
        .clip(shape)
        .background(fill)
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}

/**
 * Renders the currently playing song's thumbnail blurred under a frosted glass scrim.
 * Uses GPU RenderEffect blur on API 31+ / Desktop and a soft translucent tint fallback below API 31.
 */
@Composable
fun ThumbnailFrostedBackdrop(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    isDark: Boolean = isLimusicDarkTheme(),
    blurDp: Int = 56,
    scrimAlpha: Float = if (isDark) 0.58f else 0.72f,
) {
    val canBlur = remember { isLyricsBlurSupported() }
    val baseColor = if (isDark) LimusicGlassTokens.DarkBg else LimusicGlassTokens.LightBg

    Box(modifier.background(baseColor)) {
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalPlatformContext.current)
                    .data(thumbnailUrl)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .diskCacheKey(thumbnailUrl)
                    .crossfade(400)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = if (canBlur) {
                    Modifier.fillMaxSize().blur(blurDp.dp)
                } else {
                    Modifier.fillMaxSize()
                },
            )
        }
        // Frosted glass scrim preserving crisp foreground text contrast
        Box(
            Modifier
                .fillMaxSize()
                .background(baseColor.copy(alpha = if (canBlur) scrimAlpha else (scrimAlpha + 0.16f).coerceAtMost(0.92f)))
        )
        // Subtle dual ambient radial glow matching CinePlayer's ColorOS look
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (isDark) LimusicGlassTokens.DarkAmber.copy(alpha = 0.16f)
                            else LimusicGlassTokens.LightMint.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(900f, 180f),
                        radius = 850f,
                    )
                )
        )
    }
}
