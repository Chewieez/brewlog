package com.brewlog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchWeightUnit
import com.brewlog.app.model.formatBrewMethodLabel
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.model.formatWatchWeight
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.timer.BrewTimerUiState

@Composable
fun HomeScreen(
  customRecipes: List<WatchRecipe>,
  presetRecipes: List<WatchRecipe>,
  weightUnit: WatchWeightUnit,
  activeSession: BrewTimerUiState?,
  onOpenActiveBrew: () -> Unit,
  onStartFreeBrew: () -> Unit,
  onSelectRecipe: (WatchRecipe) -> Unit,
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
        .background(BrewLogWearColors.Canvas)
        .testTag("home_list"),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
      autoCentering = AutoCenteringParams(itemIndex = 0),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (activeSession != null && !activeSession.isFinished) {
        val activeClock = if (activeSession.mode == WatchBrewMode.RECIPE &&
          activeSession.recipe.totalTimeSeconds > 0
        ) {
          formatTimerClock(activeSession.remainingSeconds)
        } else {
          formatTimerClock(activeSession.elapsedSeconds)
        }
        item(key = "active_brew_pill") {
          Button(
            onClick = onOpenActiveBrew,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
              containerColor = BrewLogWearColors.Accent,
              contentColor = BrewLogWearColors.Canvas,
              secondaryContentColor = BrewLogWearColors.Canvas,
            ),
            secondaryLabel = {
              Text(
                text = "${activeSession.recipe.name} • $activeClock",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
          ) {
            Text(
              text = "Active Brew",
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
      }

      item(key = "free_brew_launcher") {
        Button(
          onClick = onStartFreeBrew,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(
            containerColor = BrewLogWearColors.Panel,
            contentColor = BrewLogWearColors.Foreground,
            secondaryContentColor = BrewLogWearColors.Accent,
          ),
          border = BorderStroke(1.dp, BrewLogWearColors.Accent),
          secondaryLabel = {
            Text(
              text = "Stopwatch & Splits",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
        ) {
          Text(
            text = "Free Brew",
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }

      if (customRecipes.isNotEmpty()) {
        item(key = "header_saved_recipes") {
          ListHeader {
            Text(
              text = "Saved Recipes",
              color = BrewLogWearColors.ForegroundSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }

        items(customRecipes, key = { "custom_${it.id}" }) { recipe ->
          RecipeListItem(
            recipe = recipe,
            weightUnit = weightUnit,
            onClick = { onSelectRecipe(recipe) },
          )
        }
      }

      if (presetRecipes.isNotEmpty()) {
        item(key = "header_presets") {
          ListHeader {
            Text(
              text = "Presets",
              color = BrewLogWearColors.ForegroundSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }

        items(presetRecipes, key = { "preset_${it.id}" }) { recipe ->
          RecipeListItem(
            recipe = recipe,
            weightUnit = weightUnit,
            onClick = { onSelectRecipe(recipe) },
          )
        }
      }
    }
  }
}

@Composable
private fun RecipeListItem(
  recipe: WatchRecipe,
  weightUnit: WatchWeightUnit,
  onClick: () -> Unit,
) {
  val summary = "${formatBrewMethodLabel(recipe.brewMethod)} • " +
    "${formatTimerClock(recipe.totalTimeSeconds)} • " +
    "${formatWatchWeight(recipe.coffeeDoseGrams, weightUnit)}/" +
    formatWatchWeight(recipe.waterAmountGrams, weightUnit)

  Button(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    colors = ButtonDefaults.buttonColors(
      containerColor = BrewLogWearColors.Panel,
      contentColor = BrewLogWearColors.Foreground,
      secondaryContentColor = BrewLogWearColors.ForegroundSecondary,
    ),
    border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
    secondaryLabel = {
      Text(
        text = summary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontSize = 11.sp,
      )
    },
  ) {
    Text(
      text = recipe.name,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium,
    )
  }
}
