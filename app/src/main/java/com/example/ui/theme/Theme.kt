package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val ChopalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun chopalDarkColorScheme(accentKey: String): ColorScheme {
    val (primary, onPrimary, container, onContainer) = when (accentKey.uppercase()) {
        "CORAL" -> listOf(
            TandooriCoral,
            TandooriCoralDark,
            TandooriCoralContainer,
            TandooriCoralOnContainer
        )
        "EMERALD" -> listOf(
            EmeraldHerb,
            EmeraldHerbDark,
            EmeraldHerbContainer,
            EmeraldHerbOnContainer
        )
        else -> listOf(
            SaffronAmber,
            SaffronAmberDark,
            SaffronAmberContainer,
            SaffronAmberOnContainer
        )
    }

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = StatusBilled,
        onSecondary = CharcoalCanvas,
        secondaryContainer = StatusBilledBg,
        onSecondaryContainer = StatusBilled,
        tertiary = StatusAvailable,
        onTertiary = CharcoalCanvas,
        tertiaryContainer = StatusAvailableBg,
        onTertiaryContainer = StatusAvailable,
        background = CharcoalCanvas,
        onBackground = InkPrimary,
        surface = CharcoalSurface,
        onSurface = InkPrimary,
        surfaceVariant = CharcoalCard,
        onSurfaceVariant = InkSecondary,
        surfaceContainerLowest = CharcoalCanvas,
        surfaceContainerLow = CharcoalSurface,
        surfaceContainer = CharcoalCard,
        surfaceContainerHigh = CharcoalElevated,
        surfaceContainerHighest = ColorMixHelper.highestSurface(),
        outline = CharcoalBorder,
        outlineVariant = CharcoalDivider,
        error = DangerRed,
        onError = CharcoalCanvas,
        errorContainer = DangerRedContainer,
        onErrorContainer = DangerRed
    )
}

private object ColorMixHelper {
    fun highestSurface() = androidx.compose.ui.graphics.Color(0xFF2D323E)
}

@Composable
fun ChopalTheme(
    accentKey: String = "AMBER",
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = chopalDarkColorScheme(accentKey),
        typography = ChopalTypography,
        shapes = ChopalShapes,
        content = content
    )
}
