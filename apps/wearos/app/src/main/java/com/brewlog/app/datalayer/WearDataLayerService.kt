package com.brewlog.app.datalayer

import com.brewlog.app.BrewLogWearApplication
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.service.BrewTimerForegroundService
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import java.nio.charset.StandardCharsets

class WearDataLayerService : WearableListenerService() {
  override fun onMessageReceived(messageEvent: MessageEvent) {
    if (messageEvent.path != WearDataLayerClient.PATH_COMMAND) return
    val raw = String(messageEvent.data, StandardCharsets.UTF_8)
    handleCommandPayload(raw)
  }

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    val app = application as? BrewLogWearApplication ?: return
    val coordinator = app.phoneSyncCoordinator

    for (event in dataEvents) {
      if (event.type != DataEvent.TYPE_CHANGED) continue
      val path = event.dataItem.uri.path ?: continue
      val payload = DataMapItem.fromDataItem(event.dataItem)
        .dataMap
        .getString(WearDataLayerClient.KEY_PAYLOAD)
      if (payload.isNullOrEmpty()) continue

      when (path) {
        WearDataLayerClient.PATH_RECIPES -> coordinator.handleRecipesSync(payload)
        WearDataLayerClient.PATH_ACTIVE_SESSION,
        WearDataLayerClient.PATH_COMMAND -> handleCommandPayload(payload)
      }
    }
  }

  private fun handleCommandPayload(rawJson: String) {
    val app = application as? BrewLogWearApplication ?: return
    val coordinator = app.phoneSyncCoordinator

    when (val outcome = coordinator.handleIncomingCommand(rawJson)) {
      is IncomingCommandOutcome.NotifyHeadsUp -> {
        BrewTimerForegroundService.startOrSync(this)
        if (!app.isMainActivityForeground.value) {
          BrewTimerForegroundService.postPhoneSyncNotification(this, outcome.session.recipe.name)
        }
      }
      is IncomingCommandOutcome.UpdatedActiveSession -> {
        val state = coordinator.timerEngine.state.value
        if (state != null && !state.isFinished) {
          BrewTimerForegroundService.startOrSync(this)
        } else {
          BrewTimerForegroundService.stop(this)
        }
      }
      is IncomingCommandOutcome.PromptSwitchConflict -> {
        val encodedPending = WatchContractJson.encodeCommandPayload(outcome.pendingCommand)
        BrewTimerForegroundService.postSwitchConflictNotification(
          context = this,
          recipeName = outcome.pendingCommand.session.recipe.name,
          pendingCommandJson = encodedPending,
        )
      }
      is IncomingCommandOutcome.SessionResetByPhone -> {
        BrewTimerForegroundService.cancelSyncNotification(this)
        BrewTimerForegroundService.stop(this)
      }
      IncomingCommandOutcome.Ignored -> Unit
    }
  }
}
