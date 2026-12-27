package com.simohypers.limusic.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Chip(
    isAnimated: Boolean = false,
    isSelected: Boolean = false,
    text: String,
    // Shown in both states, so unlike a check mark it never changes the chip's width on a tap.
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val isDark = isLimusicDarkTheme()
    val accent = LimusicGlassTokens.accentPrimary(isDark)
    val glassFill = if (isDark) LimusicGlassTokens.DarkGlass else LimusicGlassTokens.LightGlass
    InfiniteBorderAnimationView(
        isAnimated = isAnimated && isSelected,
        brush = Brush.sweepGradient(listOf(Color.Gray, Color.White)),
        backgroundColor = Color.Transparent,
        contentPadding = 0.dp,
        borderWidth = 1.dp,
        shape = CircleShape,
        oneCircleDurationMillis = 2500,
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            ElevatedFilterChip(
                shape = CircleShape,
                // No shadow. An unselected chip has no fill, and a drop shadow under a see-through
                // shape shows THROUGH it as a dark ring instead of sitting behind it. Naming
                // `elevation` alone is enough: pressed, focused and hovered all default to it.
                elevation = FilterChipDefaults.elevatedFilterChipElevation(elevation = 0.dp),
                colors =
                    FilterChipDefaults.elevatedFilterChipColors(
                        containerColor = glassFill,
                        selectedContainerColor = accent,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedLabelColor = if (isDark) Color(0xFF0D1017) else Color.White,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedLeadingIconColor = if (isDark) Color(0xFF0D1017) else Color.White,
                    ),
                onClick = { onClick.invoke() },
                label = {
                    Text(text, maxLines = 1)
                },
                leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                border =
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        selectedBorderColor = Color.Transparent,
                        borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f),
                    ),
                // No check icon. A solid `primary` fill against a fully transparent unselected chip
                // is already the strongest contrast available, so a second signal adds nothing — and
                // it cost real usability: the icon made the selected chip ~26dp wider than itself, so
                // every tap reflowed the rest of the scrolling row sideways under the finger that had
                // just tapped it. Material ships the tick because its own default selected fill
                // (`secondaryContainer`) is too faint to stand alone; that is not the case here.
                // Selection also survives without colour vision, being filled-versus-empty rather
                // than one hue against another.
                selected = isSelected,
            )
        }
    }
}