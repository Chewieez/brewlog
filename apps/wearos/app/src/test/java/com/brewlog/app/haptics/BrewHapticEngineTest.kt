package com.brewlog.app.haptics

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewHapticEngineTest {
  private class RecordingPerformer : HapticPerformer {
    val recorded = mutableListOf<HapticCue>()
    override fun perform(cue: HapticCue) {
      recorded.add(cue)
    }
  }

  @Test
  fun mapsEachHapticCueToDistinctExpectedWaveformSignature() {
    val countdown = HapticPatternCatalog.waveformFor(HapticCue.COUNTDOWN_TICK)
    assertArrayEquals(longArrayOf(35L), countdown.timings)

    val pourStart = HapticPatternCatalog.waveformFor(HapticCue.STAGE_POUR_START)
    assertArrayEquals(longArrayOf(0L, 90L, 70L, 140L), pourStart.timings)

    val settle = HapticPatternCatalog.waveformFor(HapticCue.STAGE_SETTLE)
    assertArrayEquals(longArrayOf(0L, 170L), settle.timings)

    val complete = HapticPatternCatalog.waveformFor(HapticCue.BREW_COMPLETE)
    assertArrayEquals(longArrayOf(0L, 100L, 70L, 100L, 70L, 230L), complete.timings)

    val tap = HapticPatternCatalog.waveformFor(HapticCue.TAP)
    assertArrayEquals(longArrayOf(20L), tap.timings)

    val phoneSync = HapticPatternCatalog.waveformFor(HapticCue.PHONE_SYNC_ALERT)
    assertTrue(phoneSync.timings.isNotEmpty())
  }

  @Test
  fun suppressesAllHapticsWhenDisabledAndRestoresWhenEnabled() {
    val performer = RecordingPerformer()
    val engine = BrewHapticEngine(performer)

    assertTrue(engine.isEnabled.value)
    engine.emit(HapticCue.STAGE_POUR_START)
    assertEquals(listOf(HapticCue.STAGE_POUR_START), performer.recorded)

    engine.setEnabled(false)
    assertFalse(engine.isEnabled.value)
    engine.emit(HapticCue.COUNTDOWN_TICK)
    engine.emit(HapticCue.BREW_COMPLETE)
    engine.emit(HapticCue.PHONE_SYNC_ALERT)
    assertEquals(listOf(HapticCue.STAGE_POUR_START), performer.recorded)

    engine.setEnabled(true)
    engine.emit(HapticCue.TAP)
    assertEquals(listOf(HapticCue.STAGE_POUR_START, HapticCue.TAP), performer.recorded)
  }

  @Test
  fun respectsInitialEnabledStateAndNotifiesPersistenceCallback() {
    val performer = RecordingPerformer()
    val changes = mutableListOf<Boolean>()
    val engine = BrewHapticEngine(
      performer = performer,
      initialEnabled = false,
      onEnabledChanged = { changes.add(it) },
    )

    assertFalse(engine.isEnabled.value)
    engine.emit(HapticCue.TAP)
    assertEquals(emptyList<HapticCue>(), performer.recorded)

    engine.setEnabled(true)
    engine.emit(HapticCue.TAP)
    engine.setEnabled(true) // redundant call should not notify persistence callback
    engine.setEnabled(false)
    engine.setEnabled(false) // redundant call should not notify persistence callback
    engine.emit(HapticCue.COUNTDOWN_TICK)

    assertEquals(listOf(true, false), changes)
    assertEquals(listOf(HapticCue.TAP), performer.recorded)
  }
}
