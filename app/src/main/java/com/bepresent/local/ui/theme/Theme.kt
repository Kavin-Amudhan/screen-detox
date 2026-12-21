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
 * Calm OLED Dark palette tailored for Super AMOLED displays:
 * true-black backgrounds, deep midnight surfaces, and soft luminescent aura accents.
 */
object OledColors {
    val PureBlack = Color(0xFF000000)
    val MidnightBg = Color(0xFF050811)
    val CardSurface = Color(0xFF0C1220)
    val ElevatedSurface = Color(0xFF141D30)
    val BorderSubtle = Color(0xFF1F2B44)

    val AuraCyan = Color(0xFF38E8D6)
    val AuraBlue = Color(0xFF4F8CFF)
    val AuraViolet = Color(0xFF8B6BFF)
    val AuraAmber = Color(0xFFF5B851)
    val AuraCoral = Color(0xFFFF6B7A)

    val TextPrimary = Color(0xFFF2F6FC)
    val TextSecondary = Color(0xFF8E9BB5)
}

private val OledDarkColorScheme = darkColorScheme(
    primary = OledColors.AuraCyan,
    onPrimary = OledColors.PureBlack,
    primaryContainer = Color(0xFF0D2E35),
    onPrimaryContainer = OledColors.AuraCyan,
    secondary = OledColors.AuraBlue,
    onSecondary = OledColors.PureBlack,
    secondaryContainer = Color(0xFF132445),
    onSecondaryContainer = Color(0xFFBBD4FF),
    tertiary = OledColors.AuraViolet,
    onTertiary = OledColors.PureBlack,
    tertiaryContainer = Color(0xFF231947),
    onTertiaryContainer = Color(0xFFD7CBFF),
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
    surfaceContainerHighest = Color(0xFF1B263E),
    outline = OledColors.BorderSubtle,
    outlineVariant = Color(0xFF162033),
    error = OledColors.AuraCoral,
    onError = OledColors.PureBlack,
    errorContainer = Color(0xFF3E141C),
    onErrorContainer = Color(0xFFFFBCC3),
    inverseSurface = OledColors.TextPrimary,
    inverseOnSurface = OledColors.PureBlack
)

private val CalmLightColorScheme = lightColorScheme(
    primary = Color(0xFF0B8A80),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2F5F1),
    onPrimaryContainer = Color(0xFF053834),
    secondary = Color(0xFF2B67E5),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE7FF),
    onSecondaryContainer = Color(0xFF0E2966),
    tertiary = Color(0xFF6B4CE6),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE9E2FF),
    onTertiaryContainer = Color(0xFF241166),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEBF0F8),
    onSurfaceVariant = Color(0xFF52607A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDF2FA),
    surfaceContainerHighest = Color(0xFFE3EAF5),
    outline = Color(0xFFD0DAE8),
    outlineVariant = Color(0xFFE3EAF5),
    error = Color(0xFFD93848),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE0E3),
    onErrorContainer = Color(0xFF5C0D16)
)

private val BePresentShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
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

    val colorScheme = if (useDarkTheme) OledDarkColorScheme else CalmLightColorScheme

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
