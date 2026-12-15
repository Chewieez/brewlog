package com.brewlog.app.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

object BrewLogWearColors {
  val Canvas = Color(0xFF0E0D0C)
  val AmbientCanvas = Color(0xFF000000)
  val Panel = Color(0xFF171513)
  val PanelBorder = Color(0xFF292524)
  val Accent = Color(0xFFD97736)
  val AmbientAccent = Color(0xFF8A522B)
  val Foreground = Color(0xFFF5F0EB)
  val ForegroundSecondary = Color(0xFFA8A29E)
  val ForegroundMuted = Color(0xFF78716C)
  val StatusSuccess = Color(0xFF22C55E)
  val StatusDestructive = Color(0xFFEF4444)

  val TimerNumeralStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.Bold,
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
    content = content,
  )
}
