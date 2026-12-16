package com.onecast.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val CrimsonPrimary = Color(0xFFFF4D6A)
val CrimsonContainer = Color(0xFFE1002D)
val CrimsonDark = Color(0xFFB30022)
val ObsidianGround = Color(0xFF0D0E12)
val AmoledBlack = Color(0xFF000000)
val SurfaceLow = Color(0xFF15171E)
val SurfaceContainer = Color(0xFF1E2029)
val SurfaceHigh = Color(0xFF282B36)
val SurfaceHighest = Color(0xFF333745)
val CrispWhite = Color(0xFFF5F5F7)
val MutedGray = Color(0xFFB0B2BE)
val OutlineGray = Color(0xFF7D7F8C)
val OutlineHairline = Color(0xFF2B2E3A)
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
    surfaceContainerLowest = Color(0xFF111319),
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
    surfaceContainerLowest = Color(0xFF07080A),
    surfaceContainerLow = Color(0xFF0F1014),
)

val OneCastLightColorScheme = lightColorScheme(
    primary = CrimsonDark,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = Color(0xFFFFF2F1),
    secondary = Color(0xFF2B3038),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E4EA),
    onSecondaryContainer = Color(0xFF15171E),
    tertiary = Color(0xFF005F7D),
    background = Color(0xFFF6F7FA),
    onBackground = Color(0xFF121318),
    surface = Color(0xFFF6F7FA),
    onSurface = Color(0xFF121318),
    surfaceContainerLow = Color(0xFFEDEFF4),
    surfaceContainer = Color(0xFFE5E7EE),
    surfaceContainerHigh = Color(0xFFDCE0E9),
    surfaceContainerHighest = Color(0xFFD2D6E2),
    onSurfaceVariant = Color(0xFF474956),
    outlineVariant = Color(0xFFC6C9D4),
)
