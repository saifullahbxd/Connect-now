package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ConnectNowExtendedColors(
    val online: Color,
    val warning: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val readTick: Color,
    val elevatedSurface: Color
)

val LocalConnectNowColors = staticCompositionLocalOf {
    ConnectNowExtendedColors(
        online = OnlineGreen,
        warning = WarningAmber,
        outgoingBubble = OutgoingBubbleDark,
        onOutgoingBubble = TextPrimaryDark,
        incomingBubble = MidnightSurfaceVariant,
        onIncomingBubble = TextPrimaryDark,
        readTick = ReadTickCyan,
        elevatedSurface = MidnightElevated
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = BrandCyan,
    onPrimary = MidnightBase,
    primaryContainer = Color(0xFF004D61),
    onPrimaryContainer = Color(0xFFB3F6FF),
    secondary = BrandCobalt,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF173668),
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = BrandViolet,
    onTertiary = Color.White,
    background = MidnightBase,
    onBackground = TextPrimaryDark,
    surface = MidnightSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    outline = MidnightOutline,
    error = DangerRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = BrandCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E6FF),
    onPrimaryContainer = Color(0xFF001B47),
    secondary = BrandCyanDim,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF7FF),
    onSecondaryContainer = Color(0xFF003540),
    tertiary = BrandViolet,
    onTertiary = Color.White,
    background = FrostBase,
    onBackground = TextPrimaryLight,
    surface = FrostSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = FrostSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = FrostOutline,
    error = DangerRed,
    onError = Color.White
)

val ConnectNowShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ConnectNowTheme(
    themePreference: String = "system",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        ConnectNowExtendedColors(
            online = OnlineGreen,
            warning = WarningAmber,
            outgoingBubble = OutgoingBubbleDark,
            onOutgoingBubble = TextPrimaryDark,
            incomingBubble = MidnightSurfaceVariant,
            onIncomingBubble = TextPrimaryDark,
            readTick = ReadTickCyan,
            elevatedSurface = MidnightElevated
        )
    } else {
        ConnectNowExtendedColors(
            online = OnlineGreen,
            warning = WarningAmber,
            outgoingBubble = OutgoingBubbleLight,
            onOutgoingBubble = TextPrimaryLight,
            incomingBubble = FrostSurfaceVariant,
            onIncomingBubble = TextPrimaryLight,
            readTick = BrandCobalt,
            elevatedSurface = FrostSurface
        )
    }

    CompositionLocalProvider(LocalConnectNowColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ConnectNowTypography,
            shapes = ConnectNowShapes,
            content = content
        )
    }
}
