package com.brewlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.brewlog.app.theme.BrewLogWearColors

@Composable
fun SettingsScreen(
  hapticsEnabled: Boolean,
  onToggleHaptics: (Boolean) -> Unit,
) {
  val listState = rememberTransformingLazyColumnState()
  val transformationSpec = rememberTransformationSpec()

  ScreenScaffold(
    scrollState = listState,
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.Canvas),
  ) {
    TransformingLazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .background(BrewLogWearColors.Canvas),
      contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp, start = 14.dp, end = 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "settings_header") {
        ListSubHeader(
          modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec),
          contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
          transformation = SurfaceTransformation(transformationSpec),
        ) {
          Text(
            text = "Settings",
            color = BrewLogWearColors.Accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
          )
        }
      }

      item(key = "toggle_haptics") {
        SwitchButton(
          checked = hapticsEnabled,
          onCheckedChange = onToggleHaptics,
          modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec),
          transformation = SurfaceTransformation(transformationSpec),
          colors = SwitchButtonDefaults.switchButtonColors(
            checkedContainerColor = BrewLogWearColors.Panel,
            checkedContentColor = BrewLogWearColors.Foreground,
            checkedSecondaryContentColor = BrewLogWearColors.Accent,
            checkedTrackColor = BrewLogWearColors.Accent,
            checkedThumbColor = BrewLogWearColors.Foreground,
            checkedThumbIconColor = BrewLogWearColors.Accent,
            uncheckedContainerColor = BrewLogWearColors.Panel,
            uncheckedContentColor = BrewLogWearColors.ForegroundSecondary,
            uncheckedSecondaryContentColor = BrewLogWearColors.ForegroundSecondary,
            uncheckedTrackColor = BrewLogWearColors.PanelBorder,
            uncheckedThumbColor = BrewLogWearColors.ForegroundSecondary,
          ),
          secondaryLabel = {
            Text(
              text = if (hapticsEnabled) "On" else "Off",
              fontSize = 11.sp,
            )
          },
        ) {
          Text(
            text = "Haptics",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}
