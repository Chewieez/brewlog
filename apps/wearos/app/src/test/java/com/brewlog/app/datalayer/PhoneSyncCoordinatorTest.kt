package com.brewlog.app.datalayer

import com.brewlog.app.data.RecipeRepository
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.haptics.HapticCue
import com.brewlog.app.haptics.HapticPerformer
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchCommandOrigin
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchSessionState
import com.brewlog.app.model.WatchStage
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchTimerAction
import com.brewlog.app.model.WatchWeightUnit
import com.brewlog.app.timer.BrewTimerEngine
import com.brewlog.app.timer.TimerClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream

class PhoneSyncCoordinatorTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private class FakeClock(
    var realtimeMs: Long = 10_000L,
    var epochMs: Long = 1_700_000_000_000L,
  ) : TimerClock {
    override fun elapsedRealtimeMs(): Long = realtimeMs
    override fun currentTimeEpochMs(): Long = epochMs
  }

  private class RecordingPerformer : HapticPerformer {
    val cues = mutableListOf<HapticCue>()
    override fun perform(cue: HapticCue) {
      cues.add(cue)
    }
  }

  private class RecordingSender : OutboundCommandSender {
    val sent = mutableListOf<WatchCommandPayload>()
    override fun sendCommand(payload: WatchCommandPayload) {
      sent.add(payload)
    }
  }

  private val sampleRecipe = WatchRecipe(
    id = "preset-v60-hoffmann",
    name = "Ultimate V60",
    brewMethod = "v60",
    coffeeDoseGrams = 30.0,
    waterAmountGrams = 500.0,
    ratio = 16.67,
    grindSize = "Medium-Fine",
    waterTempCelsius = 98.0,
    totalTimeSeconds = 210,
    isPreset = true,
    stages = listOf(
      WatchStage("s1", "Bloom", 0, 45, 60.0, "Pour 60g", "bloom"),
    ),
  )

  private fun createCoordinator(): Triple<PhoneSyncCoordinator, RecordingPerformer, RecordingSender> {
    val storage = File(tempFolder.root, "synced_recipes.json")
    val repo = RecipeRepository(
      assetOpener = { FileInputStream(File("src/main/assets/preset_recipes.json")) },
      storageFile = storage,
    )
    val performer = RecordingPerformer()
    val hapticEngine = BrewHapticEngine(performer)
    val timerEngine = BrewTimerEngine(hapticEngine, FakeClock())
    val sender = RecordingSender()
    val coordinator = PhoneSyncCoordinator(repo, timerEngine, hapticEngine, sender)
    return Triple(coordinator, performer, sender)
  }

  private fun phoneCommand(action: WatchTimerAction, sessionId: String = "phone-1"): WatchCommandPayload {
    return WatchCommandPayload(
      schemaVersion = WATCH_CONTRACT_VERSION,
      action = action,
      session = WatchSessionState(
        schemaVersion = WATCH_CONTRACT_VERSION,
        sessionId = sessionId,
        origin = WatchCommandOrigin.PHONE,
        updatedAtEpochMs = 1_700_000_000_000L,
        mode = WatchBrewMode.RECIPE,
        isRunning = action == WatchTimerAction.START,
        isFinished = action == WatchTimerAction.FINISH,
        elapsedMs = 0L,
        recipe = sampleRecipe,
        splits = emptyList(),
        weightUnit = WatchWeightUnit.METRIC,
        temperatureUnit = WatchTempUnit.CELSIUS,
      ),
    )
  }

  @Test
  fun updatesRecipeRepositorySilentlyWithoutHaptics() {
    val (coordinator, performer, sender) = createCoordinator()

    val libraryJson = """
      {
        "schemaVersion": 1,
        "updatedAtEpochMs": 1700000009000,
        "weightUnit": "imperial",
        "temperatureUnit": "fahrenheit",
        "recipes": [
          {
            "id": "custom-1",
            "name": "Custom Chemex",
            "brewMethod": "chemex",
            "coffeeDoseGrams": 42.0,
            "waterAmountGrams": 700.0,
            "ratio": 16.67,
            "grindSize": "Medium-Coarse",
            "waterTempCelsius": 96,
            "totalTimeSeconds": 270,
            "isPreset": false,
            "stages": []
          }
        ]
      }
    """.trimIndent()

    assertTrue(coordinator.handleRecipesSync(libraryJson))
    assertEquals("Custom Chemex", coordinator.recipeRepository.getRecipeById("custom-1")?.name)
    assertTrue(performer.cues.isEmpty())
    assertTrue(sender.sent.isEmpty())
  }

  @Test
  fun incomingPhoneStartWhenIdleLoadsSessionTriggersAlertAndRequestsHeadsUp() {
    val (coordinator, performer, _) = createCoordinator()

    val outcome = coordinator.handleIncomingCommand(
      WatchContractJson.encodeCommandPayload(phoneCommand(WatchTimerAction.START, "phone-idle-1"))
    )

    assertTrue(outcome is IncomingCommandOutcome.NotifyHeadsUp)
    val state = coordinator.timerEngine.state.value!!
    assertEquals("phone-idle-1", state.sessionId)
    assertTrue(state.isPhoneLinkedSession)
    assertTrue(state.isRunning)
    assertEquals(listOf(HapticCue.PHONE_SYNC_ALERT), performer.cues)
  }

  @Test
  fun incomingPhoneStartDoesNotClobberActiveStandaloneBrewAndPromptsSwitchConflict() {
    val (coordinator, performer, _) = createCoordinator()
    coordinator.timerEngine.startStandalone(sampleRecipe, WatchBrewMode.RECIPE)
    coordinator.timerEngine.pause()
    val standaloneId = coordinator.timerEngine.state.value!!.sessionId
    performer.cues.clear()

    val incoming = phoneCommand(WatchTimerAction.START, "phone-conflict-1")
    val outcome = coordinator.handleIncomingCommand(WatchContractJson.encodeCommandPayload(incoming))

    assertTrue(outcome is IncomingCommandOutcome.PromptSwitchConflict)
    assertEquals(standaloneId, coordinator.timerEngine.state.value!!.sessionId)
    assertFalse(coordinator.timerEngine.state.value!!.isPhoneLinkedSession)
    assertEquals(listOf(HapticCue.PHONE_SYNC_ALERT), performer.cues)

    val confirmed = coordinator.confirmSwitchToPhoneBrew(
      (outcome as IncomingCommandOutcome.PromptSwitchConflict).pendingCommand
    )
    assertTrue(confirmed is IncomingCommandOutcome.NotifyHeadsUp)
    assertEquals("phone-conflict-1", coordinator.timerEngine.state.value!!.sessionId)
    assertTrue(coordinator.timerEngine.state.value!!.isPhoneLinkedSession)
  }

  @Test
  fun emitsOutboundCommandsOnlyWhenSessionIsPhoneLinkedAndNotOnLocalClear() {
    val (coordinator, _, sender) = createCoordinator()

    // Standalone watch brew stays local
    coordinator.timerEngine.startStandalone(sampleRecipe, WatchBrewMode.FREE_BREW)
    coordinator.recordSplitFromWatch()
    coordinator.pauseFromWatch()
    coordinator.resumeFromWatch()
    coordinator.finishFromWatch()
    assertTrue(sender.sent.isEmpty())

    coordinator.clearSessionLocal()
    assertNull(coordinator.timerEngine.state.value)
    assertTrue(sender.sent.isEmpty())

    // Phone-linked session emits watch -> phone actions, except clearSessionLocal()
    coordinator.handleIncomingCommand(
      WatchContractJson.encodeCommandPayload(phoneCommand(WatchTimerAction.START, "phone-linked-1"))
    )
    coordinator.pauseFromWatch()
    coordinator.resumeFromWatch()
    coordinator.resetFromWatch()
    assertEquals(
      listOf(WatchTimerAction.PAUSE, WatchTimerAction.START, WatchTimerAction.RESET),
      sender.sent.map { it.action },
    )
    assertTrue(sender.sent.all { it.session.origin == WatchCommandOrigin.WATCH })

    sender.sent.clear()
    coordinator.clearSessionLocal()
    assertTrue(sender.sent.isEmpty())
    assertNull(coordinator.timerEngine.state.value)
  }

  @Test
  fun ignoresStaleActiveSessionAfterDoneClearedSessionLocally() {
    val (coordinator, performer, _) = createCoordinator()
    val startJson = WatchContractJson.encodeCommandPayload(
      phoneCommand(WatchTimerAction.START, "phone-stale-1").let {
        it.copy(session = it.session.copy(mode = WatchBrewMode.FREE_BREW, updatedAtEpochMs = 1_700_000_000_000L))
      }
    )

    val first = coordinator.handleIncomingCommand(startJson)
    assertTrue(first is IncomingCommandOutcome.NotifyHeadsUp)
    coordinator.finishFromWatch()
    coordinator.clearSessionLocal()
    performer.cues.clear()

    // Re-delivering the same /brewlog/active_session DataItem on MainActivity.onResume must not resurrect it
    val replay = coordinator.handleIncomingCommand(startJson)
    assertTrue(replay is IncomingCommandOutcome.Ignored)
    assertNull(coordinator.timerEngine.state.value)
    assertTrue(performer.cues.isEmpty())
  }

  @Test
  fun ignoresExpiredRecipeStartWhenIdle() {
    val storage = File(tempFolder.root, "synced_recipes_expired.json")
    val repo = RecipeRepository(
      assetOpener = { FileInputStream(File("src/main/assets/preset_recipes.json")) },
      storageFile = storage,
    )
    val performer = RecordingPerformer()
    val hapticEngine = BrewHapticEngine(performer)
    // Clock is 300s after command updatedAtEpochMs, well past sampleRecipe.totalTimeSeconds (210s)
    val clock = FakeClock(realtimeMs = 10_000L, epochMs = 1_700_000_300_000L)
    val timerEngine = BrewTimerEngine(hapticEngine, clock)
    val coordinator = PhoneSyncCoordinator(repo, timerEngine, hapticEngine, RecordingSender())

    val outcome = coordinator.handleIncomingCommand(
      WatchContractJson.encodeCommandPayload(phoneCommand(WatchTimerAction.START, "phone-expired-1"))
    )

    assertTrue(outcome is IncomingCommandOutcome.Ignored)
    assertNull(timerEngine.state.value)
    assertTrue(performer.cues.isEmpty())
  }

  @Test
  fun phoneResetClearsPhoneLinkedSessionAndStopsTimer() {
    val (coordinator, _, _) = createCoordinator()
    coordinator.handleIncomingCommand(
      WatchContractJson.encodeCommandPayload(phoneCommand(WatchTimerAction.START, "phone-reset-1"))
    )
    assertNotNull(coordinator.timerEngine.state.value)

    val resetPayload = phoneCommand(WatchTimerAction.RESET, "phone-reset-1").let {
      it.copy(session = it.session.copy(updatedAtEpochMs = 1_700_000_005_000L))
    }
    val outcome = coordinator.handleIncomingCommand(WatchContractJson.encodeCommandPayload(resetPayload))

    assertTrue(outcome is IncomingCommandOutcome.SessionResetByPhone)
    assertNull(coordinator.timerEngine.state.value)
  }

  @Test
  fun deduplicatesDualMessageAndDataDeliveryDuringStandaloneConflict() {
    val (coordinator, performer, _) = createCoordinator()
    coordinator.timerEngine.startStandalone(sampleRecipe, WatchBrewMode.RECIPE)
    performer.cues.clear()

    val startJson = WatchContractJson.encodeCommandPayload(
      phoneCommand(WatchTimerAction.START, "phone-dup-conflict")
    )

    val first = coordinator.handleIncomingCommand(startJson)
    val second = coordinator.handleIncomingCommand(startJson)

    assertTrue(first is IncomingCommandOutcome.PromptSwitchConflict)
    assertTrue(second is IncomingCommandOutcome.Ignored)
    assertEquals(listOf(HapticCue.PHONE_SYNC_ALERT), performer.cues)
  }
}
