package com.brewlog.app.datalayer

import android.content.Context
import android.net.Uri
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchContractJson
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.nio.charset.StandardCharsets

class WearDataLayerClient(
  private val context: Context,
) : OutboundCommandSender {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun sendCommand(payload: WatchCommandPayload) {
    val encoded = WatchContractJson.encodeCommandPayload(payload)
    val bytes = encoded.toByteArray(StandardCharsets.UTF_8)
    scope.launch {
      try {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        val messageClient = Wearable.getMessageClient(context)
        for (node in nodes) {
          try {
            messageClient.sendMessage(node.id, PATH_COMMAND, bytes).await()
          } catch (_: Exception) {
            // Continue sending to remaining nodes even if one node fails
          }
        }
      } catch (_: Exception) {
        // Ignore transient Wear DataLayer failures when phone is out of range
      }
    }
  }

  suspend fun pullLatestSyncedData(coordinator: PhoneSyncCoordinator): IncomingCommandOutcome? {
    var sessionOutcome: IncomingCommandOutcome? = null
    try {
      val dataClient = Wearable.getDataClient(context)
      val recipeItems = dataClient.getDataItems(Uri.parse("wear://*$PATH_RECIPES")).await()
      try {
        for (item in recipeItems) {
          val payload = DataMapItem.fromDataItem(item).dataMap.getString(KEY_PAYLOAD)
          if (!payload.isNullOrEmpty()) {
            coordinator.handleRecipesSync(payload)
          }
        }
      } finally {
        recipeItems.release()
      }

      val sessionItems = dataClient.getDataItems(Uri.parse("wear://*$PATH_ACTIVE_SESSION")).await()
      try {
        for (item in sessionItems) {
          val payload = DataMapItem.fromDataItem(item).dataMap.getString(KEY_PAYLOAD)
          if (!payload.isNullOrEmpty()) {
            val outcome = coordinator.handleIncomingCommand(payload)
            if (outcome !is IncomingCommandOutcome.Ignored) {
              sessionOutcome = outcome
            }
          }
        }
      } finally {
        sessionItems.release()
      }
    } catch (_: Exception) {
      // Offline / no Play Services Wearable available
    }
    return sessionOutcome
  }

  companion object {
    const val PATH_RECIPES = "/brewlog/recipes"
    const val PATH_ACTIVE_SESSION = "/brewlog/active_session"
    const val PATH_COMMAND = "/brewlog/command"
    const val KEY_PAYLOAD = "payload"
  }
}
