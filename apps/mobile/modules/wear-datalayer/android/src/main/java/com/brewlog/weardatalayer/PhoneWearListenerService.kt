package com.brewlog.weardatalayer

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import java.nio.charset.StandardCharsets

class PhoneWearListenerService : WearableListenerService() {
  override fun onMessageReceived(messageEvent: MessageEvent) {
    if (messageEvent.path == "/brewlog/command") {
      val json = String(messageEvent.data, StandardCharsets.UTF_8)
      WearDataLayerBridge.dispatchWatchCommand(json)
    }
  }

  override fun onDataChanged(dataEvents: DataEventBuffer) {
    for (event in dataEvents) {
      if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == "/brewlog/command") {
        val payload = DataMapItem.fromDataItem(event.dataItem).dataMap.getString("payload")
        if (!payload.isNullOrEmpty()) {
          WearDataLayerBridge.dispatchWatchCommand(payload)
        }
      }
    }
  }
}
