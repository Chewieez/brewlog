package com.brewlog.app.timer

import android.os.SystemClock
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.haptics.HapticCue
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchCommandOrigin
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchSessionState
import com.brewlog.app.model.WatchSplit
import com.brewlog.app.model.WatchStage
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchTimerAction
import com.brewlog.app.model.WatchWeightUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

interface TimerClock {
  fun elapsedRealtimeMs(): Long
  fun currentTimeEpochMs(): Long
}

object SystemTimerClock : TimerClock {
  override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
  override fun currentTimeEpochMs(): Long = System.currentTimeMillis()
}

data class BrewTimerUnits(
  val weightUnit: WatchWeightUnit = WatchWeightUnit.METRIC,
  val temperatureUnit: WatchTempUnit = WatchTempUnit.CELSIUS,
)

data class BrewTimerUiState(
  val sessionId: String,
  val isPhoneLinkedSession: Boolean,
  val mode: WatchBrewMode,
  val recipe: WatchRecipe,
  val isRunning: Boolean,
  val isFinished: Boolean,
  val elapsedMs: Long,
  val elapsedSeconds: Int,
  val remainingSeconds: Int,
  val currentStageIndex: Int,
  val currentStage: WatchStage?,
  val nextStage: WatchStage?,
  val stageProgress: Float,
  val totalProgress: Float,
  val splits: List<WatchSplit>,
  val weightUnit: WatchWeightUnit,
  val temperatureUnit: WatchTempUnit,
)

class BrewTimerEngine(
  private val hapticEngine: BrewHapticEngine,
  private val clock: TimerClock = SystemTimerClock,
) {
  private val lock = Any()

  private val _state = MutableStateFlow<BrewTimerUiState?>(null)
  val state: StateFlow<BrewTimerUiState?> = _state.asStateFlow()

  private var sessionId: String? = null
  private var isPhoneLinkedSession: Boolean = false
  private var mode: WatchBrewMode = WatchBrewMode.RECIPE
  private var recipe: WatchRecipe? = null
  private var isRunning: Boolean = false
  private var isFinished: Boolean = false
  private var accumulatedMs: Long = 0L
  private var runStartRealtimeMs: Long = 0L
  private var splits: List<WatchSplit> = emptyList()
  private var units: BrewTimerUnits = BrewTimerUnits()

  private var lastAnnouncedStageIndex: Int = -1
  private var lastCountdownSecond: Int = -1
  private var lastRemoteTimestampEpochMs: Long = 0L
  private var phoneClockSkewMs: Long? = null

  fun currentTimeEpochMs(): Long = clock.currentTimeEpochMs()

  fun startStandalone(
    recipe: WatchRecipe,
    mode: WatchBrewMode,
    units: BrewTimerUnits = BrewTimerUnits(),
  ) {
    synchronized(lock) {
      this.sessionId = UUID.randomUUID().toString()
      this.isPhoneLinkedSession = false
      this.mode = mode
      this.recipe = recipe
      this.isRunning = true
      this.isFinished = false
      this.accumulatedMs = 0L
      this.runStartRealtimeMs = clock.elapsedRealtimeMs()
      this.splits = emptyList()
      this.units = units
      this.lastAnnouncedStageIndex = -1
      this.lastCountdownSecond = -1
      this.lastRemoteTimestampEpochMs = 0L
      this.phoneClockSkewMs = null

      if (mode == WatchBrewMode.RECIPE && recipe.stages.isNotEmpty() && recipe.stages[0].startSecond == 0) {
        lastAnnouncedStageIndex = 0
        hapticEngine.emit(stageCueForType(recipe.stages[0].stageType))
      } else {
        hapticEngine.emit(HapticCue.TAP)
      }

      publishStateLocked(0L)
    }
  }

  fun pause() {
    synchronized(lock) {
      if (sessionId == null || !isRunning) return
      accumulatedMs = currentElapsedMsLocked()
      isRunning = false
      hapticEngine.emit(HapticCue.TAP)
      publishStateLocked(accumulatedMs)
    }
  }

  fun resume() {
    synchronized(lock) {
      if (sessionId == null || isRunning || isFinished) return
      runStartRealtimeMs = clock.elapsedRealtimeMs()
      isRunning = true
      hapticEngine.emit(HapticCue.TAP)
      publishStateLocked(accumulatedMs)
    }
  }

  fun reset() {
    synchronized(lock) {
      if (sessionId == null) return
      accumulatedMs = 0L
      runStartRealtimeMs = clock.elapsedRealtimeMs()
      isRunning = false
      isFinished = false
      splits = emptyList()
      lastAnnouncedStageIndex = -1
      lastCountdownSecond = -1
      hapticEngine.emit(HapticCue.TAP)
      publishStateLocked(0L)
    }
  }

  fun recordSplit() {
    synchronized(lock) {
      if (sessionId == null || isFinished) return
      val currentMs = currentElapsedMsLocked()
      val elapsedSec = (currentMs / 1000L).toInt()
      val lastSplitSec = splits.lastOrNull()?.second ?: 0
      val intervalSec = maxOf(0, elapsedSec - lastSplitSec)
      val split = WatchSplit(
        id = UUID.randomUUID().toString(),
        second = elapsedSec,
        intervalSeconds = intervalSec,
        label = "Split ${splits.size + 1}",
        tag = "custom",
      )
      splits = splits + split
      hapticEngine.emit(HapticCue.TAP)
      publishStateLocked(currentMs)
    }
  }

  fun finish() {
    synchronized(lock) {
      if (sessionId == null || isFinished) return
      val currentMs = currentElapsedMsLocked()
      accumulatedMs = currentMs
      isRunning = false
      isFinished = true
      hapticEngine.emit(HapticCue.BREW_COMPLETE)
      publishStateLocked(currentMs)
    }
  }

  fun tick() {
    synchronized(lock) {
      val currentRecipe = recipe ?: return
      if (sessionId == null || !isRunning || isFinished) return

      val currentMs = currentElapsedMsLocked()
      val elapsedSec = (currentMs / 1000L).toInt()

      if (mode == WatchBrewMode.RECIPE) {
        if (currentRecipe.totalTimeSeconds > 0 && elapsedSec >= currentRecipe.totalTimeSeconds) {
          accumulatedMs = currentMs
          isRunning = false
          isFinished = true
          hapticEngine.emit(HapticCue.BREW_COMPLETE)
          publishStateLocked(currentMs)
          return
        }

        val stageIdx = resolveStageIndex(currentRecipe.stages, elapsedSec)
        if (stageIdx > lastAnnouncedStageIndex && stageIdx in currentRecipe.stages.indices) {
          val stage = currentRecipe.stages[stageIdx]
          if (elapsedSec >= stage.startSecond) {
            lastAnnouncedStageIndex = stageIdx
            hapticEngine.emit(stageCueForType(stage.stageType))
          }
        }

        val upcomingStage = currentRecipe.stages.firstOrNull { it.startSecond > elapsedSec }
        if (upcomingStage != null) {
          val secondsUntil = upcomingStage.startSecond - elapsedSec
          if (secondsUntil in 1..3 && lastCountdownSecond != elapsedSec) {
            lastCountdownSecond = elapsedSec
            hapticEngine.emit(HapticCue.COUNTDOWN_TICK)
          }
        }
      }

      publishStateLocked(currentMs)
    }
  }

  fun applyRemoteCommand(command: WatchCommandPayload) {
    if (command.session.origin != WatchCommandOrigin.PHONE) return

    synchronized(lock) {
      val remoteSession = command.session
      if (sessionId == remoteSession.sessionId &&
        remoteSession.updatedAtEpochMs <= lastRemoteTimestampEpochMs
      ) {
        return
      }

      val wasSameActiveSession = sessionId == remoteSession.sessionId
      val wasAlreadyFinished = isFinished
      if (!wasSameActiveSession) {
        phoneClockSkewMs = null
      }

      lastRemoteTimestampEpochMs = remoteSession.updatedAtEpochMs
      sessionId = remoteSession.sessionId
      isPhoneLinkedSession = true
      mode = remoteSession.mode
      recipe = remoteSession.recipe
      units = BrewTimerUnits(
        weightUnit = remoteSession.weightUnit,
        temperatureUnit = remoteSession.temperatureUnit,
      )

      if (command.action == WatchTimerAction.RESET) {
        phoneClockSkewMs = null
        accumulatedMs = 0L
        runStartRealtimeMs = clock.elapsedRealtimeMs()
        isRunning = false
        isFinished = false
        splits = emptyList()
        lastAnnouncedStageIndex = -1
        lastCountdownSecond = -1
        publishStateLocked(0L)
        return
      }

      val rawSkewMs = clock.currentTimeEpochMs() - remoteSession.updatedAtEpochMs
      val isFreshStart = command.action == WatchTimerAction.START && remoteSession.elapsedMs == 0L
      val deltaMs = if (remoteSession.isRunning && !remoteSession.isFinished) {
        val existingSkew = phoneClockSkewMs
        if (isFreshStart) {
          // On a delayed first START(0), lag folds into phoneClockSkewMs until a faster packet tightens it.
          phoneClockSkewMs = if (existingSkew != null) minOf(existingSkew, rawSkewMs) else rawSkewMs
          0L
        } else if (existingSkew != null) {
          val calibratedSkew = minOf(existingSkew, rawSkewMs)
          phoneClockSkewMs = calibratedSkew
          maxOf(0L, rawSkewMs - calibratedSkew)
        } else {
          // Uncalibrated mid-stage join: preserve wall-clock extrapolation.
          maxOf(0L, rawSkewMs)
        }
      } else {
        val existingSkew = phoneClockSkewMs
        phoneClockSkewMs = if (existingSkew != null) minOf(existingSkew, rawSkewMs) else rawSkewMs
        0L
      }
      val extrapolatedMs = maxOf(0L, remoteSession.elapsedMs + deltaMs)
      val elapsedSec = (extrapolatedMs / 1000L).toInt()

      val reachedRecipeEnd = remoteSession.mode == WatchBrewMode.RECIPE &&
        remoteSession.recipe.totalTimeSeconds > 0 &&
        elapsedSec >= remoteSession.recipe.totalTimeSeconds

      accumulatedMs = extrapolatedMs
      runStartRealtimeMs = clock.elapsedRealtimeMs()
      splits = remoteSession.splits
      isFinished = remoteSession.isFinished || reachedRecipeEnd
      isRunning = remoteSession.isRunning && !isFinished

      // Mark already-entered stages and landing second so mid-stage join never replays past cues.
      lastAnnouncedStageIndex = resolveLatestStartedStageIndex(remoteSession.recipe.stages, elapsedSec)
      lastCountdownSecond = elapsedSec

      if (wasSameActiveSession && !wasAlreadyFinished && isFinished) {
        hapticEngine.emit(HapticCue.BREW_COMPLETE)
      }

      publishStateLocked(extrapolatedMs)
    }
  }

  fun clearWatchSessionLocal() {
    synchronized(lock) {
      sessionId = null
      isPhoneLinkedSession = false
      recipe = null
      isRunning = false
      isFinished = false
      accumulatedMs = 0L
      runStartRealtimeMs = 0L
      splits = emptyList()
      lastAnnouncedStageIndex = -1
      lastCountdownSecond = -1
      lastRemoteTimestampEpochMs = 0L
      phoneClockSkewMs = null
      _state.value = null
    }
  }

  fun toSessionState(): WatchSessionState? {
    synchronized(lock) {
      val currentId = sessionId ?: return null
      val currentRecipe = recipe ?: return null
      val elapsedMs = currentElapsedMsLocked()
      return WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = currentId,
        origin = WatchCommandOrigin.WATCH,
        updatedAtEpochMs = clock.currentTimeEpochMs(),
        mode = mode,
        isRunning = isRunning,
        isFinished = isFinished,
        elapsedMs = elapsedMs,
        recipe = currentRecipe,
        splits = splits,
        weightUnit = units.weightUnit,
        temperatureUnit = units.temperatureUnit,
      )
    }
  }

  private fun currentElapsedMsLocked(): Long {
    return if (isRunning) {
      accumulatedMs + maxOf(0L, clock.elapsedRealtimeMs() - runStartRealtimeMs)
    } else {
      accumulatedMs
    }
  }

  private fun publishStateLocked(elapsedMs: Long) {
    val currentId = sessionId ?: return
    val currentRecipe = recipe ?: return
    val elapsedSec = (elapsedMs / 1000L).toInt()
    val stages = currentRecipe.stages

    val stageIndex = resolveStageIndex(stages, elapsedSec)
    val currentStage = stages.getOrNull(stageIndex)
    val nextStage = stages.getOrNull(stageIndex + 1)

    val stageProgress = if (isFinished && mode == WatchBrewMode.RECIPE) {
      1f
    } else if (currentStage != null && currentStage.durationSeconds > 0) {
      val stageElapsed = (elapsedMs / 1000.0) - currentStage.startSecond
      (stageElapsed / currentStage.durationSeconds.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
      0f
    }

    val totalProgress = if (isFinished && mode == WatchBrewMode.RECIPE) {
      1f
    } else if (currentRecipe.totalTimeSeconds > 0) {
      ((elapsedMs / 1000.0) / currentRecipe.totalTimeSeconds.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
      0f
    }

    val remainingSeconds = if (currentRecipe.totalTimeSeconds > 0 && mode == WatchBrewMode.RECIPE) {
      maxOf(0, currentRecipe.totalTimeSeconds - elapsedSec)
    } else {
      0
    }

    _state.value = BrewTimerUiState(
      sessionId = currentId,
      isPhoneLinkedSession = isPhoneLinkedSession,
      mode = mode,
      recipe = currentRecipe,
      isRunning = isRunning,
      isFinished = isFinished,
      elapsedMs = elapsedMs,
      elapsedSeconds = elapsedSec,
      remainingSeconds = remainingSeconds,
      currentStageIndex = stageIndex,
      currentStage = currentStage,
      nextStage = nextStage,
      stageProgress = stageProgress,
      totalProgress = totalProgress,
      splits = splits,
      weightUnit = units.weightUnit,
      temperatureUnit = units.temperatureUnit,
    )
  }

  private fun resolveStageIndex(stages: List<WatchStage>, elapsedSeconds: Int): Int {
    if (stages.isEmpty()) return 0
    var active = 0
    for (i in stages.indices) {
      val stage = stages[i]
      if (elapsedSeconds >= stage.startSecond && elapsedSeconds < stage.startSecond + stage.durationSeconds) {
        return i
      }
      if (elapsedSeconds >= stage.startSecond + stage.durationSeconds) {
        active = i
      }
    }
    return active
  }

  private fun resolveLatestStartedStageIndex(stages: List<WatchStage>, elapsedSeconds: Int): Int {
    var latest = -1
    for (i in stages.indices) {
      if (stages[i].startSecond <= elapsedSeconds) {
        latest = i
      }
    }
    return latest
  }

  private fun stageCueForType(stageType: String): HapticCue {
    return when (stageType.lowercase(Locale.US)) {
      "bloom", "pour" -> HapticCue.STAGE_POUR_START
      else -> HapticCue.STAGE_SETTLE
    }
  }
}
