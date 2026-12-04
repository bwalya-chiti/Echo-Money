package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// BLACK OBSIDIAN GLASS DESIGN SYSTEM — ECHO MONEY
val AbsoluteBlack = Color(0xFF050505) // Primary canvas background
val ObsidianBlack = Color(0xFF0B0B10) // Secondary surface / Navigation bar
val ObsidianSurfaceElevated = Color(0xFF12131A) // Elevated sheets & panels
val ObsidianDialogSurface = Color(0xFF14151F) // Dialogs & menus (replaces legacy navy)
val ObsidianGlassCard = Color(0xCC11121A) // Translucent dark glass cards
val ObsidianGlassCardSecondary = Color(0x99161722)
val ObsidianGlassCardElevated = Color(0xE0191B26)
val ObsidianGlassChip = Color(0xA6141621)
val ObsidianTrack = Color(0x4D1E2030)

// Specular Borders & Hairlines
val GlassBorderTop = Color(0x3DFFFFFF) // Subtle specular top edge
val GlassBorderBottom = Color(0x12FFFFFF)
val GlassBorderDefault = Color(0x249497A8) // Crisp understated border
val GlassBorderHighlight = Color(0x597775FF)

// Primary Accent — Electric Indigo
val ElectricIndigo = Color(0xFF7775FF)
val ElectricIndigoLight = Color(0xFFA2A0FF)
val ElectricIndigoDark = Color(0xFF5350D6)
val ElectricIndigoMuted = Color(0x267775FF)
val ElectricViolet = Color(0xFF8B5CF6)
val NeonCyan = Color(0xFF38BDF8)
val ObsidianHighlight = Color(0x407775FF)

// Financial Status Indicators
val RestrainedGreen = Color(0xFF10B981)
val RestrainedGreenContainer = Color(0x2410B981)
val RestrainedRed = Color(0xFFF43F5E)
val RestrainedRedContainer = Color(0x24F43F5E)
val RestrainedYellow = Color(0xFFF59E0B)
val RestrainedYellowContainer = Color(0x24F59E0B)

// Carrier Glass Accents
val AirtelRed = Color(0xFFF43F5E)
val AirtelRedGlass = Color(0x24F43F5E)
val MtnYellow = Color(0xFFF59E0B)
val MtnYellowGlass = Color(0x24F59E0B)
val CashTeal = Color(0xFF14B8A6)
val CashTealGlass = Color(0x2414B8A6)

// Typography & Neutrals
val SoftWhite = Color(0xFFF8F9FC)
val MutedSilver = Color(0xFFA6A8B8)
val SubtleGrey = Color(0xFF737688)
val ObsidianDivider = Color(0x1AFFFFFF)

// Legacy aliases for backward compatibility across modules
val OffWhite = SoftWhite
val MutedGrey = MutedSilver
val NearBlack = AbsoluteBlack
val DarkCharcoal = ObsidianBlack
val SlateCard = ObsidianGlassCard
val SlateCardBorder = GlassBorderDefault
val SlateCardSecondary = ObsidianGlassCardSecondary
val GlassBackground = AbsoluteBlack
val GlassSurface = ObsidianGlassCard
val GlassSurfaceCard = ObsidianGlassCard

// Obsidian Glass Brushes
val GlassBorderBrush = Brush.verticalGradient(
    listOf(GlassBorderTop, GlassBorderBottom)
)

val ObsidianCardGradient = Brush.verticalGradient(
    listOf(Color(0xE6151621), Color(0xCC0D0E15))
)

val ObsidianHeroGradient = Brush.linearGradient(
    listOf(Color(0xF2191A2B), Color(0xE60D0E16), Color(0xF2121322))
)

val ObsidianGlowBrush = Brush.radialGradient(
    colors = listOf(Color(0x247775FF), Color.Transparent)
)
