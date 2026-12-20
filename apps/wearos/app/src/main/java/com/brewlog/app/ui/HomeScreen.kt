package com.brewlog.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.brewlog.app.R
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
  onOpenSettings: () -> Unit,
) {
  val listState = rememberTransformingLazyColumnState()
  val transformationSpec = rememberTransformationSpec()
  val hasActiveSession = activeSession != null && !activeSession.isFinished
  var hadActiveSession by rememberSaveable { mutableStateOf(hasActiveSession) }

  LaunchedEffect(hasActiveSession) {
    if (hadActiveSession && !hasActiveSession) {
      listState.scrollToItem(0)
    }
    hadActiveSession = hasActiveSession
  }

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
        .background(BrewLogWearColors.Canvas)
        .testTag("home_list"),
      contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "brand_header") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .shrinkOnTopExit(this, pivotY = 0.6f)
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
        val activeClock = formatTimerClock(activeSession.elapsedSeconds)
        item(key = "active_brew_pill") {
          TransformingSurfaceBox(
            transformation = SurfaceTransformation(transformationSpec),
            containerColor = BrewLogWearColors.Accent,
            borderColor = BrewLogWearColors.Accent,
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            onClick = onOpenActiveBrew,
            modifier = Modifier
              .fillMaxWidth()
              .transformedHeight(this, transformationSpec),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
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
      }

      item(key = "free_brew_launcher") {
        TransformingSurfaceBox(
          transformation = SurfaceTransformation(transformationSpec),
          containerColor = BrewLogWearColors.AccentSurface,
          borderColor = BrewLogWearColors.Accent,
          shape = RoundedCornerShape(20.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          onClick = onStartFreeBrew,
          modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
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
      }

      if (customRecipes.isNotEmpty()) {
        item(key = "header_saved_recipes") {
          SectionHeaderLabel(
            title = "Saved Recipes",
            modifier = Modifier.transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
          )
        }

        items(customRecipes, key = { "custom_${it.id}" }) { recipe ->
          RecipeListItem(
            recipe = recipe,
            weightUnit = weightUnit,
            modifier = Modifier.transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
            onClick = { onSelectRecipe(recipe) },
          )
        }
      }

      if (presetRecipes.isNotEmpty()) {
        item(key = "header_presets") {
          SectionHeaderLabel(
            title = "Presets",
            modifier = Modifier.transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
          )
        }

        items(presetRecipes, key = { "preset_${it.id}" }) { recipe ->
          RecipeListItem(
            recipe = recipe,
            weightUnit = weightUnit,
            modifier = Modifier.transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
            onClick = { onSelectRecipe(recipe) },
          )
        }
      }

      item(key = "settings_entry") {
        TransformingSurfaceBox(
          transformation = SurfaceTransformation(transformationSpec),
          containerColor = BrewLogWearColors.Panel,
          borderColor = BrewLogWearColors.PanelBorder,
          shape = RoundedCornerShape(18.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          onClick = onOpenSettings,
          modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              painter = painterResource(id = R.drawable.ic_settings_gear),
              contentDescription = null,
              tint = BrewLogWearColors.ForegroundSecondary,
              modifier = Modifier
                .size(18.dp)
                .testTag("settings_gear_icon"),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Settings",
              color = BrewLogWearColors.Foreground,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SectionHeaderLabel(
  title: String,
  modifier: Modifier = Modifier,
  transformation: SurfaceTransformation,
) {
  ListSubHeader(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
    transformation = transformation,
  ) {
    Text(
      text = title,
      color = BrewLogWearColors.Accent,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      letterSpacing = 0.8.sp,
    )
  }
}

@Composable
private fun RecipeListItem(
  recipe: WatchRecipe,
  weightUnit: WatchWeightUnit,
  modifier: Modifier = Modifier,
  transformation: SurfaceTransformation,
  onClick: () -> Unit,
) {
  TransformingSurfaceBox(
    transformation = transformation,
    containerColor = BrewLogWearColors.Panel,
    borderColor = BrewLogWearColors.PanelBorder,
    shape = RoundedCornerShape(18.dp),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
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
}
