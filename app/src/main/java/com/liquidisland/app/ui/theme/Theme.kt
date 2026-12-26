package com.liquidisland.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBackground = Color(0xFF050507)
val SurfaceElevated = Color(0xFF101016)
val SurfaceCard = Color(0xFF15151E)
val SurfaceBorder = Color(0xFF262634)
val IslandPureBlack = Color(0xFF000000)

val AccentCyan = Color(0xFF38BDF8)
val AccentEmerald = Color(0xFF34D399)
val AccentAmber = Color(0xFFFBBF24)
val AccentRose = Color(0xFFFB7185)

val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFFA0A6B8)
val TextTertiary = Color(0xFF6B7285)

private val LiquidDarkColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF00141F),
    secondary = AccentEmerald,
    onSecondary = Color(0xFF002116),
    tertiary = AccentAmber,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = SurfaceElevated,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceBorder,
    error = AccentRose,
    onError = Color(0xFF28000A)
)

@Composable
fun LiquidIslandTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LiquidDarkColorScheme,
        content = content
    )
}
