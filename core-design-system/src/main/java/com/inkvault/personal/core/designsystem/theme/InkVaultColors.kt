package com.inkvault.personal.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class InkVaultExtendedColors(
  val goldAccent: Color,
  val goldSubtle: Color,
  val hairlineDivider: Color,
  val elevatedCard: Color,
  val mutedInk: Color,
  val successSage: Color,
  val warningAmber: Color,
)

// Luxury Minimal Dark (Charcoal Black + Antique Gold)
val ObsidianBg = Color(0xFF0E0E11)
val DeepOnyxSurface = Color(0xFF15161A)
val ElevatedOnyxSurface = Color(0xFF1E2026)
val WarmParchmentInk = Color(0xFFF2EFE9)
val MutedSlateInk = Color(0xFF9E9A93)
val AntiqueGold = Color(0xFFC8A252)
val SoftChampagne = Color(0xFFE3C888)
val DeepGoldContainer = Color(0xFF332812)
val DarkHairline = Color(0xFF2B2D35)

// Luxury Minimal Light (Warm Ivory + Burnished Gold)
val WarmIvoryBg = Color(0xFFFAF7F0)
val SoftCreamSurface = Color(0xFFF2ECE0)
val ElevatedIvorySurface = Color(0xFFFFFFFF)
val DeepCharcoalInk = Color(0xFF1A1917)
val WarmTaupeInk = Color(0xFF6E6960)
val BurnishedGold = Color(0xFF9E7828)
val LightGoldContainer = Color(0xFFEDE1C4)
val LightHairline = Color(0xFFE2DACB)

// Reader Sepia (Aged Vellum + Espresso Ink)
val AgedVellumBg = Color(0xFFF1E5CC)
val WarmVellumSurface = Color(0xFFE8D8B8)
val EspressoInk = Color(0xFF2E2418)
val MutedSepiaInk = Color(0xFF6C5B47)
val MutedBronze = Color(0xFF8A6520)
val SepiaHairline = Color(0xFFD6C29D)

val InkVaultDarkColorScheme =
  darkColorScheme(
    primary = AntiqueGold,
    onPrimary = ObsidianBg,
    primaryContainer = DeepGoldContainer,
    onPrimaryContainer = SoftChampagne,
    secondary = SoftChampagne,
    onSecondary = ObsidianBg,
    secondaryContainer = ElevatedOnyxSurface,
    onSecondaryContainer = WarmParchmentInk,
    tertiary = Color(0xFF8D9F87),
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = WarmParchmentInk,
    surface = DeepOnyxSurface,
    onSurface = WarmParchmentInk,
    surfaceVariant = ElevatedOnyxSurface,
    onSurfaceVariant = MutedSlateInk,
    outline = DarkHairline,
    outlineVariant = Color(0xFF22242B),
    error = Color(0xFFCF6679),
    onError = ObsidianBg,
  )

val InkVaultLightColorScheme =
  lightColorScheme(
    primary = BurnishedGold,
    onPrimary = WarmIvoryBg,
    primaryContainer = LightGoldContainer,
    onPrimaryContainer = Color(0xFF2E2105),
    secondary = Color(0xFF5A5347),
    onSecondary = WarmIvoryBg,
    secondaryContainer = SoftCreamSurface,
    onSecondaryContainer = DeepCharcoalInk,
    tertiary = Color(0xFF4B634E),
    onTertiary = WarmIvoryBg,
    background = WarmIvoryBg,
    onBackground = DeepCharcoalInk,
    surface = SoftCreamSurface,
    onSurface = DeepCharcoalInk,
    surfaceVariant = ElevatedIvorySurface,
    onSurfaceVariant = WarmTaupeInk,
    outline = LightHairline,
    outlineVariant = Color(0xFFEAE3D5),
    error = Color(0xFFB3261E),
    onError = WarmIvoryBg,
  )

val InkVaultSepiaColorScheme =
  lightColorScheme(
    primary = MutedBronze,
    onPrimary = AgedVellumBg,
    primaryContainer = Color(0xFFE1CFA8),
    onPrimaryContainer = EspressoInk,
    secondary = MutedSepiaInk,
    onSecondary = AgedVellumBg,
    secondaryContainer = WarmVellumSurface,
    onSecondaryContainer = EspressoInk,
    background = AgedVellumBg,
    onBackground = EspressoInk,
    surface = WarmVellumSurface,
    onSurface = EspressoInk,
    surfaceVariant = Color(0xFFF6ECD8),
    onSurfaceVariant = MutedSepiaInk,
    outline = SepiaHairline,
    outlineVariant = Color(0xFFDFCEAC),
    error = Color(0xFF9E2A2B),
    onError = AgedVellumBg,
  )

val DarkExtendedColors =
  InkVaultExtendedColors(
    goldAccent = AntiqueGold,
    goldSubtle = SoftChampagne.copy(alpha = 0.22f),
    hairlineDivider = DarkHairline,
    elevatedCard = ElevatedOnyxSurface,
    mutedInk = MutedSlateInk,
    successSage = Color(0xFF7FA886),
    warningAmber = Color(0xFFD9A441),
  )

val LightExtendedColors =
  InkVaultExtendedColors(
    goldAccent = BurnishedGold,
    goldSubtle = BurnishedGold.copy(alpha = 0.14f),
    hairlineDivider = LightHairline,
    elevatedCard = ElevatedIvorySurface,
    mutedInk = WarmTaupeInk,
    successSage = Color(0xFF3E6B48),
    warningAmber = Color(0xFFB87D14),
  )

val SepiaExtendedColors =
  InkVaultExtendedColors(
    goldAccent = MutedBronze,
    goldSubtle = MutedBronze.copy(alpha = 0.16f),
    hairlineDivider = SepiaHairline,
    elevatedCard = Color(0xFFF6ECD8),
    mutedInk = MutedSepiaInk,
    successSage = Color(0xFF4B6B46),
    warningAmber = Color(0xFFA66B14),
  )
