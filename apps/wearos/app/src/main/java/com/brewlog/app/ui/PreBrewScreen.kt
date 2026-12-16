package com.brewlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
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
  val scrollState = rememberScrollState()

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.Canvas),
  ) {
    val viewportHeight = maxHeight

    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = viewportHeight)
          .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = "${formatBrewMethodLabel(recipe.brewMethod)} • ${formatTimerClock(recipe.totalTimeSeconds)}",
          color = BrewLogWearColors.ForegroundSecondary,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = recipe.name,
          color = BrewLogWearColors.Foreground,
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "${formatWatchWeight(recipe.coffeeDoseGrams, weightUnit)} -> ${formatWatchWeight(recipe.waterAmountGrams, weightUnit)}",
          color = BrewLogWearColors.Accent,
          style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 14.sp),
          maxLines = 1,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = onStartBrew,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(
            containerColor = BrewLogWearColors.Accent,
            contentColor = BrewLogWearColors.Canvas,
          ),
        ) {
          Text(
            text = "Start Brew",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SpecRow(label = "Ratio", value = "1:${String.format(Locale.US, "%.1f", recipe.ratio)}")
        SpecRow(
          label = "Temp",
          value = formatWatchTemperature(recipe.waterTempCelsius, temperatureUnit),
        )
        SpecRow(label = "Grind", value = recipe.grindSize)
        SpecRow(label = "Stages", value = "${recipe.stages.size}")

        if (recipe.stages.isNotEmpty()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Stages",
            color = BrewLogWearColors.ForegroundSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          )
          for (stage in recipe.stages) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(BrewLogWearColors.Panel, RoundedCornerShape(10.dp))
                .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stage.name,
                  color = BrewLogWearColors.Foreground,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = formatTimerClock(stage.startSecond),
                  color = BrewLogWearColors.ForegroundMuted,
                  style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 11.sp),
                )
              }
              Text(
                text = formatWatchWeight(stage.targetWaterWeightGrams, weightUnit),
                color = BrewLogWearColors.Accent,
                style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 12.sp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@Composable
private fun SpecRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(BrewLogWearColors.Panel, RoundedCornerShape(8.dp))
      .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(8.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      color = BrewLogWearColors.ForegroundSecondary,
      fontSize = 11.sp,
    )
    Text(
      text = value,
      color = BrewLogWearColors.Foreground,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
