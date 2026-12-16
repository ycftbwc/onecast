package com.onecast.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val CrimsonPrimary = Color(0xFFFF4D6A)
val CrimsonContainer = Color(0xFFE1002D)
val CrimsonDark = Color(0xFFB30022)
val ObsidianGround = Color(0xFF0F0F12)
val AmoledBlack = Color(0xFF000000)
val SurfaceLow = Color(0xFF18181D)
val SurfaceContainer = Color(0xFF212128)
val SurfaceHigh = Color(0xFF2B2B33)
val SurfaceHighest = Color(0xFF34343E)
val CrispWhite = Color(0xFFF5F5F7)
val MutedGray = Color(0xFFA8A8B3)
val OutlineGray = Color(0xFF7D7D8A)
val OutlineHairline = Color(0xFF2E2E37)
val TertiaryIce = Color(0xFF7BD1FB)

val OneCastDarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color(0xFF200005),
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = Color.White,
    secondary = CrispWhite,
    onSecondary = ObsidianGround,
    secondaryContainer = SurfaceHigh,
    onSecondaryContainer = CrispWhite,
    tertiary = TertiaryIce,
    onTertiary = Color(0xFF003548),
    background = ObsidianGround,
    onBackground = CrispWhite,
    surface = ObsidianGround,
    onSurface = CrispWhite,
    surfaceContainerLowest = Color(0xFF141418),
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = MutedGray,
    outline = OutlineGray,
    outlineVariant = OutlineHairline,
    inverseSurface = CrispWhite,
    inverseOnSurface = ObsidianGround,
)

val OneCastAmoledColorScheme = OneCastDarkColorScheme.copy(
    background = AmoledBlack,
    surface = AmoledBlack,
    surfaceContainerLowest = Color(0xFF08080A),
    surfaceContainerLow = Color(0xFF101014),
)

val OneCastLightColorScheme = lightColorScheme(
    primary = CrimsonDark,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = Color(0xFFFFF2F1),
    secondary = Color(0xFF3F4946),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E3E0),
    onSecondaryContainer = Color(0xFF181C1B),
    tertiary = Color(0xFF005F7D),
    background = Color(0xFFF7F7F9),
    onBackground = Color(0xFF121216),
    surface = Color(0xFFF7F7F9),
    onSurface = Color(0xFF121216),
    surfaceContainerLow = Color(0xFFF1F1F4),
    surfaceContainer = Color(0xFFE8E8ED),
    surfaceContainerHigh = Color(0xFFDFDFE6),
    surfaceContainerHighest = Color(0xFFD5D5DE),
    onSurfaceVariant = Color(0xFF464652),
    outlineVariant = Color(0xFFC9C9D2),
)
