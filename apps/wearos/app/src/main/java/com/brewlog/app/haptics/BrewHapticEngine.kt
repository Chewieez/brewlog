package com.brewlog.app.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HapticCue {
  COUNTDOWN_TICK,
  STAGE_POUR_START,
  STAGE_SETTLE,
  BREW_COMPLETE,
  PHONE_SYNC_ALERT,
  TAP,
}

data class HapticWaveform(
  val timings: LongArray,
  val amplitudes: IntArray,
)

object HapticPatternCatalog {
  fun waveformFor(cue: HapticCue): HapticWaveform {
    return when (cue) {
      HapticCue.COUNTDOWN_TICK -> HapticWaveform(
        timings = longArrayOf(35L),
        amplitudes = intArrayOf(150),
      )
      HapticCue.STAGE_POUR_START -> HapticWaveform(
        timings = longArrayOf(0L, 90L, 70L, 140L),
        amplitudes = intArrayOf(0, 200, 0, 255),
      )
      HapticCue.STAGE_SETTLE -> HapticWaveform(
        timings = longArrayOf(0L, 170L),
        amplitudes = intArrayOf(0, 220),
      )
      HapticCue.BREW_COMPLETE -> HapticWaveform(
        timings = longArrayOf(0L, 100L, 70L, 100L, 70L, 230L),
        amplitudes = intArrayOf(0, 210, 0, 210, 0, 255),
      )
      HapticCue.PHONE_SYNC_ALERT -> HapticWaveform(
        timings = longArrayOf(0L, 80L, 60L, 80L),
        amplitudes = intArrayOf(0, 200, 0, 220),
      )
      HapticCue.TAP -> HapticWaveform(
        timings = longArrayOf(20L),
        amplitudes = intArrayOf(120),
      )
    }
  }
}

interface HapticPerformer {
  fun perform(cue: HapticCue)
}

class AndroidHapticPerformer(context: Context) : HapticPerformer {
  private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
  } else {
    @Suppress("DEPRECATION")
    context.getSystemService(Vibrator::class.java)
  }

  override fun perform(cue: HapticCue) {
    val activeVibrator = vibrator ?: return
    if (!activeVibrator.hasVibrator()) return

    val waveform = HapticPatternCatalog.waveformFor(cue)
    val effect = if (waveform.timings.size == 1) {
      val amplitude = if (activeVibrator.hasAmplitudeControl()) {
        waveform.amplitudes[0]
      } else {
        VibrationEffect.DEFAULT_AMPLITUDE
      }
      VibrationEffect.createOneShot(waveform.timings[0], amplitude)
    } else if (activeVibrator.hasAmplitudeControl()) {
      VibrationEffect.createWaveform(waveform.timings, waveform.amplitudes, -1)
    } else {
      VibrationEffect.createWaveform(waveform.timings, -1)
    }

    try {
      activeVibrator.vibrate(effect)
    } catch (_: Exception) {
      // Ignore vibrator exceptions on restricted/virtual hardware
    }
  }
}

class BrewHapticEngine(
  private val performer: HapticPerformer,
  initialEnabled: Boolean = true,
  private val onEnabledChanged: (Boolean) -> Unit = {},
) {
  private val _isEnabled = MutableStateFlow(initialEnabled)
  val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

  fun setEnabled(enabled: Boolean) {
    if (_isEnabled.value == enabled) return
    _isEnabled.value = enabled
    onEnabledChanged(enabled)
  }

  fun emit(cue: HapticCue) {
    if (_isEnabled.value) {
      performer.perform(cue)
    }
  }
}
