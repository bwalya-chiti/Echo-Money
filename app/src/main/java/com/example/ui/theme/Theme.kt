package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EchoMoneyColorScheme = darkColorScheme(
    primary = EmeraldTeal,
    onPrimary = IceWhite,
    primaryContainer = ElectricIndigoDark,
    onPrimaryContainer = IceWhite,
    secondary = ElectricTurquoise,
    onSecondary = DeepBlack,
    secondaryContainer = DeepOceanBlue,
    onSecondaryContainer = IceWhite,
    tertiary = CashTeal,
    onTertiary = IceWhite,
    background = MidnightNavy,
    onBackground = IceWhite,
    surface = DeepOceanBlue,
    onSurface = IceWhite,
    surfaceVariant = GlassBlue,
    onSurfaceVariant = MutedBlueGrey,
    surfaceContainerHigh = ObsidianDialogSurface,
    surfaceContainerHighest = ObsidianGlassCardElevated,
    outline = GlassBorderDefault,
    outlineVariant = ObsidianDivider,
    error = SignalRed,
    onError = IceWhite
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
