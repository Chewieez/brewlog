package com.brewlog.weardatalayer

import androidx.core.os.bundleOf
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import expo.modules.kotlin.functions.Coroutine
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import kotlinx.coroutines.tasks.await
import java.nio.charset.StandardCharsets

internal object WearDataLayerBridge {
  @Volatile
  private var listener: ((String) -> Unit)? = null

  fun setListener(callback: (String) -> Unit) {
    listener = callback
  }

  fun clearListener() {
    listener = null
  }

  fun dispatchWatchCommand(jsonPayload: String) {
    listener?.invoke(jsonPayload)
  }
}

class WearDataLayerModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("WearDataLayer")

    Events("onWatchCommand")

    OnStartObserving("onWatchCommand") {
      WearDataLayerBridge.setListener { jsonPayload ->
        sendEvent("onWatchCommand", bundleOf("payload" to jsonPayload))
      }
    }

    OnStopObserving("onWatchCommand") {
      WearDataLayerBridge.clearListener()
    }

    OnDestroy {
      WearDataLayerBridge.clearListener()
    }

    AsyncFunction("isWatchAvailableAsync") Coroutine { ->
      val context = appContext.reactContext ?: return@Coroutine false
      try {
        val capabilityInfo = Wearable.getCapabilityClient(context)
          .getCapability(WEAR_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
          .await()
        capabilityInfo.nodes.isNotEmpty()
      } catch (_: Exception) {
        false
      }
    }

    AsyncFunction("syncRecipeLibraryAsync") Coroutine { json: String ->
      val context = appContext.reactContext ?: return@Coroutine false
      try {
        val putRequest = PutDataMapRequest.create(PATH_RECIPES).apply {
          dataMap.putString(KEY_PAYLOAD, json)
          dataMap.putLong(KEY_UPDATED_AT, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        Wearable.getDataClient(context).putDataItem(putRequest).await()
        true
      } catch (_: Exception) {
        false
      }
    }

    AsyncFunction("sendSessionCommandAsync") Coroutine { json: String ->
      val context = appContext.reactContext ?: return@Coroutine false
      try {
        val putRequest = PutDataMapRequest.create(PATH_ACTIVE_SESSION).apply {
          dataMap.putString(KEY_PAYLOAD, json)
          dataMap.putLong(KEY_UPDATED_AT, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(context).putDataItem(putRequest).await()

        val capabilityInfo = Wearable.getCapabilityClient(context)
          .getCapability(WEAR_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
          .await()
        val messageClient = Wearable.getMessageClient(context)
        val payloadBytes = json.toByteArray(StandardCharsets.UTF_8)

        for (node in capabilityInfo.nodes) {
          try {
            messageClient.sendMessage(node.id, PATH_COMMAND, payloadBytes).await()
          } catch (_: Exception) {
            // Continue sending to remaining connected nodes even if one node fails
          }
        }
        true
      } catch (_: Exception) {
        false
      }
    }
  }

  companion object {
    private const val WEAR_CAPABILITY = "brewlog_wear_app"
    private const val PATH_RECIPES = "/brewlog/recipes"
    private const val PATH_ACTIVE_SESSION = "/brewlog/active_session"
    private const val PATH_COMMAND = "/brewlog/command"
    private const val KEY_PAYLOAD = "payload"
    private const val KEY_UPDATED_AT = "updatedAt"
  }
}
