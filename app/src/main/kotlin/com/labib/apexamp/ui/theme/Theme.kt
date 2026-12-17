package com.labib.apexamp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ApexAmpSkin(val label: String) {
  OBSIDIAN("Obsidian"),
  AMOLED("AMOLED"),
}

val LocalApexAccent = staticCompositionLocalOf { AudiophileCyan }
val LocalApexSkin = staticCompositionLocalOf { ApexAmpSkin.OBSIDIAN }

@Composable
fun ApexAmpTheme(
  skin: ApexAmpSkin = ApexAmpSkin.OBSIDIAN,
  accentColor: Color = AudiophileCyan,
  content: @Composable () -> Unit,
) {
  val bg = if (skin == ApexAmpSkin.AMOLED) AmoledBlack else ObsidianBg
  val surface = if (skin == ApexAmpSkin.AMOLED) Color(0xFF07090C) else ObsidianSurface
  val surfaceVariant = if (skin == ApexAmpSkin.AMOLED) Color(0xFF11151D) else ObsidianCard

  val scheme = darkColorScheme(
    primary = accentColor,
    onPrimary = AmoledBlack,
    primaryContainer = accentColor.copy(alpha = 0.20f),
    onPrimaryContainer = TextPrimary,
    secondary = VuAmber,
    onSecondary = AmoledBlack,
    secondaryContainer = surfaceVariant,
    onSecondaryContainer = TextPrimary,
    tertiary = EqMint,
    background = bg,
    onBackground = TextPrimary,
    surface = surface,
    onSurface = TextPrimary,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorder,
  )

  CompositionLocalProvider(
    LocalApexAccent provides accentColor,
    LocalApexSkin provides skin,
  ) {
    MaterialTheme(
      colorScheme = scheme,
      typography = Typography,
      content = content,
    )
  }
}
