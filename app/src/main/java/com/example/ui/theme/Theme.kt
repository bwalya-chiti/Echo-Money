package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val EchoMoneyColorScheme = darkColorScheme(
    primary = ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = ElectricIndigoDark,
    onPrimaryContainer = SoftWhite,
    secondary = ElectricIndigoLight,
    onSecondary = AbsoluteBlack,
    secondaryContainer = ObsidianGlassCardSecondary,
    onSecondaryContainer = SoftWhite,
    tertiary = CashTeal,
    onTertiary = Color.White,
    background = AbsoluteBlack,
    onBackground = SoftWhite,
    surface = ObsidianBlack,
    onSurface = SoftWhite,
    surfaceVariant = ObsidianGlassCard,
    onSurfaceVariant = MutedSilver,
    surfaceContainerHigh = ObsidianDialogSurface,
    surfaceContainerHighest = ObsidianGlassCardElevated,
    outline = GlassBorderDefault,
    outlineVariant = ObsidianDivider,
    error = RestrainedRed,
    onError = Color.White
)

private val EchoMoneyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun EchoMoneyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EchoMoneyColorScheme,
        typography = AppTypography,
        shapes = EchoMoneyShapes,
        content = content
    )
}
