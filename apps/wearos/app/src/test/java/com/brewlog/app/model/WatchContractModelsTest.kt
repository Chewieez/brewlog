package com.brewlog.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchContractModelsTest {
  @Test
  fun decodesWatchCommandPayloadWithStagesAndSplits() {
    val raw = """
      {
        "schemaVersion": 1,
        "action": "start",
        "session": {
          "schemaVersion": 1,
          "sessionId": "sess-123",
          "origin": "phone",
          "updatedAtEpochMs": 1700000000000,
          "mode": "recipe",
          "isRunning": true,
          "isFinished": false,
          "elapsedMs": 15000,
          "recipe": {
            "id": "preset-v60-hoffmann",
            "name": "Ultimate V60",
            "brewMethod": "v60",
            "coffeeDoseGrams": 30.0,
            "waterAmountGrams": 500.0,
            "ratio": 16.67,
            "grindSize": "Medium-Fine",
            "waterTempCelsius": 98,
            "totalTimeSeconds": 210,
            "isPreset": true,
            "isFavorite": true,
            "stages": [
              {
                "id": "s1",
                "name": "Bloom",
                "startSecond": 0,
                "durationSeconds": 45,
                "targetWaterWeightGrams": 60.0,
                "instruction": "Pour 60g quickly.",
                "stageType": "bloom"
              }
            ]
          },
          "splits": [
            {
              "id": "sp1",
              "second": 45,
              "intervalSeconds": 45,
              "label": "Bloom",
              "tag": "bloom",
              "waterWeightGrams": 60.0
            }
          ],
          "weightUnit": "metric",
          "temperatureUnit": "celsius"
        }
      }
    """.trimIndent()

    val decoded = WatchContractJson.decodeCommandPayload(raw)
    assertEquals(1, decoded.schemaVersion)
    assertEquals(WatchTimerAction.START, decoded.action)
    assertEquals(WatchCommandOrigin.PHONE, decoded.session.origin)
    assertEquals("sess-123", decoded.session.sessionId)
    assertEquals(1, decoded.session.recipe.stages.size)
    assertEquals(1, decoded.session.splits.size)
    assertEquals(WatchWeightUnit.METRIC, decoded.session.weightUnit)
    assertEquals(WatchTempUnit.CELSIUS, decoded.session.temperatureUnit)
  }

  @Test
  fun formatsWatchWeightTemperatureAndTimerClock() {
    assertEquals("60g", formatWatchWeight(60.0, WatchWeightUnit.METRIC))
    assertEquals("2.1 oz", formatWatchWeight(60.0, WatchWeightUnit.IMPERIAL))
    assertEquals("98°C", formatWatchTemperature(98, WatchTempUnit.CELSIUS))
    assertEquals("208°F", formatWatchTemperature(98, WatchTempUnit.FAHRENHEIT))
    assertEquals("03:30", formatTimerClock(210))
  }
}
