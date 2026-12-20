package com.brewlog.app.timer

import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.haptics.HapticCue
import com.brewlog.app.haptics.HapticPerformer
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchCommandOrigin
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchSessionState
import com.brewlog.app.model.WatchStage
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchTimerAction
import com.brewlog.app.model.WatchWeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewTimerEngineTest {
  private class FakeClock(
    var realtimeMs: Long = 10_000L,
    var epochMs: Long = 1_700_000_000_000L,
  ) : TimerClock {
    override fun elapsedRealtimeMs(): Long = realtimeMs
    override fun currentTimeEpochMs(): Long = epochMs

    fun advanceSeconds(seconds: Int) {
      realtimeMs += seconds * 1000L
      epochMs += seconds * 1000L
    }
  }

  private class RecordingPerformer : HapticPerformer {
    val cues = mutableListOf<HapticCue>()
    override fun perform(cue: HapticCue) {
      cues.add(cue)
    }
  }

  private val sampleRecipe = WatchRecipe(
    id = "recipe-v60",
    name = "Test V60",
    brewMethod = "v60",
    coffeeDoseGrams = 20.0,
    waterAmountGrams = 320.0,
    ratio = 16.0,
    grindSize = "Medium-Fine",
    waterTempCelsius = 96.0,
    totalTimeSeconds = 100,
    stages = listOf(
      WatchStage("s1", "Bloom", 0, 30, 60.0, "Pour 60g", "bloom"),
      WatchStage("s2", "Main Pour", 30, 40, 320.0, "Pour to 320g", "pour"),
      WatchStage("s3", "Drawdown", 70, 30, 320.0, "Wait", "drawdown"),
    ),
  )

  @Test
  fun progressesDriftFreeAcrossTicksAndComputesStageAndTotalProgress() {
    val clock = FakeClock()
    val performer = RecordingPerformer()
    val engine = BrewTimerEngine(BrewHapticEngine(performer), clock)

    engine.startStandalone(
      recipe = sampleRecipe,
      mode = WatchBrewMode.RECIPE,
      units = BrewTimerUnits(WatchWeightUnit.METRIC, WatchTempUnit.CELSIUS),
    )

    clock.advanceSeconds(15)
    engine.tick()

    val state15 = engine.state.value!!
    assertEquals(15, state15.elapsedSeconds)
    assertEquals(85, state15.remainingSeconds)
    assertEquals(0, state15.currentStageIndex)
    assertEquals("Bloom", state15.currentStage?.name)
    assertEquals("Main Pour", state15.nextStage?.name)
    assertEquals(0.5f, state15.stageProgress, 0.01f)
    assertEquals(0.15f, state15.totalProgress, 0.01f)

    clock.advanceSeconds(25) // total 40s (10s into Main Pour)
    engine.tick()

    val state40 = engine.state.value!!
    assertEquals(40, state40.elapsedSeconds)
    assertEquals(60, state40.remainingSeconds)
    assertEquals(1, state40.currentStageIndex)
    assertEquals(0.25f, state40.stageProgress, 0.01f)
    assertEquals(0.40f, state40.totalProgress, 0.01f)
  }

  @Test
  fun emitsStageCuesCountdownLeadInsAndBrewCompleteOnceEach() {
    val clock = FakeClock()
    val performer = RecordingPerformer()
    val engine = BrewTimerEngine(BrewHapticEngine(performer), clock)

    engine.startStandalone(sampleRecipe, WatchBrewMode.RECIPE)
    // Stage 0 ("bloom") entered at t=0
    assertEquals(listOf(HapticCue.STAGE_POUR_START), performer.cues)

    for (sec in 1..100) {
      clock.advanceSeconds(1)
      engine.tick()
    }

    // Expected cue sequence:
    // t=0: STAGE_POUR_START (Bloom)
    // t=27,28,29: 3x COUNTDOWN_TICK before stage 1 (30s)
    // t=30: STAGE_POUR_START (Main Pour)
    // t=67,68,69: 3x COUNTDOWN_TICK before stage 2 (70s)
    // t=70: STAGE_SETTLE (Drawdown)
    // t=100: BREW_COMPLETE
    val expected = listOf(
      HapticCue.STAGE_POUR_START,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.STAGE_POUR_START,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.COUNTDOWN_TICK,
      HapticCue.STAGE_SETTLE,
      HapticCue.BREW_COMPLETE,
    )
    assertEquals(expected, performer.cues)
    assertTrue(engine.state.value!!.isFinished)
    assertFalse(engine.state.value!!.isRunning)
    assertEquals(0, engine.state.value!!.remainingSeconds)
  }

  @Test
  fun supportsFreeBrewStopwatchSplitsAndFinish() {
    val clock = FakeClock()
    val performer = RecordingPerformer()
    val engine = BrewTimerEngine(BrewHapticEngine(performer), clock)

    val freeRecipe = sampleRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList())
    engine.startStandalone(freeRecipe, WatchBrewMode.FREE_BREW)

    clock.advanceSeconds(35)
    engine.tick()
    engine.recordSplit()

    clock.advanceSeconds(25) // total 60s
    engine.tick()
    engine.recordSplit()

    val runningState = engine.state.value!!
    assertEquals(60, runningState.elapsedSeconds)
    assertTrue(runningState.isRunning)
    assertEquals(2, runningState.splits.size)
    assertEquals(35, runningState.splits[0].second)
    assertEquals(35, runningState.splits[0].intervalSeconds)
    assertEquals(60, runningState.splits[1].second)
    assertEquals(25, runningState.splits[1].intervalSeconds)

    engine.finish()
    val finishedState = engine.state.value!!
    assertTrue(finishedState.isFinished)
    assertFalse(finishedState.isRunning)
    assertEquals(HapticCue.BREW_COMPLETE, performer.cues.last())
  }

  @Test
  fun extrapolatesRemotePhoneSessionWithoutReplayingPastStageHaptics() {
    val clock = FakeClock(realtimeMs = 20_000L, epochMs = 1_700_000_052_000L)
    val performer = RecordingPerformer()
    val engine = BrewTimerEngine(BrewHapticEngine(performer), clock)

    val remoteCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "phone-sess-1",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = 1_700_000_050_000L, // 2s ago
        mode = WatchBrewMode.RECIPE,
        isRunning = true,
        isFinished = false,
        elapsedMs = 50_000L,
        recipe = sampleRecipe,
        splits = emptyList(),
        weightUnit = WatchWeightUnit.IMPERIAL,
        temperatureUnit = WatchTempUnit.FAHRENHEIT,
      ),
    )

    engine.applyRemoteCommand(remoteCommand)

    val state = engine.state.value!!
    assertTrue(state.isPhoneLinkedSession)
    assertEquals(52, state.elapsedSeconds)
    assertEquals(1, state.currentStageIndex)
    assertEquals(WatchWeightUnit.IMPERIAL, state.weightUnit)
    assertEquals(WatchTempUnit.FAHRENHEIT, state.temperatureUnit)
    // Must not replay stage 0 or stage 1 cues on mid-stage join
    assertTrue(performer.cues.isEmpty())

    // Advance to 67s (3s before Drawdown at 70s) -> future countdown and stage settle fire once each
    for (sec in 53..70) {
      clock.advanceSeconds(1)
      engine.tick()
    }
    assertEquals(
      listOf(
        HapticCue.COUNTDOWN_TICK,
        HapticCue.COUNTDOWN_TICK,
        HapticCue.COUNTDOWN_TICK,
        HapticCue.STAGE_SETTLE,
      ),
      performer.cues,
    )
  }

  @Test
  fun clearWatchSessionLocalResetsStateToNull() {
    val clock = FakeClock()
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    engine.startStandalone(sampleRecipe, WatchBrewMode.RECIPE)
    assertNotNull(engine.state.value)
    assertNotNull(engine.toSessionState())

    engine.clearWatchSessionLocal()
    assertNull(engine.state.value)
    assertNull(engine.toSessionState())
  }

  @Test
  fun remotePhoneFinishEmitsBrewCompleteOnceForActiveUnfinishedSession() {
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = 1_700_000_000_000L)
    val performer = RecordingPerformer()
    val engine = BrewTimerEngine(BrewHapticEngine(performer), clock)

    val startCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "phone-finish-race-1",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = 1_700_000_000_000L,
        mode = WatchBrewMode.RECIPE,
        isRunning = true,
        isFinished = false,
        elapsedMs = 0L,
        recipe = sampleRecipe,
      ),
    )
    engine.applyRemoteCommand(startCommand)
    performer.cues.clear()

    // Phone's 50ms ticker finishes before watch's 200ms tick() reaches totalTimeSeconds
    clock.advanceSeconds(100)
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.FINISH,
        session = startCommand.session.copy(
          updatedAtEpochMs = clock.epochMs,
          isRunning = false,
          isFinished = true,
          elapsedMs = 100_000L,
        ),
      ),
    )
    assertTrue(engine.state.value!!.isFinished)
    assertEquals(listOf(HapticCue.BREW_COMPLETE), performer.cues)

    // Duplicate FINISH command does not double-fire BREW_COMPLETE
    clock.advanceSeconds(1)
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.FINISH,
        session = startCommand.session.copy(
          updatedAtEpochMs = clock.epochMs,
          isRunning = false,
          isFinished = true,
          elapsedMs = 100_000L,
        ),
      ),
    )
    assertEquals(listOf(HapticCue.BREW_COMPLETE), performer.cues)
  }

  @Test
  fun calibratesWatchAheadClockSkewOnFreshStartAndSubsequentResume() {
    // Watch clock is 4,000ms ahead of phone clock
    val phoneEpochAtStart = 1_700_000_000_000L
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = phoneEpochAtStart + 4_100L) // +100ms transit
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    val startCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "skew-ahead-1",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = phoneEpochAtStart,
        mode = WatchBrewMode.FREE_BREW,
        isRunning = true,
        isFinished = false,
        elapsedMs = 0L,
        recipe = sampleRecipe,
      ),
    )

    engine.applyRemoteCommand(startCommand)
    assertEquals(0L, engine.state.value!!.elapsedMs)
    assertEquals(0, engine.state.value!!.elapsedSeconds)

    // Pause at 15s (watch clock still +4,000ms ahead + 100ms transit)
    clock.advanceSeconds(15)
    val phoneEpochAtPause = phoneEpochAtStart + 15_000L
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.PAUSE,
        session = startCommand.session.copy(
          updatedAtEpochMs = phoneEpochAtPause,
          isRunning = false,
          elapsedMs = 15_000L,
        ),
      ),
    )
    assertEquals(15_000L, engine.state.value!!.elapsedMs)

    // Resume arrives with 1,500ms transit delay (rawSkew = +5,500ms, calibrated = +4,100ms -> +1,400ms)
    val phoneEpochAtResume = phoneEpochAtStart + 20_000L
    clock.epochMs = phoneEpochAtResume + 5_500L
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.START,
        session = startCommand.session.copy(
          updatedAtEpochMs = phoneEpochAtResume,
          isRunning = true,
          elapsedMs = 15_000L,
        ),
      ),
    )
    assertEquals(16_400L, engine.state.value!!.elapsedMs)

    // Faster subsequent resume (50ms transit -> rawSkew = +4,050ms) tightens offset without going negative
    val phoneEpochAtFastResume = phoneEpochAtStart + 25_000L
    clock.epochMs = phoneEpochAtFastResume + 4_050L
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.START,
        session = startCommand.session.copy(
          updatedAtEpochMs = phoneEpochAtFastResume,
          isRunning = true,
          elapsedMs = 20_000L,
        ),
      ),
    )
    assertEquals(20_000L, engine.state.value!!.elapsedMs)
  }

  @Test
  fun calibratesWatchBehindClockSkewAndCompensatesResumeDelay() {
    // Watch clock is 3,000ms behind phone clock
    val phoneEpochAtStart = 1_700_000_000_000L
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = phoneEpochAtStart - 2_900L) // +100ms transit
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    val startCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "skew-behind-1",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = phoneEpochAtStart,
        mode = WatchBrewMode.FREE_BREW,
        isRunning = true,
        isFinished = false,
        elapsedMs = 0L,
        recipe = sampleRecipe,
      ),
    )

    engine.applyRemoteCommand(startCommand)
    assertEquals(0L, engine.state.value!!.elapsedMs)

    // Delayed resume (+2,000ms transit -> rawSkew = -1,000ms, calibrated = -2,900ms -> +1,900ms)
    val phoneEpochAtResume = phoneEpochAtStart + 10_000L
    clock.epochMs = phoneEpochAtResume - 1_000L
    engine.applyRemoteCommand(
      startCommand.copy(
        action = WatchTimerAction.START,
        session = startCommand.session.copy(
          updatedAtEpochMs = phoneEpochAtResume,
          isRunning = true,
          elapsedMs = 10_000L,
        ),
      ),
    )
    assertEquals(11_900L, engine.state.value!!.elapsedMs)
  }

  @Test
  fun repeatedFreshStartDoesNotOverwriteTighterClockSkewEstimate() {
    val phoneEpochAtStart = 1_700_000_000_000L
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = phoneEpochAtStart + 4_050L) // +50ms transit
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    val startCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "skew-repeat-start",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = phoneEpochAtStart,
        mode = WatchBrewMode.FREE_BREW,
        isRunning = true,
        isFinished = false,
        elapsedMs = 0L,
        recipe = sampleRecipe,
      ),
    )
    engine.applyRemoteCommand(startCommand)
    assertEquals(0L, engine.state.value!!.elapsedMs)

    // Slower duplicate fresh START (+800ms transit -> rawSkew = +4,800ms) must NOT loosen calibrated +4,050ms
    val phoneEpochRepeat = phoneEpochAtStart + 1_000L
    clock.epochMs = phoneEpochRepeat + 4_800L
    engine.applyRemoteCommand(
      startCommand.copy(session = startCommand.session.copy(updatedAtEpochMs = phoneEpochRepeat, elapsedMs = 0L)),
    )
    assertEquals(0L, engine.state.value!!.elapsedMs)

    // Later resume at +1,050ms transit (rawSkew = +5,050ms) extrapolates against tighter +4,050ms -> +1,000ms
    val phoneEpochResume = phoneEpochAtStart + 10_000L
    clock.epochMs = phoneEpochResume + 5_050L
    engine.applyRemoteCommand(
      startCommand.copy(session = startCommand.session.copy(updatedAtEpochMs = phoneEpochResume, elapsedMs = 10_000L)),
    )
    assertEquals(11_000L, engine.state.value!!.elapsedMs)
  }

  @Test
  fun delayedFreshStartTightensOnFasterSubsequentPacket() {
    val phoneEpochAtStart = 1_700_000_000_000L
    // Delayed fresh start arrives 3,000ms late with +4,000ms clock skew (rawSkew = +7,000ms)
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = phoneEpochAtStart + 7_000L)
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    val startCommand = WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = WatchTimerAction.START,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = "skew-delayed-start",
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = phoneEpochAtStart,
        mode = WatchBrewMode.FREE_BREW,
        isRunning = true,
        isFinished = false,
        elapsedMs = 0L,
        recipe = sampleRecipe,
      ),
    )
    engine.applyRemoteCommand(startCommand)
    assertEquals(0L, engine.state.value!!.elapsedMs)

    // Faster packet (+100ms transit -> rawSkew = +4,100ms) tightens calibration immediately
    val phoneEpochFast = phoneEpochAtStart + 5_000L
    clock.epochMs = phoneEpochFast + 4_100L
    engine.applyRemoteCommand(
      startCommand.copy(session = startCommand.session.copy(updatedAtEpochMs = phoneEpochFast, elapsedMs = 5_000L)),
    )
    assertEquals(5_000L, engine.state.value!!.elapsedMs)

    // Subsequent delayed resume (+1,100ms transit -> rawSkew = +5,100ms) compensates +1,000ms against +4,100ms
    val phoneEpochResume = phoneEpochAtStart + 10_000L
    clock.epochMs = phoneEpochResume + 5_100L
    engine.applyRemoteCommand(
      startCommand.copy(session = startCommand.session.copy(updatedAtEpochMs = phoneEpochResume, elapsedMs = 10_000L)),
    )
    assertEquals(11_000L, engine.state.value!!.elapsedMs)
  }

  @Test
  fun uncalibratedMidStageJoinPreservesWallClockExtrapolation() {
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = 1_700_000_033_000L)
    val engine = BrewTimerEngine(BrewHapticEngine(RecordingPerformer()), clock)

    engine.applyRemoteCommand(
      WatchCommandPayload(
        schemaVersion = WATCH_CONTRACT_VERSION,
        action = WatchTimerAction.SYNC_STATE,
        session = WatchSessionState(
          schemaVersion = WATCH_CONTRACT_VERSION,
          sessionId = "mid-stage-sync",
          origin = WatchCommandOrigin.PHONE,
          updatedAtEpochMs = 1_700_000_030_000L,
          mode = WatchBrewMode.RECIPE,
          isRunning = true,
          isFinished = false,
          elapsedMs = 30_000L,
          recipe = sampleRecipe,
        ),
      ),
    )

    assertEquals(33_000L, engine.state.value!!.elapsedMs)
  }
}
