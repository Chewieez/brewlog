package com.brewlog.app.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

const val WATCH_CONTRACT_VERSION = 1

@Serializable
enum class WatchBrewMode {
  @SerialName("recipe")
  RECIPE,

  @SerialName("free_brew")
  FREE_BREW,
}

@Serializable
enum class WatchCommandOrigin {
  @SerialName("phone")
  PHONE,

  @SerialName("watch")
  WATCH,
}

@Serializable
enum class WatchTimerAction {
  @SerialName("start")
  START,

  @SerialName("pause")
  PAUSE,

  @SerialName("reset")
  RESET,

  @SerialName("finish")
  FINISH,

  @SerialName("sync_state")
  SYNC_STATE,

  @SerialName("record_split")
  RECORD_SPLIT,
}

@Serializable
enum class WatchWeightUnit {
  @SerialName("metric")
  METRIC,

  @SerialName("imperial")
  IMPERIAL,
}

@Serializable
enum class WatchTempUnit {
  @SerialName("celsius")
  CELSIUS,

  @SerialName("fahrenheit")
  FAHRENHEIT,
}

@Serializable
data class WatchStage(
  val id: String,
  val name: String,
  val startSecond: Int,
  val durationSeconds: Int,
  val targetWaterWeightGrams: Double,
  val instruction: String,
  val stageType: String,
)

@Serializable
data class WatchRecipe(
  val id: String,
  val name: String,
  val brewMethod: String,
  val coffeeDoseGrams: Double,
  val waterAmountGrams: Double,
  val ratio: Double,
  val grindSize: String,
  val waterTempCelsius: Double,
  val totalTimeSeconds: Int,
  val isPreset: Boolean = false,
  val isFavorite: Boolean = false,
  val stages: List<WatchStage> = emptyList(),
)

@Serializable
data class WatchRecipeLibrary(
  val schemaVersion: Int,
  val updatedAtEpochMs: Long,
  val recipes: List<WatchRecipe>,
  val weightUnit: WatchWeightUnit = WatchWeightUnit.METRIC,
  val temperatureUnit: WatchTempUnit = WatchTempUnit.CELSIUS,
)

@Serializable
data class WatchSplit(
  val id: String,
  val second: Int,
  val intervalSeconds: Int,
  val label: String,
  val tag: String? = null,
  val waterWeightGrams: Double? = null,
)

@Serializable
data class WatchSessionState(
  val schemaVersion: Int,
  val sessionId: String,
  val origin: WatchCommandOrigin,
  val updatedAtEpochMs: Long,
  val mode: WatchBrewMode,
  val isRunning: Boolean,
  val isFinished: Boolean,
  val elapsedMs: Long,
  val recipe: WatchRecipe,
  val splits: List<WatchSplit> = emptyList(),
  val weightUnit: WatchWeightUnit = WatchWeightUnit.METRIC,
  val temperatureUnit: WatchTempUnit = WatchTempUnit.CELSIUS,
)

@Serializable
data class WatchCommandPayload(
  val schemaVersion: Int,
  val action: WatchTimerAction,
  val session: WatchSessionState,
)

@Serializable
data class PresetAssetBundle(
  val schemaVersion: Int,
  val freeBrewRecipe: WatchRecipe,
  val recipes: List<WatchRecipe>,
)

@OptIn(ExperimentalSerializationApi::class)
object WatchContractJson {
  val json: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
  }

  fun decodeCommandPayload(raw: String): WatchCommandPayload {
    return json.decodeFromString<WatchCommandPayload>(raw)
  }

  fun decodeCommandPayloadOrNull(raw: String): WatchCommandPayload? {
    return try {
      val decoded = json.decodeFromString<WatchCommandPayload>(raw)
      if (decoded.schemaVersion == WATCH_CONTRACT_VERSION &&
        decoded.session.schemaVersion == WATCH_CONTRACT_VERSION &&
        decoded.session.sessionId.isNotBlank()
      ) {
        decoded
      } else {
        null
      }
    } catch (_: Exception) {
      null
    }
  }

  fun decodeRecipeLibraryOrNull(raw: String): WatchRecipeLibrary? {
    return try {
      val decoded = json.decodeFromString<WatchRecipeLibrary>(raw)
      if (decoded.schemaVersion == WATCH_CONTRACT_VERSION) decoded else null
    } catch (_: Exception) {
      null
    }
  }

  fun decodePresetAssetBundle(raw: String): PresetAssetBundle {
    return json.decodeFromString<PresetAssetBundle>(raw)
  }

  fun encodeCommandPayload(payload: WatchCommandPayload): String {
    return json.encodeToString(payload)
  }

  fun encodeRecipeLibrary(library: WatchRecipeLibrary): String {
    return json.encodeToString(library)
  }
}

private const val GRAMS_PER_OUNCE = 28.349523125

fun formatWatchWeight(grams: Double, unit: WatchWeightUnit): String {
  return when (unit) {
    WatchWeightUnit.METRIC -> {
      val rounded = grams.roundToInt()
      if (abs(grams - rounded) < 0.05) {
        "${rounded}g"
      } else {
        String.format(Locale.US, "%.1fg", grams)
      }
    }
    WatchWeightUnit.IMPERIAL -> {
      val oz = grams / GRAMS_PER_OUNCE
      String.format(Locale.US, "%.1f oz", oz)
    }
  }
}

fun formatWatchTemperature(celsius: Int, unit: WatchTempUnit): String {
  return formatWatchTemperature(celsius.toDouble(), unit)
}

fun formatWatchTemperature(celsius: Double, unit: WatchTempUnit): String {
  return when (unit) {
    WatchTempUnit.CELSIUS -> "${celsius.roundToInt()}°C"
    WatchTempUnit.FAHRENHEIT -> {
      val fahrenheit = (celsius * 9.0 / 5.0) + 32.0
      "${fahrenheit.roundToInt()}°F"
    }
  }
}

fun formatTimerClock(totalSeconds: Int): String {
  val clamped = maxOf(0, totalSeconds)
  val minutes = clamped / 60
  val seconds = clamped % 60
  return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

fun formatBrewMethodLabel(brewMethod: String): String {
  return when (brewMethod.lowercase(Locale.US)) {
    "v60" -> "V60"
    "aeropress" -> "AeroPress"
    "chemex" -> "Chemex"
    "french-press" -> "French Press"
    "espresso" -> "Espresso"
    "flair" -> "Flair"
    "kalita-wave" -> "Kalita Wave"
    "origami" -> "Origami"
    "clever-dripper" -> "Clever"
    "moka-pot" -> "Moka Pot"
    "cold-brew" -> "Cold Brew"
    else -> brewMethod.replace('-', ' ').replaceFirstChar { it.uppercaseChar() }
  }
}
