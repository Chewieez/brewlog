package com.brewlog.app.ui

import androidx.compose.foundation.background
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
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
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
      contentPadding = PaddingValues(top = 22.dp, bottom = 36.dp, start = 12.dp, end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item(key = "hero_header") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .shrinkOnTopExit(this, pivotY = 0.7f)
            .padding(top = 2.dp, bottom = 2.dp),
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
            text = "${formatWatchWeight(recipe.coffeeDoseGrams, weightUnit)} dose • ${formatWatchWeight(recipe.waterAmountGrams, weightUnit)} water",
            modifier = Modifier.padding(horizontal = 8.dp),
            color = BrewLogWearColors.ForegroundSecondary,
            style = BrewLogWearColors.TimerNumeralStyle.copy(
              fontSize = 13.sp,
              lineHeight = 16.sp,
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      item(key = "start_brew_button") {
        Button(
          onClick = onStartBrew,
          modifier = Modifier
            .fillMaxWidth(0.68f)
            .height(40.dp)
            .transformedHeight(this, transformationSpec),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = BrewLogWearColors.Accent,
            contentColor = BrewLogWearColors.Canvas,
          ),
          transformation = SurfaceTransformation(transformationSpec),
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

      item(key = "spec_ratio") {
        SpecRow(
          label = "Ratio",
          value = "1:${String.format(Locale.US, "%.1f", recipe.ratio)}",
          modifier = Modifier.transformedHeight(this, transformationSpec),
          transformation = SurfaceTransformation(transformationSpec),
        )
      }
      item(key = "spec_temp") {
        SpecRow(
          label = "Temp",
          value = formatWatchTemperature(recipe.waterTempCelsius, temperatureUnit),
          modifier = Modifier.transformedHeight(this, transformationSpec),
          transformation = SurfaceTransformation(transformationSpec),
        )
      }
      item(key = "spec_grind") {
        SpecRow(
          label = "Grind",
          value = recipe.grindSize,
          modifier = Modifier.transformedHeight(this, transformationSpec),
          transformation = SurfaceTransformation(transformationSpec),
        )
      }
      item(key = "spec_stages") {
        SpecRow(
          label = "Stages",
          value = "${recipe.stages.size}",
          modifier = Modifier.transformedHeight(this, transformationSpec),
          transformation = SurfaceTransformation(transformationSpec),
        )
      }

      if (recipe.stages.isNotEmpty()) {
        item(key = "stages_header") {
          ListSubHeader(
            modifier = Modifier
              .fillMaxWidth()
              .transformedHeight(this, transformationSpec),
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            transformation = SurfaceTransformation(transformationSpec),
          ) {
            Text(
              text = "Stages",
              color = BrewLogWearColors.Accent,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = 0.8.sp,
            )
          }
        }

        items(recipe.stages, key = { it.id }) { stage ->
          TransformingSurfaceBox(
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier
              .fillMaxWidth()
              .transformedHeight(this, transformationSpec),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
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
                  color = BrewLogWearColors.ForegroundSecondary,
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
}

@Composable
private fun SpecRow(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  transformation: SurfaceTransformation,
) {
  TransformingSurfaceBox(
    transformation = transformation,
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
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
}
