package com.brewlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListAnchorType
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchWeightUnit
import com.brewlog.app.model.formatBrewMethodLabel
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.model.formatWatchTemperature
import com.brewlog.app.model.formatWatchWeight
import com.brewlog.app.theme.BrewLogWearColors
import java.util.Locale

@Composable
fun PreBrewScreen(
  recipe: WatchRecipe,
  weightUnit: WatchWeightUnit,
  temperatureUnit: WatchTempUnit,
  onStartBrew: () -> Unit,
) {
  val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)

  ScreenScaffold(
    scrollState = listState,
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.Canvas),
  ) {
    ScalingLazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .background(BrewLogWearColors.Canvas),
      anchorType = ScalingLazyListAnchorType.ItemStart,
      autoCentering = null,
      contentPadding = PaddingValues(top = 22.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item(key = "pre_brew_hero") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${formatBrewMethodLabel(recipe.brewMethod)} • ${formatTimerClock(recipe.totalTimeSeconds)}",
            color = BrewLogWearColors.ForegroundSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = recipe.name,
            modifier = Modifier.padding(horizontal = 12.dp),
            color = BrewLogWearColors.Foreground,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "${formatWatchWeight(recipe.coffeeDoseGrams, weightUnit)} -> ${formatWatchWeight(recipe.waterAmountGrams, weightUnit)}",
            color = BrewLogWearColors.Accent,
            style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 16.sp),
            maxLines = 1,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Button(
            onClick = onStartBrew,
            modifier = Modifier
              .fillMaxWidth(0.68f)
              .height(40.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = BrewLogWearColors.Accent,
              contentColor = BrewLogWearColors.Canvas,
            ),
          ) {
            Text(
              text = "Start Brew",
              modifier = Modifier.fillMaxWidth(),
              textAlign = TextAlign.Center,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              maxLines = 1,
            )
          }
        }
      }

      item(key = "spec_ratio") {
        SpecRow(label = "Ratio", value = "1:${String.format(Locale.US, "%.1f", recipe.ratio)}")
      }
      item(key = "spec_temp") {
        SpecRow(
          label = "Temp",
          value = formatWatchTemperature(recipe.waterTempCelsius, temperatureUnit),
        )
      }
      item(key = "spec_grind") {
        SpecRow(label = "Grind", value = recipe.grindSize)
      }
      item(key = "spec_stages") {
        SpecRow(label = "Stages", value = "${recipe.stages.size}")
      }

      if (recipe.stages.isNotEmpty()) {
        item(key = "stages_header") {
          Text(
            text = "Stages",
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 6.dp, start = 4.dp, bottom = 2.dp),
            color = BrewLogWearColors.Accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
          )
        }

        items(recipe.stages, key = { it.id }) { stage ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(BrewLogWearColors.Panel, RoundedCornerShape(12.dp))
              .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stage.name,
                color = BrewLogWearColors.Foreground,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = formatTimerClock(stage.startSecond),
                color = BrewLogWearColors.ForegroundMuted,
                style = BrewLogWearColors.TimerNumeralStyle.copy(
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                ),
              )
            }
            Text(
              text = formatWatchWeight(stage.targetWaterWeightGrams, weightUnit),
              color = BrewLogWearColors.Accent,
              style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 13.sp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SpecRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(BrewLogWearColors.Panel, RoundedCornerShape(10.dp))
      .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(10.dp))
      .padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      color = BrewLogWearColors.ForegroundSecondary,
      fontSize = 12.sp,
    )
    Text(
      text = value,
      modifier = Modifier.weight(1f),
      color = BrewLogWearColors.Foreground,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.End,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
