package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ============================================================================
// ECHO MONEY — OFFICIAL BRAND COLOUR & VISUAL IDENTITY SYSTEM
// Track. Monitor. Manage.
// ============================================================================

// 1. Core Brand Palette
val MidnightNavy = Color(0xFF061629)       // Main application background
val DeepOceanBlue = Color(0xFF0B2940)      // Secondary backgrounds (Nav, panels, sheets)
val EmeraldTeal = Color(0xFF087F80)        // Primary brand accent (Primary buttons)
val ElectricTurquoise = Color(0xFF24D6CE)  // Highlights, illumination & active states
val IceWhite = Color(0xFFEAF5F7)           // Primary typography
val GlassBlue = Color(0xFF183B52)          // Glass cards & panels
val MutedBlueGrey = Color(0xFF8CA6B5)      // Secondary typography & neutral transactions
val DeepBlack = Color(0xFF030A12)          // Deep contrast surfaces

// 2. Layered Glassmorphism Surfaces
val AbsoluteBlack = MidnightNavy
val ObsidianBlack = DeepOceanBlue
val ObsidianSurfaceElevated = Color(0xFF0F324D)
val ObsidianDialogSurface = Color(0xFF092236)
val ObsidianGlassCard = Color(0xCC183B52)          // Semi-transparent Glass Blue
val ObsidianGlassCardSecondary = Color(0xB30B2940) // Semi-transparent Deep Ocean Blue
val ObsidianGlassCardElevated = Color(0xE614364C)
val ObsidianGlassChip = Color(0xCC0B2940)
val ObsidianTrack = Color(0x99030A12)              // Deep Black translucent track

// 3. Specular Borders & Soft Turquoise Reflections
val GlassBorderTop = Color(0x4D24D6CE)             // Soft Electric Turquoise top edge reflection
val GlassBorderBottom = Color(0x1A24D6CE)          // Subtle bottom hairline
val GlassBorderDefault = Color(0x388CA6B5)         // Thin translucent Glass Blue/Slate border
val GlassBorderHighlight = Color(0x7324D6CE)       // Illuminated turquoise active border

// 4. Brand Accents & Semantic Tokens (Strictly zero purple, pink, magenta, or violet)
val ElectricIndigo = EmeraldTeal                   // Primary accent token -> Emerald Teal (#087F80)
val ElectricIndigoLight = ElectricTurquoise        // Highlight token -> Electric Turquoise (#24D6CE)
val ElectricIndigoDark = Color(0xFF055C5D)         // Deep Emerald Teal container
val ElectricIndigoMuted = Color(0x2B087F80)
val ElectricViolet = Color(0xFF0EA5A4)             // Deep Cyan-Teal secondary accent (never violet)
val NeonCyan = ElectricTurquoise
val OceanAzure = Color(0xFF38BDF8)                 // Complementary ocean blue for multi-series charts
val ObsidianHighlight = Color(0x3824D6CE)

// 5. Financial Status Indicators
val EmeraldGreen = Color(0xFF10B981)               // Money received
val SignalRed = Color(0xFFEF4444)                  // Money sent
val ReversalAmber = Color(0xFFF59E0B)              // Reversals & review warnings
val NeutralBlueGrey = MutedBlueGrey                // Neutral transactions

// Backward-compatible semantic indicator aliases
val RestrainedGreen = EmeraldGreen
val RestrainedGreenContainer = Color(0x2410B981)
val RestrainedRed = SignalRed
val RestrainedRedContainer = Color(0x24EF4444)
val RestrainedYellow = ReversalAmber
val RestrainedYellowContainer = Color(0x24F59E0B)

// 6. Carrier Network Identification (Exclusively for identifying Airtel & MTN networks)
val AirtelRed = Color(0xFFE11D48)
val AirtelRedGlass = Color(0x24E11D48)
val MtnYellow = Color(0xFFFACC15)
val MtnYellowGlass = Color(0x24FACC15)
val CashTeal = Color(0xFF14B8A6)
val CashTealGlass = Color(0x2414B8A6)

// 7. Typography & Dividers
val SoftWhite = IceWhite
val MutedSilver = MutedBlueGrey
val SubtleGrey = Color(0xFF6B899B)
val ObsidianDivider = Color(0x298CA6B5)

// Legacy aliases
val OffWhite = IceWhite
val MutedGrey = MutedBlueGrey
val NearBlack = MidnightNavy
val DarkCharcoal = DeepOceanBlue
val SlateCard = ObsidianGlassCard
val SlateCardBorder = GlassBorderDefault
val SlateCardSecondary = ObsidianGlassCardSecondary
val GlassBackground = MidnightNavy
val GlassSurface = ObsidianGlassCard
val GlassSurfaceCard = ObsidianGlassCard

// 8. Glassmorphism & Ambient Lighting Brushes
val GlassBorderBrush = Brush.verticalGradient(
    listOf(GlassBorderTop, GlassBorderBottom)
)

val ObsidianCardGradient = Brush.verticalGradient(
    listOf(Color(0xD9183B52), Color(0xCC0B2940))
)

val ObsidianHeroGradient = Brush.linearGradient(
    listOf(Color(0xF5123850), Color(0xF0061629), Color(0xF50B2940))
)

val EmeraldBrandGradient = Brush.linearGradient(
    listOf(EmeraldTeal, Color(0xFF0B5F6B))
)

val ObsidianGlowBrush = Brush.radialGradient(
    colors = listOf(Color(0x2624D6CE), Color.Transparent)
)
