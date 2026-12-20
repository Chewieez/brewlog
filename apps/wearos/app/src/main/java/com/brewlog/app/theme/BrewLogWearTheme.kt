package com.brewlog.app.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import com.brewlog.app.R

object BrewLogWearColors {
  val Canvas = Color(0xFF0E0D0C)
  val AmbientCanvas = Color(0xFF000000)
  val Panel = Color(0xFF171513)
  val PanelElevated = Color(0xFF201C19)
  val PanelBorder = Color(0xFF2E2925)
  val Accent = Color(0xFFD97736)
  val AccentSurface = Color(0xFF261A12)
  val AmbientAccent = Color(0xFFB87042)
  val Foreground = Color(0xFFF5F0EB)
  val ForegroundSecondary = Color(0xFFA8A29E)
  val ForegroundMuted = Color(0xFF78716C)
  val StatusSuccess = Color(0xFF22C55E)
  val SuccessSurface = Color(0xFF14241A)
  val StatusDestructive = Color(0xFFEF4444)

  val OutfitFontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
  )

  val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
  )

  val TimerNumeralStyle = TextStyle(
    fontFamily = OutfitFontFamily,
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.Normal,
  )
}

private val BrewLogWearTypography = Typography().let { base ->
  base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    displayMedium = base.displayMedium.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    displaySmall = base.displaySmall.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    titleLarge = base.titleLarge.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    titleMedium = base.titleMedium.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    titleSmall = base.titleSmall.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    labelLarge = base.labelLarge.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    labelMedium = base.labelMedium.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    labelSmall = base.labelSmall.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    bodyLarge = base.bodyLarge.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    bodyMedium = base.bodyMedium.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    bodySmall = base.bodySmall.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    bodyExtraSmall = base.bodyExtraSmall.copy(fontFamily = BrewLogWearColors.OutfitFontFamily),
    numeralExtraLarge = base.numeralExtraLarge.copy(
      fontFamily = BrewLogWearColors.OutfitFontFamily,
      fontFeatureSettings = "tnum",
      fontWeight = FontWeight.Normal,
    ),
    numeralLarge = base.numeralLarge.copy(
      fontFamily = BrewLogWearColors.OutfitFontFamily,
      fontFeatureSettings = "tnum",
      fontWeight = FontWeight.Normal,
    ),
    numeralMedium = base.numeralMedium.copy(
      fontFamily = BrewLogWearColors.OutfitFontFamily,
      fontFeatureSettings = "tnum",
      fontWeight = FontWeight.Normal,
    ),
    numeralSmall = base.numeralSmall.copy(
      fontFamily = BrewLogWearColors.OutfitFontFamily,
      fontFeatureSettings = "tnum",
      fontWeight = FontWeight.Normal,
    ),
    numeralExtraSmall = base.numeralExtraSmall.copy(
      fontFamily = BrewLogWearColors.OutfitFontFamily,
      fontFeatureSettings = "tnum",
      fontWeight = FontWeight.Normal,
    ),
  )
}

private val BrewLogWearColorScheme = ColorScheme(
  primary = BrewLogWearColors.Accent,
  onPrimary = BrewLogWearColors.Canvas,
  primaryContainer = BrewLogWearColors.Panel,
  onPrimaryContainer = BrewLogWearColors.Foreground,
  secondary = BrewLogWearColors.Panel,
  onSecondary = BrewLogWearColors.Foreground,
  secondaryContainer = BrewLogWearColors.Panel,
  onSecondaryContainer = BrewLogWearColors.ForegroundSecondary,
  tertiary = BrewLogWearColors.StatusSuccess,
  onTertiary = BrewLogWearColors.Canvas,
  background = BrewLogWearColors.Canvas,
  onBackground = BrewLogWearColors.Foreground,
  surfaceContainer = BrewLogWearColors.Panel,
  surfaceContainerLow = BrewLogWearColors.Canvas,
  surfaceContainerHigh = BrewLogWearColors.PanelBorder,
  onSurface = BrewLogWearColors.Foreground,
  onSurfaceVariant = BrewLogWearColors.ForegroundSecondary,
  outline = BrewLogWearColors.PanelBorder,
  outlineVariant = BrewLogWearColors.ForegroundMuted,
  error = BrewLogWearColors.StatusDestructive,
  onError = BrewLogWearColors.Foreground,
)

@Composable
fun BrewLogWearTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = BrewLogWearColorScheme,
    typography = BrewLogWearTypography,
    content = content,
  )
}
