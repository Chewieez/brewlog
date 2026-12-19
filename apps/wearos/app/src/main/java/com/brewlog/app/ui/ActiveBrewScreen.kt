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
import kotlin.math.cos
import kotlin.math.sin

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
      val clockFontSize = if (compactViewport) 36.sp else 44.sp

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
          WatchInstrumentBezelCanvas(
            mode = state.mode,
            stageProgress = state.stageProgress,
            totalProgress = state.totalProgress,
            elapsedSeconds = state.elapsedSeconds,
          )

          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(
                start = 18.dp,
                end = 18.dp,
                top = if (compactViewport) 18.dp else 22.dp,
                bottom = if (compactViewport) 10.dp else 14.dp,
              ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            val stageCaption = if (state.mode == WatchBrewMode.RECIPE) {
              val totalStages = maxOf(1, state.recipe.stages.size)
              val stageName = state.currentStage?.name ?: state.recipe.name
              "${state.currentStageIndex + 1}/$totalStages • $stageName"
            } else {
              "FREE BREW"
            }

            Text(
              text = stageCaption,
              color = if (state.mode == WatchBrewMode.FREE_BREW) {
                BrewLogWearColors.Accent
              } else {
                BrewLogWearColors.ForegroundSecondary
              },
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = if (state.mode == WatchBrewMode.FREE_BREW) 1.4.sp else 0.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )

            Text(
              text = formatTimerClock(displaySeconds),
              color = BrewLogWearColors.Foreground,
              style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = clockFontSize),
              maxLines = 1,
            )

            val targetWaterText = if (state.mode == WatchBrewMode.RECIPE) {
              val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
              "-> ${formatWatchWeight(targetGrams, state.weightUnit)}"
            } else if (state.splits.isNotEmpty()) {
              val lastSplit = state.splits.last()
              val splitWord = if (state.splits.size == 1) "split" else "splits"
              "${state.splits.size} $splitWord • +${formatTimerClock(lastSplit.intervalSeconds)}"
            } else {
              "0 splits"
            }

            Text(
              text = targetWaterText,
              color = if (state.mode == WatchBrewMode.RECIPE) {
                BrewLogWearColors.Accent
              } else {
                BrewLogWearColors.ForegroundSecondary
              },
              style = BrewLogWearColors.TimerNumeralStyle.copy(
                fontSize = if (state.mode == WatchBrewMode.RECIPE) 16.sp else 12.sp,
                fontWeight = if (state.mode == WatchBrewMode.RECIPE) FontWeight.Bold else FontWeight.Medium,
              ),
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
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center,
                )
              }
            }

            Spacer(modifier = Modifier.height(if (compactViewport) 6.dp else 8.dp))

            if (state.mode == WatchBrewMode.RECIPE) {
              Button(
                onClick = onPauseResume,
                modifier = Modifier
                  .fillMaxWidth(0.76f)
                  .height(40.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = BrewLogWearColors.Accent,
                  contentColor = BrewLogWearColors.Canvas,
                ),
              ) {
                Text(
                  text = if (state.isRunning) "Pause" else "Resume",
                  modifier = Modifier.fillMaxWidth(),
                  textAlign = TextAlign.Center,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                )
              }
            } else {
              Button(
                onClick = onPauseResume,
                modifier = Modifier
                  .fillMaxWidth(0.76f)
                  .height(if (compactViewport) 38.dp else 42.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = BrewLogWearColors.Accent,
                  contentColor = BrewLogWearColors.Canvas,
                ),
              ) {
                Text(
                  text = if (state.isRunning) "Pause" else "Resume",
                  modifier = Modifier.fillMaxWidth(),
                  textAlign = TextAlign.Center,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  maxLines = 1,
                )
              }
              Spacer(modifier = Modifier.height(5.dp))
              if (state.isRunning) {
                Button(
                  onClick = onSplit,
                  modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .height(34.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = BrewLogWearColors.Panel,
                    contentColor = BrewLogWearColors.Foreground,
                  ),
                  border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
                ) {
                  Text(
                    text = "Split",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                  )
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth(if (compactViewport) 0.68f else 0.76f),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Button(
                    onClick = onSplit,
                    modifier = Modifier
                      .weight(1f)
                      .height(34.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = BrewLogWearColors.Panel,
                      contentColor = BrewLogWearColors.Foreground,
                    ),
                    border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
                  ) {
                    Text(
                      text = "Split",
                      modifier = Modifier.fillMaxWidth(),
                      textAlign = TextAlign.Center,
                      fontWeight = FontWeight.SemiBold,
                      fontSize = 12.sp,
                      maxLines = 1,
                    )
                  }
                  Button(
                    onClick = onFinish,
                    modifier = Modifier
                      .weight(1f)
                      .height(34.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = BrewLogWearColors.SuccessSurface,
                      contentColor = BrewLogWearColors.StatusSuccess,
                    ),
                    border = BorderStroke(1.dp, BrewLogWearColors.StatusSuccess),
                  ) {
                    Text(
                      text = "Finish",
                      modifier = Modifier.fillMaxWidth(),
                      textAlign = TextAlign.Center,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
              modifier = Modifier.fillMaxWidth(),
              textAlign = TextAlign.Center,
              fontWeight = FontWeight.SemiBold,
              fontSize = 14.sp,
            )
          }

          SwitchButton(
            checked = hapticsEnabled,
            onCheckedChange = onToggleHaptics,
            modifier = Modifier.fillMaxWidth(),
            colors = SwitchButtonDefaults.switchButtonColors(
              checkedContainerColor = BrewLogWearColors.Panel,
              checkedContentColor = BrewLogWearColors.Foreground,
              checkedSecondaryContentColor = BrewLogWearColors.Accent,
              checkedTrackColor = BrewLogWearColors.Accent,
              checkedThumbColor = BrewLogWearColors.Foreground,
              checkedThumbIconColor = BrewLogWearColors.Accent,
              uncheckedContainerColor = BrewLogWearColors.Panel,
              uncheckedContentColor = BrewLogWearColors.ForegroundSecondary,
              uncheckedSecondaryContentColor = BrewLogWearColors.ForegroundMuted,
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

          if (state.mode == WatchBrewMode.FREE_BREW && state.splits.isNotEmpty()) {
            Text(
              text = "Splits",
              modifier = Modifier.padding(top = 4.dp, start = 2.dp),
              color = BrewLogWearColors.Accent,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              letterSpacing = 0.8.sp,
            )
            for ((index, split) in state.splits.withIndex()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(BrewLogWearColors.Panel, RoundedCornerShape(10.dp))
                  .border(1.dp, BrewLogWearColors.PanelBorder, RoundedCornerShape(10.dp))
                  .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "#${index + 1}",
                  color = BrewLogWearColors.ForegroundSecondary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = formatTimerClock(split.second),
                  color = BrewLogWearColors.Foreground,
                  style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 12.sp),
                )
                Text(
                  text = "+${formatTimerClock(split.intervalSeconds)}",
                  color = BrewLogWearColors.Accent,
                  style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 12.sp),
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(22.dp))
        }
      }
    }
  }
}

@Composable
private fun WatchInstrumentBezelCanvas(
  mode: WatchBrewMode,
  stageProgress: Float,
  totalProgress: Float,
  elapsedSeconds: Int,
) {
  Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
    val strokePx = 4.5.dp.toPx()
    val inset = strokePx / 2f
    val arcSize = Size(size.width - strokePx, size.height - strokePx)
    val topLeft = Offset(inset, inset)

    // Subtle 60-tick watchmaker perimeter inside the arc
    val center = Offset(size.width / 2f, size.height / 2f)
    val outerTickRadius = (minOf(size.width, size.height) / 2f) - strokePx - 4.dp.toPx()
    for (tick in 0 until 60) {
      val isMajor = tick % 5 == 0
      val angleRad = Math.toRadians((tick * 6.0) - 90.0)
      val tickLen = if (isMajor) 5.dp.toPx() else 2.5.dp.toPx()
      val innerRadius = (outerTickRadius - tickLen).coerceAtLeast(1f)
      val start = Offset(
        center.x + (innerRadius * cos(angleRad)).toFloat(),
        center.y + (innerRadius * sin(angleRad)).toFloat(),
      )
      val end = Offset(
        center.x + (outerTickRadius * cos(angleRad)).toFloat(),
        center.y + (outerTickRadius * sin(angleRad)).toFloat(),
      )
      drawLine(
        color = if (isMajor) BrewLogWearColors.ForegroundMuted.copy(alpha = 0.55f) else BrewLogWearColors.PanelBorder,
        start = start,
        end = end,
        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }

    drawArc(
      color = BrewLogWearColors.Panel,
      startAngle = -90f,
      sweepAngle = 360f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )

    val primarySweep = if (mode == WatchBrewMode.RECIPE) {
      360f * stageProgress.coerceIn(0f, 1f)
    } else {
      val secInMinute = elapsedSeconds % 60
      if (elapsedSeconds > 0 && secInMinute == 0) 360f else (secInMinute / 60f) * 360f
    }

    drawArc(
      color = BrewLogWearColors.Accent,
      startAngle = -90f,
      sweepAngle = primarySweep,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )

    if (mode == WatchBrewMode.RECIPE) {
      val innerOffset = strokePx + 11.dp.toPx()
      val innerStroke = 2.dp.toPx()
      val innerSize = Size(
        (size.width - innerOffset * 2f).coerceAtLeast(1f),
        (size.height - innerOffset * 2f).coerceAtLeast(1f),
      )
      drawArc(
        color = BrewLogWearColors.ForegroundMuted.copy(alpha = 0.45f),
        startAngle = -90f,
        sweepAngle = 360f * totalProgress.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(innerOffset, innerOffset),
        size = innerSize,
        style = Stroke(width = innerStroke, cap = StrokeCap.Round),
      )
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
    Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
      val strokePx = 2.5.dp.toPx()
      val inset = strokePx / 2f
      val arcSize = Size(size.width - strokePx, size.height - strokePx)
      val sweep = if (state.mode == WatchBrewMode.RECIPE) {
        360f * state.stageProgress.coerceIn(0f, 1f)
      } else {
        val secInMinute = state.elapsedSeconds % 60
        if (state.elapsedSeconds > 0 && secInMinute == 0) 360f else (secInMinute / 60f) * 360f
      }
      drawArc(
        color = BrewLogWearColors.AmbientAccent,
        startAngle = -90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }

    Column(
      modifier = Modifier.padding(horizontal = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      val stageText = if (state.mode == WatchBrewMode.RECIPE) {
        state.currentStage?.name ?: state.recipe.name
      } else {
        "FREE BREW"
      }
      Text(
        text = stageText,
        color = BrewLogWearColors.ForegroundSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = formatTimerClock(displaySeconds),
        color = BrewLogWearColors.Foreground,
        style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 40.sp),
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(4.dp))
      val targetText = if (state.mode == WatchBrewMode.RECIPE) {
        val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
        "-> ${formatWatchWeight(targetGrams, state.weightUnit)}"
      } else {
        val splitWord = if (state.splits.size == 1) "split" else "splits"
        "${state.splits.size} $splitWord"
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
