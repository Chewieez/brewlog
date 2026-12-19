package com.brewlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListAnchorType
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.brewlog.app.R
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchWeightUnit
import com.brewlog.app.model.formatBrewMethodLabel
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.model.formatWatchWeight
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.timer.BrewTimerUiState
import androidx.compose.foundation.Canvas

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
      anchorType = ScalingLazyListAnchorType.ItemStart,
      autoCentering = null,
      contentPadding = PaddingValues(top = 34.dp, bottom = 36.dp, start = 14.dp, end = 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "brand_header") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            painter = painterResource(id = R.drawable.ic_brewlog_status),
            contentDescription = null,
            tint = BrewLogWearColors.Accent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "BREWLOG",
            color = BrewLogWearColors.Foreground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
          )
        }
      }

      if (activeSession != null && !activeSession.isFinished) {
        val activeClock = if (activeSession.mode == WatchBrewMode.RECIPE &&
          activeSession.recipe.totalTimeSeconds > 0
        ) {
          formatTimerClock(activeSession.remainingSeconds)
        } else {
          formatTimerClock(activeSession.elapsedSeconds)
        }
        item(key = "active_brew_pill") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(BrewLogWearColors.Accent)
              .clickable(onClick = onOpenActiveBrew)
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Active Brew",
                color = BrewLogWearColors.Canvas,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
              Text(
                text = activeSession.recipe.name,
                color = BrewLogWearColors.Canvas.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = activeClock,
              color = BrewLogWearColors.Canvas,
              style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 16.sp),
              maxLines = 1,
            )
          }
        }
      }

      item(key = "free_brew_launcher") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(BrewLogWearColors.AccentSurface)
            .border(1.5.dp, BrewLogWearColors.Accent, RoundedCornerShape(20.dp))
            .clickable(onClick = onStartFreeBrew)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(30.dp)
              .clip(CircleShape)
              .background(BrewLogWearColors.Accent),
            contentAlignment = Alignment.Center,
          ) {
            Canvas(modifier = Modifier.size(12.dp)) {
              val path = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.12f)
                lineTo(size.width * 0.88f, size.height * 0.5f)
                lineTo(size.width * 0.22f, size.height * 0.88f)
                close()
              }
              drawPath(path, color = BrewLogWearColors.Canvas)
            }
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Free Brew",
              color = BrewLogWearColors.Foreground,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            Text(
              text = "Stopwatch & Splits",
              color = BrewLogWearColors.Accent,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (customRecipes.isNotEmpty()) {
        item(key = "header_saved_recipes") {
          SectionHeaderLabel("Saved Recipes")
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
          SectionHeaderLabel("Presets")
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
private fun SectionHeaderLabel(title: String) {
  Text(
    text = title,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp, start = 4.dp, bottom = 2.dp),
    color = BrewLogWearColors.Accent,
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
  )
}

@Composable
private fun RecipeListItem(
  recipe: WatchRecipe,
  weightUnit: WatchWeightUnit,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(BrewLogWearColors.Panel)
      .border(1.dp, BrewLogWearColors.PanelBorder, shape)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 11.dp),
  ) {
    Text(
      text = recipe.name,
      color = BrewLogWearColors.Foreground,
      fontSize = 15.sp,
      fontWeight = FontWeight.SemiBold,
      lineHeight = 18.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(BrewLogWearColors.AccentSurface)
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = formatBrewMethodLabel(recipe.brewMethod),
          color = BrewLogWearColors.Accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
      Text(
        text = "${formatTimerClock(recipe.totalTimeSeconds)} • " +
          "${formatWatchWeight(recipe.coffeeDoseGrams, weightUnit)}/" +
          formatWatchWeight(recipe.waterAmountGrams, weightUnit),
        color = BrewLogWearColors.ForegroundSecondary,
        style = BrewLogWearColors.TimerNumeralStyle.copy(
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
