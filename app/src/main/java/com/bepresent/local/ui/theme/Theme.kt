package com.bepresent.local.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.bepresent.local.data.prefs.ThemeMode

/**
 * Warm Obsidian & Alabaster editorial design palette:
 * matte charcoal obsidian surfaces, whisper-thin hairlines, tactile ivory controls,
 * and restrained botanical / mist wellness accents.
 */
object OledColors {
    val PureBlack = Color(0xFF060709)
    val MidnightBg = Color(0xFF0A0B0E)
    val CardSurface = Color(0xFF121419)
    val ElevatedSurface = Color(0xFF1A1D24)
    val BorderSubtle = Color(0x14FFFFFF)

    val AuraCyan = Color(0xFF6EE7B7)
    val AuraBlue = Color(0xFF93A8E8)
    val AuraViolet = Color(0xFFB4A7D6)
    val AuraAmber = Color(0xFFE5B567)
    val AuraCoral = Color(0xFFE07A7A)

    val TextPrimary = Color(0xFFF4F5F7)
    val TextSecondary = Color(0xFF8A919E)
    val TextTertiary = Color(0xFF565C68)

    val IvoryButton = Color(0xFFF3F3EF)
    val IvoryOnButton = Color(0xFF0B0C0F)
    val HairlineLight = Color(0x12000000)
}

private val WarmObsidianColorScheme = darkColorScheme(
    primary = OledColors.IvoryButton,
    onPrimary = OledColors.IvoryOnButton,
    primaryContainer = OledColors.ElevatedSurface,
    onPrimaryContainer = OledColors.TextPrimary,
    secondary = OledColors.AuraCyan,
    onSecondary = Color(0xFF071913),
    secondaryContainer = Color(0xFF13251F),
    onSecondaryContainer = OledColors.AuraCyan,
    tertiary = OledColors.AuraViolet,
    onTertiary = Color(0xFF15121E),
    tertiaryContainer = Color(0xFF211E2B),
    onTertiaryContainer = OledColors.AuraViolet,
    background = OledColors.PureBlack,
    onBackground = OledColors.TextPrimary,
    surface = OledColors.MidnightBg,
    onSurface = OledColors.TextPrimary,
    surfaceVariant = OledColors.CardSurface,
    onSurfaceVariant = OledColors.TextSecondary,
    surfaceContainerLowest = OledColors.PureBlack,
    surfaceContainerLow = OledColors.MidnightBg,
    surfaceContainer = OledColors.CardSurface,
    surfaceContainerHigh = OledColors.ElevatedSurface,
    surfaceContainerHighest = Color(0xFF232731),
    outline = OledColors.BorderSubtle,
    outlineVariant = Color(0x0DFFFFFF),
    error = OledColors.AuraCoral,
    onError = Color(0xFF1B0A0A),
    errorContainer = Color(0xFF2C1719),
    onErrorContainer = OledColors.AuraCoral,
    inverseSurface = OledColors.IvoryButton,
    inverseOnSurface = OledColors.IvoryOnButton
)

private val WarmAlabasterColorScheme = lightColorScheme(
    primary = Color(0xFF121417),
    onPrimary = Color(0xFFF6F5F0),
    primaryContainer = Color(0xFFEBEAE3),
    onPrimaryContainer = Color(0xFF121417),
    secondary = Color(0xFF2A7A5F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFEFE9),
    onSecondaryContainer = Color(0xFF103A2B),
    tertiary = Color(0xFF6A5E8F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEDEAF5),
    onTertiaryContainer = Color(0xFF28213D),
    background = Color(0xFFF6F5F0),
    onBackground = Color(0xFF121417),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121417),
    surfaceVariant = Color(0xFFEFEDE7),
    onSurfaceVariant = Color(0xFF636873),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF9F6),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0EFEA),
    surfaceContainerHighest = Color(0xFFE5E3DC),
    outline = OledColors.HairlineLight,
    outlineVariant = Color(0x0D000000),
    error = Color(0xFFC25252),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFAE6E6),
    onErrorContainer = Color(0xFF4F1616),
    inverseSurface = Color(0xFF121417),
    inverseOnSurface = Color(0xFFF6F5F0)
)

private val BePresentShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BePresentTheme(
    themeMode: ThemeMode = ThemeMode.OLED_DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.OLED_DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) WarmObsidianColorScheme else WarmAlabasterColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity()
            val window = activity?.window
            if (window != null) {
                runCatching {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !useDarkTheme
                    controller.isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BePresentTypography,
        shapes = BePresentShapes,
        content = content
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
