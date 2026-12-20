package com.brewlog.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchStage
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.model.formatWatchWeight
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.timer.BrewTimerUiState
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ActiveBrewScreen(
  state: BrewTimerUiState,
  isAmbient: Boolean,
  onPauseResume: () -> Unit,
  onReset: () -> Unit,
  onSplit: () -> Unit,
  onFinish: () -> Unit,
) {
  val displaySeconds = state.elapsedSeconds

  if (isAmbient) {
    AmbientActiveBrewFace(
      state = state,
      displaySeconds = displaySeconds,
    )
    return
  }

  val listState = rememberTransformingLazyColumnState()
  val transformationSpec = rememberTransformationSpec()

  ScreenScaffold(
    scrollState = listState,
    timeText = {},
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
      val clockFontSize = if (compactViewport) 30.sp else 40.sp

      TransformingLazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "active_dial_hero") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(viewportHeight)
              .shrinkOnTopExit(this, pivotY = 0.82f),
            contentAlignment = Alignment.Center,
          ) {
          WatchInstrumentBezelCanvas(state = state)

          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(
                start = 20.dp,
                end = 20.dp,
                top = if (compactViewport) 6.dp else 14.dp,
                bottom = if (compactViewport) 6.dp else 16.dp,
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

            val dialFontPaddingStyle = TextStyle(
              platformStyle = PlatformTextStyle(includeFontPadding = false),
            )

            Text(
              text = stageCaption,
              modifier = Modifier.padding(horizontal = if (compactViewport) 38.dp else 28.dp),
              color = if (state.mode == WatchBrewMode.FREE_BREW) {
                BrewLogWearColors.Accent
              } else {
                BrewLogWearColors.ForegroundSecondary
              },
              style = dialFontPaddingStyle.copy(
                fontSize = if (compactViewport) 11.sp else 12.sp,
                lineHeight = if (compactViewport) 12.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = if (state.mode == WatchBrewMode.FREE_BREW) 1.4.sp else 0.sp,
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )

            if (compactViewport) {
              // Outfit's intrinsic font metrics measure ~38dp tall at 30sp even though the digits
              // are ~20.5dp tall; constrain the layout slot without clipping so top/bottom bezel
              // clearance matches the rendered glyphs.
              Box(
                modifier = Modifier.height(24.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = formatTimerClock(displaySeconds),
                  modifier = Modifier.wrapContentHeight(unbounded = true),
                  color = BrewLogWearColors.Foreground,
                  style = BrewLogWearColors.TimerNumeralStyle.copy(
                    fontSize = clockFontSize,
                    lineHeight = 28.sp,
                    lineHeightStyle = LineHeightStyle(
                      alignment = LineHeightStyle.Alignment.Center,
                      trim = LineHeightStyle.Trim.Both,
                    ),
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                  ),
                  maxLines = 1,
                )
              }
            } else {
              Text(
                text = formatTimerClock(displaySeconds),
                color = BrewLogWearColors.Foreground,
                style = BrewLogWearColors.TimerNumeralStyle.copy(
                  fontSize = clockFontSize,
                  lineHeight = 42.sp,
                  platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
              )
            }

            if (state.mode == WatchBrewMode.RECIPE) {
              val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
              val targetSecond = resolveGuidedStepTargetSecond(
                stage = state.currentStage,
                recipe = state.recipe,
                elapsedSeconds = displaySeconds,
                nextStage = state.nextStage,
              )
              Text(
                text = buildTargetReadoutAnnotatedString(
                  weightText = formatWatchWeight(targetGrams, state.weightUnit),
                  targetSecond = targetSecond,
                  valueColor = BrewLogWearColors.ForegroundSecondary,
                  separatorColor = BrewLogWearColors.Accent,
                ),
                style = BrewLogWearColors.TimerNumeralStyle.copy(
                  fontSize = if (compactViewport) 12.5.sp else 15.sp,
                  lineHeight = if (compactViewport) 14.sp else 18.sp,
                  platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
            } else {
              val freeSubtitle = if (state.splits.isNotEmpty()) {
                val lastSplit = state.splits.last()
                val splitWord = if (state.splits.size == 1) "split" else "splits"
                "${state.splits.size} $splitWord • +${formatTimerClock(lastSplit.intervalSeconds)}"
              } else {
                "0 splits"
              }
              Text(
                text = freeSubtitle,
                color = BrewLogWearColors.ForegroundSecondary,
                style = BrewLogWearColors.TimerNumeralStyle.copy(
                  fontSize = 12.sp,
                  lineHeight = 15.sp,
                  fontWeight = FontWeight.Medium,
                  platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
              )
            }

            if (state.mode == WatchBrewMode.RECIPE) {
              val nextText = state.nextStage?.let { "Next: ${it.name}" }
                ?: state.currentStage?.instruction
                ?: ""
              Box(
                modifier = Modifier.height(if (compactViewport) 12.dp else 13.dp),
                contentAlignment = Alignment.Center,
              ) {
                if (nextText.isNotBlank()) {
                  Text(
                    text = nextText,
                    modifier = Modifier.padding(horizontal = if (compactViewport) 14.dp else 8.dp),
                    color = BrewLogWearColors.ForegroundSecondary,
                    style = dialFontPaddingStyle.copy(
                      fontSize = if (compactViewport) 10.5.sp else 11.sp,
                      lineHeight = if (compactViewport) 12.sp else 13.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(if (compactViewport) 2.dp else 4.dp))

            val primaryActionLabel = when {
              state.isRunning -> "Pause"
              state.elapsedMs > 0L -> "Resume"
              else -> "Start"
            }

            Button(
              onClick = onPauseResume,
              modifier = Modifier
                .fillMaxWidth(if (compactViewport) 0.62f else 0.66f)
                .height(if (compactViewport) 31.dp else 38.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = BrewLogWearColors.Accent,
                contentColor = BrewLogWearColors.Canvas,
              ),
            ) {
              Text(
                text = primaryActionLabel,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                fontSize = if (compactViewport) 13.sp else 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            val secondaryWidthFraction = if (compactViewport) 0.50f else 0.52f
            val secondaryHeight = if (compactViewport) 30.dp else 36.dp
            Spacer(modifier = Modifier.height(if (compactViewport) 3.dp else 4.dp))
            Box(
              modifier = Modifier.height(secondaryHeight),
              contentAlignment = Alignment.Center,
            ) {
              when {
                state.mode == WatchBrewMode.FREE_BREW && state.isRunning -> {
                  SplitBrewButton(
                    modifier = Modifier
                      .fillMaxWidth(secondaryWidthFraction)
                      .height(secondaryHeight),
                    onClick = onSplit,
                  )
                }
                !state.isRunning && state.elapsedMs > 0L -> {
                  FinishBrewButton(
                    modifier = Modifier
                      .fillMaxWidth(secondaryWidthFraction)
                      .height(secondaryHeight),
                    onClick = onFinish,
                  )
                }
              }
            }
          }
        }
        }

        item(key = "action_reset") {
          Button(
            onClick = onReset,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp)
              .transformedHeight(this, transformationSpec),
            colors = ButtonDefaults.buttonColors(
              containerColor = BrewLogWearColors.Panel,
              contentColor = BrewLogWearColors.Foreground,
            ),
            border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
            transformation = SurfaceTransformation(transformationSpec),
          ) {
            Text(
              text = "Reset",
              modifier = Modifier.fillMaxWidth(),
              textAlign = TextAlign.Center,
              fontWeight = FontWeight.SemiBold,
              fontSize = 14.sp,
            )
          }
        }

        if (state.mode == WatchBrewMode.RECIPE) {
          val activeStage = state.currentStage
          if (activeStage != null) {
            val activeTargetSecond = resolveGuidedStepTargetSecond(
              stage = activeStage,
              recipe = state.recipe,
              elapsedSeconds = displaySeconds,
              nextStage = state.nextStage,
            )
            item(key = "current_step_header") {
              ListSubHeader(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp)
                  .transformedHeight(this, transformationSpec),
                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                transformation = SurfaceTransformation(transformationSpec),
              ) {
                Text(
                  text = "Current Step",
                  color = BrewLogWearColors.Accent,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.8.sp,
                )
              }
            }
            item(key = "current_step_card") {
              GuidedCurrentStepCard(
                stage = activeStage,
                stageIndex = state.currentStageIndex,
                targetSecond = activeTargetSecond,
                hasNextStage = state.nextStage != null,
                weightUnit = state.weightUnit,
                transformation = SurfaceTransformation(transformationSpec),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp)
                  .transformedHeight(this, transformationSpec),
              )
            }
          }

          if (state.recipe.stages.isNotEmpty()) {
            item(key = "stages_header") {
              ListSubHeader(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp)
                  .transformedHeight(this, transformationSpec),
                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                transformation = SurfaceTransformation(transformationSpec),
              ) {
                Text(
                  text = "Stages (${state.currentStageIndex + 1}/${state.recipe.stages.size})",
                  color = BrewLogWearColors.Accent,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.8.sp,
                )
              }
            }
            itemsIndexed(state.recipe.stages, key = { _, stage -> "stage_${stage.id}" }) { index, stage ->
              val status = resolveStageTimelineStatus(
                index = index,
                currentStageIndex = state.currentStageIndex,
                isFinished = state.isFinished,
              )
              GuidedStageRow(
                stage = stage,
                index = index,
                status = status,
                weightUnit = state.weightUnit,
                transformation = SurfaceTransformation(transformationSpec),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp)
                  .transformedHeight(this, transformationSpec),
              )
            }
          }
        }

        if (state.mode == WatchBrewMode.FREE_BREW && state.splits.isNotEmpty()) {
          item(key = "splits_header") {
            ListSubHeader(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .transformedHeight(this, transformationSpec),
              contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
              transformation = SurfaceTransformation(transformationSpec),
            ) {
              Text(
                text = "Splits",
                color = BrewLogWearColors.Accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
              )
            }
          }
          itemsIndexed(state.splits, key = { _, split -> split.id }) { index, split ->
            TransformingSurfaceBox(
              transformation = SurfaceTransformation(transformationSpec),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .transformedHeight(this, transformationSpec),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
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
        }

        item(key = "bottom_spacer") {
          Spacer(modifier = Modifier.height(viewportHeight * 0.36f))
        }
      }
    }
  }
}

@Composable
private fun SplitBrewButton(
  modifier: Modifier,
  onClick: () -> Unit,
) {
  Button(
    onClick = onClick,
    modifier = modifier,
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
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun FinishBrewButton(
  modifier: Modifier,
  onClick: () -> Unit,
) {
  Button(
    onClick = onClick,
    modifier = modifier,
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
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
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private data class CachedBezelTick(
  val start: Offset,
  val end: Offset,
  val color: Color,
  val strokeWidth: Float,
)

@Composable
private fun WatchInstrumentBezelCanvas(
  state: BrewTimerUiState,
) {
  val clockAnchor = remember(state.sessionId) {
    TimerSmoothAnchor(
      anchorElapsedMs = state.elapsedMs,
      anchorRealtimeMs = SystemClock.elapsedRealtime(),
    )
  }
  val smoothElapsedMsState = remember(state.sessionId) {
    mutableLongStateOf(state.elapsedMs)
  }

  LaunchedEffect(state.sessionId, state.isRunning, state.isFinished) {
    val now = SystemClock.elapsedRealtime()
    clockAnchor.anchorElapsedMs = state.elapsedMs
    clockAnchor.anchorRealtimeMs = now
    smoothElapsedMsState.longValue = state.elapsedMs

    if (state.isRunning && !state.isFinished) {
      while (isActive) {
        withInfiniteAnimationFrameNanos {
          smoothElapsedMsState.longValue = clockAnchor.estimateAt(SystemClock.elapsedRealtime())
        }
      }
    }
  }

  LaunchedEffect(state.sessionId, state.isRunning, state.isFinished, state.elapsedMs) {
    val now = SystemClock.elapsedRealtime()
    if (!state.isRunning || state.isFinished) {
      clockAnchor.anchorElapsedMs = state.elapsedMs
      clockAnchor.anchorRealtimeMs = now
      smoothElapsedMsState.longValue = state.elapsedMs
    } else {
      val currentEstimate = clockAnchor.estimateAt(now)
      val driftedOrReset =
        state.elapsedMs < clockAnchor.anchorElapsedMs ||
          abs(currentEstimate - state.elapsedMs) > 150L
      if (driftedOrReset) {
        clockAnchor.anchorElapsedMs = state.elapsedMs
        clockAnchor.anchorRealtimeMs = now
        smoothElapsedMsState.longValue = state.elapsedMs
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(4.dp)
      .drawWithCache {
        val strokePx = 4.5.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        val topLeft = Offset(inset, inset)
        val arcStrokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round)

        // Precompute static 60-tick watchmaker perimeter when canvas size changes.
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerTickRadius = (minOf(size.width, size.height) / 2f) - strokePx - 4.dp.toPx()
        val minorTickColor = BrewLogWearColors.PanelBorder
        val majorTickColor = BrewLogWearColors.ForegroundMuted.copy(alpha = 0.55f)
        val minorStrokePx = 1.dp.toPx()
        val majorStrokePx = 1.5.dp.toPx()
        val minorLenPx = 2.5.dp.toPx()
        val majorLenPx = 5.dp.toPx()
        val tickLines = List(60) { tick ->
          val isMajor = tick % 5 == 0
          val angleRad = Math.toRadians((tick * 6.0) - 90.0)
          val tickLen = if (isMajor) majorLenPx else minorLenPx
          val innerRadius = (outerTickRadius - tickLen).coerceAtLeast(1f)
          CachedBezelTick(
            start = Offset(
              center.x + (innerRadius * cos(angleRad)).toFloat(),
              center.y + (innerRadius * sin(angleRad)).toFloat(),
            ),
            end = Offset(
              center.x + (outerTickRadius * cos(angleRad)).toFloat(),
              center.y + (outerTickRadius * sin(angleRad)).toFloat(),
            ),
            color = if (isMajor) majorTickColor else minorTickColor,
            strokeWidth = if (isMajor) majorStrokePx else minorStrokePx,
          )
        }

        val innerOffset = strokePx + 11.dp.toPx()
        val innerTopLeft = Offset(innerOffset, innerOffset)
        val innerSize = Size(
          (size.width - innerOffset * 2f).coerceAtLeast(1f),
          (size.height - innerOffset * 2f).coerceAtLeast(1f),
        )
        val innerStrokeStyle = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        val innerArcColor = BrewLogWearColors.ForegroundMuted.copy(alpha = 0.45f)

        onDrawBehind {
          for (tick in tickLines) {
            drawLine(
              color = tick.color,
              start = tick.start,
              end = tick.end,
              strokeWidth = tick.strokeWidth,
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
            style = arcStrokeStyle,
          )

          val dialAngles = computeDialSweepAngles(state, smoothElapsedMsState.longValue)

          drawArc(
            color = BrewLogWearColors.Accent,
            startAngle = -90f,
            sweepAngle = dialAngles.primarySweepDegrees,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = arcStrokeStyle,
          )

          val totalProgress = dialAngles.totalProgress
          if (totalProgress != null) {
            drawArc(
              color = innerArcColor,
              startAngle = -90f,
              sweepAngle = 360f * totalProgress.coerceIn(0f, 1f),
              useCenter = false,
              topLeft = innerTopLeft,
              size = innerSize,
              style = innerStrokeStyle,
            )
          }
        }
      },
  )
}

private class TimerSmoothAnchor(
  var anchorElapsedMs: Long,
  var anchorRealtimeMs: Long,
) {
  fun estimateAt(realtimeMs: Long): Long = anchorElapsedMs + maxOf(0L, realtimeMs - anchorRealtimeMs)
}

internal data class DialSweepAngles(
  val primarySweepDegrees: Float,
  val totalProgress: Float?,
)

internal fun computeDialSweepAngles(
  state: BrewTimerUiState,
  elapsedMs: Long,
): DialSweepAngles {
  if (state.mode == WatchBrewMode.RECIPE) {
    val stages = state.recipe.stages
    val elapsedSec = (elapsedMs / 1000L).toInt()
    val stage = resolveStageForElapsedSeconds(stages, elapsedSec) ?: state.currentStage

    val stageProgress = when {
      state.isFinished -> 1f
      stage != null && stage.durationSeconds > 0 -> {
        val stageElapsedSec = (elapsedMs / 1000.0) - stage.startSecond
        (stageElapsedSec / stage.durationSeconds.toDouble()).toFloat().coerceIn(0f, 1f)
      }
      else -> state.stageProgress.coerceIn(0f, 1f)
    }

    val totalProgress = when {
      state.isFinished -> 1f
      state.recipe.totalTimeSeconds > 0 -> {
        ((elapsedMs / 1000.0) / state.recipe.totalTimeSeconds.toDouble()).toFloat().coerceIn(0f, 1f)
      }
      else -> state.totalProgress.coerceIn(0f, 1f)
    }

    return DialSweepAngles(
      primarySweepDegrees = 360f * stageProgress,
      totalProgress = totalProgress,
    )
  }

  val clampedMs = maxOf(0L, elapsedMs)
  val msInMinute = clampedMs % 60_000L
  val primarySweep = if (!state.isRunning && clampedMs > 0L && msInMinute == 0L) {
    360f
  } else {
    (msInMinute / 60_000f) * 360f
  }
  return DialSweepAngles(
    primarySweepDegrees = primarySweep,
    totalProgress = null,
  )
}

private fun resolveStageForElapsedSeconds(
  stages: List<WatchStage>,
  elapsedSeconds: Int,
): WatchStage? {
  if (stages.isEmpty()) return null
  var active = stages[0]
  for (stage in stages) {
    if (elapsedSeconds >= stage.startSecond && elapsedSeconds < stage.startSecond + stage.durationSeconds) {
      return stage
    }
    if (elapsedSeconds >= stage.startSecond + stage.durationSeconds) {
      active = stage
    }
  }
  return active
}

internal enum class StageTimelineStatus {
  PAST,
  ACTIVE,
  UPCOMING,
}

internal fun resolveGuidedStepTargetSecond(
  stage: WatchStage?,
  recipe: WatchRecipe,
  elapsedSeconds: Int,
  nextStage: WatchStage? = null,
): Int? {
  if (stage != null && stage.durationSeconds > 0) {
    val stageEnd = stage.startSecond + stage.durationSeconds
    if (elapsedSeconds >= stageEnd) {
      if (nextStage != null && nextStage.startSecond > stageEnd) {
        return nextStage.startSecond
      }
      if (nextStage == null && recipe.totalTimeSeconds > stageEnd) {
        return recipe.totalTimeSeconds
      }
    }
    return stageEnd
  }
  return nextStage?.startSecond?.takeIf { it > 0 } ?: recipe.totalTimeSeconds.takeIf { it > 0 }
}

internal fun resolveStageTimelineStatus(
  index: Int,
  currentStageIndex: Int,
  isFinished: Boolean,
): StageTimelineStatus {
  return when {
    isFinished || index < currentStageIndex -> StageTimelineStatus.PAST
    index == currentStageIndex -> StageTimelineStatus.ACTIVE
    else -> StageTimelineStatus.UPCOMING
  }
}

internal fun formatGuidedStepWindow(
  stage: WatchStage,
  targetSecond: Int?,
  hasNextStage: Boolean = false,
): String {
  val stageEnd = stage.startSecond + maxOf(0, stage.durationSeconds)
  val base = "${formatTimerClock(stage.startSecond)} - ${formatTimerClock(stageEnd)} (${maxOf(0, stage.durationSeconds)}s)"
  return if (targetSecond != null && targetSecond > stageEnd) {
    val suffix = if (hasNextStage) "Next at" else "Finish by"
    "$base · $suffix ${formatTimerClock(targetSecond)}"
  } else {
    base
  }
}

internal fun buildTargetReadoutAnnotatedString(
  weightText: String,
  targetSecond: Int?,
  valueColor: Color,
  separatorColor: Color,
): AnnotatedString = buildAnnotatedString {
  withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.SemiBold)) {
    append(weightText)
  }
  if (targetSecond != null) {
    withStyle(SpanStyle(color = separatorColor, fontWeight = FontWeight.Normal)) {
      append(" by ")
    }
    withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.SemiBold)) {
      append(formatTimerClock(targetSecond))
    }
  }
}

@Composable
private fun GuidedCurrentStepCard(
  stage: WatchStage,
  stageIndex: Int,
  targetSecond: Int?,
  hasNextStage: Boolean,
  weightUnit: com.brewlog.app.model.WatchWeightUnit,
  transformation: SurfaceTransformation,
  modifier: Modifier = Modifier,
) {
  TransformingSurfaceBox(
    transformation = transformation,
    modifier = modifier,
    containerColor = BrewLogWearColors.PanelElevated,
    borderColor = BrewLogWearColors.Accent.copy(alpha = 0.7f),
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Text(
          text = "${stageIndex + 1}. ${stage.name}",
          modifier = Modifier.weight(1f),
          color = BrewLogWearColors.Foreground,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          lineHeight = 16.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = formatWatchWeight(stage.targetWaterWeightGrams, weightUnit),
          color = BrewLogWearColors.Accent,
          style = BrewLogWearColors.TimerNumeralStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
          ),
          maxLines = 1,
        )
      }

      Text(
        text = formatGuidedStepWindow(stage, targetSecond, hasNextStage = hasNextStage),
        color = BrewLogWearColors.ForegroundSecondary,
        style = BrewLogWearColors.TimerNumeralStyle.copy(
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Normal,
        ),
      )

      if (stage.instruction.isNotBlank()) {
        Text(
          text = stage.instruction,
          color = BrewLogWearColors.ForegroundSecondary,
          fontSize = 12.sp,
          lineHeight = 16.sp,
        )
      }
    }
  }
}

@Composable
private fun GuidedStageRow(
  stage: WatchStage,
  index: Int,
  status: StageTimelineStatus,
  weightUnit: com.brewlog.app.model.WatchWeightUnit,
  transformation: SurfaceTransformation,
  modifier: Modifier = Modifier,
) {
  val containerColor = when (status) {
    StageTimelineStatus.ACTIVE -> BrewLogWearColors.PanelElevated
    StageTimelineStatus.PAST, StageTimelineStatus.UPCOMING -> BrewLogWearColors.Panel
  }
  val borderColor = when (status) {
    StageTimelineStatus.ACTIVE -> BrewLogWearColors.Accent
    StageTimelineStatus.PAST, StageTimelineStatus.UPCOMING -> BrewLogWearColors.PanelBorder
  }
  val titleColor = when (status) {
    StageTimelineStatus.ACTIVE -> BrewLogWearColors.Accent
    StageTimelineStatus.PAST -> BrewLogWearColors.ForegroundSecondary
    StageTimelineStatus.UPCOMING -> BrewLogWearColors.Foreground
  }
  val weightColor = when (status) {
    StageTimelineStatus.ACTIVE -> BrewLogWearColors.Accent
    StageTimelineStatus.PAST, StageTimelineStatus.UPCOMING -> BrewLogWearColors.ForegroundSecondary
  }
  val stageEnd = stage.startSecond + maxOf(0, stage.durationSeconds)

  TransformingSurfaceBox(
    transformation = transformation,
    modifier = modifier,
    containerColor = containerColor,
    borderColor = borderColor,
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${index + 1}. ${stage.name}",
          modifier = Modifier.weight(1f),
          color = titleColor,
          fontSize = 13.sp,
          fontWeight = if (status == StageTimelineStatus.ACTIVE) FontWeight.SemiBold else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        when (status) {
          StageTimelineStatus.PAST -> Text(
            text = "Done",
            color = BrewLogWearColors.StatusSuccess,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
          )
          StageTimelineStatus.ACTIVE -> Text(
            text = "Now",
            color = BrewLogWearColors.Accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
          )
          StageTimelineStatus.UPCOMING -> Unit
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${formatTimerClock(stage.startSecond)} - ${formatTimerClock(stageEnd)}",
          color = BrewLogWearColors.ForegroundSecondary,
          style = BrewLogWearColors.TimerNumeralStyle.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
          ),
        )
        Text(
          text = formatWatchWeight(stage.targetWaterWeightGrams, weightUnit),
          color = weightColor,
          style = BrewLogWearColors.TimerNumeralStyle.copy(
            fontSize = 12.sp,
            fontWeight = if (status == StageTimelineStatus.ACTIVE) FontWeight.SemiBold else FontWeight.Normal,
          ),
        )
      }
    }
  }
}

@Composable
private fun AmbientActiveBrewFace(
  state: BrewTimerUiState,
  displaySeconds: Int,
) {
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.AmbientCanvas)
      .testTag("active_brew_ambient_root"),
    contentAlignment = Alignment.Center,
  ) {
    val compactViewport = maxHeight < 210.dp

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
        modifier = Modifier.padding(horizontal = 16.dp),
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
        style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 42.sp),
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(4.dp))
      if (state.mode == WatchBrewMode.RECIPE) {
        val targetGrams = state.currentStage?.targetWaterWeightGrams ?: state.recipe.waterAmountGrams
        val targetSecond = resolveGuidedStepTargetSecond(
          stage = state.currentStage,
          recipe = state.recipe,
          elapsedSeconds = displaySeconds,
          nextStage = state.nextStage,
        )
        Text(
          text = buildTargetReadoutAnnotatedString(
            weightText = formatWatchWeight(targetGrams, state.weightUnit),
            targetSecond = targetSecond,
            valueColor = BrewLogWearColors.ForegroundSecondary,
            separatorColor = BrewLogWearColors.AmbientAccent,
          ),
          style = BrewLogWearColors.TimerNumeralStyle.copy(
            fontSize = if (compactViewport) 13.sp else 14.sp,
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
        )
      } else {
        val splitWord = if (state.splits.size == 1) "split" else "splits"
        Text(
          text = "${state.splits.size} $splitWord",
          color = BrewLogWearColors.AmbientAccent,
          style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 14.sp),
          maxLines = 1,
        )
      }
    }
  }
}
