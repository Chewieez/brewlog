package com.brewlog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.model.formatWatchWeight
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.timer.BrewTimerUiState

@Composable
fun ActiveBrewScreen(
  state: BrewTimerUiState,
  hapticsEnabled: Boolean,
  isAmbient: Boolean,
  onPauseResume: () -> Unit,
  onReset: () -> Unit,
  onSplit: () -> Unit,
  onFinish: () -> Unit,
  onToggleHaptics: (Boolean) -> Unit,
) {
  val displaySeconds = if (state.mode == WatchBrewMode.RECIPE && state.recipe.totalTimeSeconds > 0) {
    state.remainingSeconds
  } else {
    state.elapsedSeconds
  }

  if (isAmbient) {
    AmbientActiveBrewFace(
      state = state,
      displaySeconds = displaySeconds,
    )
    return
  }

  val scrollState = rememberScrollState()

  ScreenScaffold(
    scrollState = scrollState,
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.Canvas),
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(BrewLogWearColors.Canvas),
    ) {
      val viewportHeight = maxHeight
      val compactViewport = viewportHeight < 210.dp
      val clockFontSize = if (compactViewport) 28.sp else 34.sp

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(scrollState),
      ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(viewportHeight),
        contentAlignment = Alignment.Center,
      ) {
        if (state.mode == WatchBrewMode.RECIPE) {
          Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val strokePx = 5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
              color = BrewLogWearColors.Panel,
              startAngle = -90f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
              color = BrewLogWearColors.Accent,
              startAngle = -90f,
              sweepAngle = 360f * state.stageProgress.coerceIn(0f, 1f),
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            val innerOffset = strokePx + 4.dp.toPx()
            val innerStroke = 2.dp.toPx()
            val innerSize = Size(
              (size.width - innerOffset * 2f).coerceAtLeast(1f),
              (size.height - innerOffset * 2f).coerceAtLeast(1f),
            )
            drawArc(
              color = BrewLogWearColors.ForegroundMuted.copy(alpha = 0.4f),
              startAngle = -90f,
              sweepAngle = 360f * state.totalProgress.coerceIn(0f, 1f),
              useCenter = false,
              topLeft = Offset(innerOffset, innerOffset),
              size = innerSize,
              style = Stroke(width = innerStroke, cap = StrokeCap.Round),
            )
          }
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          val stageCaption = if (state.mode == WatchBrewMode.RECIPE) {
            val totalStages = maxOf(1, state.recipe.stages.size)
            val stageName = state.currentStage?.name ?: state.recipe.name
            "${state.currentStageIndex + 1}/$totalStages • $stageName"
          } else {
            "Free Brew"
          }

          Text(
            text = stageCaption,
            color = BrewLogWearColors.ForegroundSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(2.dp))

          Text(
            text = formatTimerClock(displaySeconds),
            color = BrewLogWearColors.Foreground,
            style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = clockFontSize),
            maxLines = 1,
          )

          val targetWaterText = if (state.mode == WatchBrewMode.RECIPE) {
            val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
            "-> ${formatWatchWeight(targetGrams, state.weightUnit)}"
          } else {
            "${state.splits.size} splits"
          }

          Text(
            text = targetWaterText,
            color = BrewLogWearColors.Accent,
            style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 14.sp),
            maxLines = 1,
          )

          if (state.mode == WatchBrewMode.RECIPE) {
            val nextText = state.nextStage?.let { "Next: ${it.name}" }
              ?: state.currentStage?.instruction
              ?: ""
            if (nextText.isNotEmpty()) {
              Text(
                text = nextText,
                color = BrewLogWearColors.ForegroundMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          if (state.mode == WatchBrewMode.RECIPE) {
            Button(
              onClick = onPauseResume,
              modifier = Modifier.fillMaxWidth(0.82f),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = BrewLogWearColors.Accent,
                contentColor = BrewLogWearColors.Canvas,
              ),
            ) {
              Text(
                text = if (state.isRunning) "Pause" else "Resume",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
              )
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Button(
                onClick = onSplit,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = BrewLogWearColors.Accent,
                  contentColor = BrewLogWearColors.Canvas,
                ),
              ) {
                Text(
                  text = "Split",
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  maxLines = 1,
                )
              }
              Button(
                onClick = onPauseResume,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = BrewLogWearColors.Panel,
                  contentColor = BrewLogWearColors.Foreground,
                ),
                border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
              ) {
                Text(
                  text = if (state.isRunning) "Pause" else "Resume",
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 12.sp,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (state.mode == WatchBrewMode.FREE_BREW) {
          Button(
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
              containerColor = BrewLogWearColors.StatusSuccess,
              contentColor = BrewLogWearColors.Canvas,
            ),
          ) {
            Text(
              text = "Finish",
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
          }
        }

        Button(
          onClick = onReset,
          modifier = Modifier.fillMaxWidth(),
          colors = ButtonDefaults.buttonColors(
            containerColor = BrewLogWearColors.Panel,
            contentColor = BrewLogWearColors.Foreground,
          ),
          border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
        ) {
          Text(
            text = "Reset",
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
          )
        }

        SwitchButton(
          checked = hapticsEnabled,
          onCheckedChange = onToggleHaptics,
          modifier = Modifier.fillMaxWidth(),
          colors = SwitchButtonDefaults.switchButtonColors(
            checkedContainerColor = BrewLogWearColors.Panel,
            checkedContentColor = BrewLogWearColors.Foreground,
            checkedThumbColor = BrewLogWearColors.Accent,
            uncheckedContainerColor = BrewLogWearColors.Panel,
            uncheckedContentColor = BrewLogWearColors.ForegroundSecondary,
          ),
        ) {
          Text(
            text = "Haptics",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
          )
        }

        if (state.mode == WatchBrewMode.FREE_BREW && state.splits.isNotEmpty()) {
          Text(
            text = "Splits",
            color = BrewLogWearColors.ForegroundSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          )
          for ((index, split) in state.splits.withIndex()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(BrewLogWearColors.Panel, RoundedCornerShape(8.dp))
                .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "#${index + 1}",
                color = BrewLogWearColors.ForegroundSecondary,
                fontSize = 11.sp,
              )
              Text(
                text = formatTimerClock(split.second),
                color = BrewLogWearColors.Foreground,
                style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 11.sp),
              )
              Text(
                text = "+${formatTimerClock(split.intervalSeconds)}",
                color = BrewLogWearColors.Accent,
                style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 11.sp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
    }
  }
}

@Composable
private fun AmbientActiveBrewFace(
  state: BrewTimerUiState,
  displaySeconds: Int,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.AmbientCanvas)
      .testTag("active_brew_ambient_root"),
    contentAlignment = Alignment.Center,
  ) {
    if (state.mode == WatchBrewMode.RECIPE) {
      Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
        val strokePx = 2.5.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
          color = BrewLogWearColors.AmbientAccent,
          startAngle = -90f,
          sweepAngle = 360f * state.stageProgress.coerceIn(0f, 1f),
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    Column(
      modifier = Modifier.padding(horizontal = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      val stageText = if (state.mode == WatchBrewMode.RECIPE) {
        state.currentStage?.name ?: state.recipe.name
      } else {
        "Free Brew"
      }
      Text(
        text = stageText,
        color = BrewLogWearColors.ForegroundSecondary,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = formatTimerClock(displaySeconds),
        color = BrewLogWearColors.Foreground,
        style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 34.sp),
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(4.dp))
      val targetText = if (state.mode == WatchBrewMode.RECIPE) {
        val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
        "-> ${formatWatchWeight(targetGrams, state.weightUnit)}"
      } else {
        "${state.splits.size} splits"
      }
      Text(
        text = targetText,
        color = BrewLogWearColors.AmbientAccent,
        style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 14.sp),
        maxLines = 1,
      )
    }
  }
}
