package com.netra.vpn.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NetraColors {
    val MidnightNavy = Color(0xFF0C2434)
    val ElectricBlue = Color(0xFF165DAA)
    val LimeGreen = Color(0xFFA0CE6F)
    val MintGreen = Color(0xFF72C18A)
    val Teal = Color(0xFF3AAD97)
    val SteelBlue = Color(0xFF344C64)
    val White = Color(0xFFFFFFFF)

    val DeepNavy = Color(0xFF071722)
    val SurfaceNavy = Color(0xFF102E40)
    val SurfaceNavyHigh = Color(0xFF183B50)
    val OnSurfaceMuted = Color(0xFFB8C7D1)
    val ErrorRed = Color(0xFFFF6B6B)
    val ErrorRedDark = Color(0xFFB3261E)

    val Connected = LimeGreen
    val Connecting = ElectricBlue
    val Disconnected = SteelBlue
    val Error = ErrorRed

    val BrandGradient = listOf(ElectricBlue, Teal, LimeGreen)

    fun brandBrush(): Brush = Brush.horizontalGradient(BrandGradient)

    val DarkColorScheme = darkColorScheme(
        primary = LimeGreen,
        onPrimary = MidnightNavy,
        primaryContainer = ElectricBlue,
        onPrimaryContainer = White,
        secondary = Teal,
        onSecondary = MidnightNavy,
        secondaryContainer = SteelBlue,
        onSecondaryContainer = White,
        tertiary = MintGreen,
        onTertiary = MidnightNavy,
        background = DeepNavy,
        onBackground = White,
        surface = MidnightNavy,
        onSurface = White,
        surfaceVariant = SurfaceNavy,
        onSurfaceVariant = OnSurfaceMuted,
        outline = SteelBlue,
        error = ErrorRed,
        onError = MidnightNavy,
    )

    val LightColorScheme = lightColorScheme(
        primary = ElectricBlue,
        onPrimary = White,
        primaryContainer = Color(0xFFD6E6F7),
        onPrimaryContainer = MidnightNavy,
        secondary = Teal,
        onSecondary = White,
        secondaryContainer = Color(0xFFD2F0E8),
        onSecondaryContainer = MidnightNavy,
        tertiary = MintGreen,
        onTertiary = MidnightNavy,
        background = Color(0xFFF5F8FA),
        onBackground = MidnightNavy,
        surface = White,
        onSurface = MidnightNavy,
        surfaceVariant = Color(0xFFE1EAF0),
        onSurfaceVariant = SteelBlue,
        outline = Color(0xFF8FA4B3),
        error = ErrorRedDark,
        onError = White,
    )
}
