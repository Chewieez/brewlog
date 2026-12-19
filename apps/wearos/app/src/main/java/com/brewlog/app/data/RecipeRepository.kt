package com.brewlog.app.data

import android.content.Context
import com.brewlog.app.model.PresetAssetBundle
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchRecipeLibrary
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchWeightUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class RecipeRepository(
  private val assetOpener: () -> InputStream,
  private val storageFile: File,
) {
  constructor(context: Context) : this(
    assetOpener = { context.assets.open(PRESET_ASSET_NAME) },
    storageFile = File(context.filesDir, SYNCED_STORAGE_NAME),
  )

  private val writeLock = Any()

  private val presetBundle: PresetAssetBundle by lazy { loadPresetBundle() }

  val freeBrewRecipe: WatchRecipe
    get() = presetBundle.freeBrewRecipe

  private val _libraryState: MutableStateFlow<WatchRecipeLibrary> = MutableStateFlow(loadInitialLibrary())
  val libraryState: StateFlow<WatchRecipeLibrary> = _libraryState.asStateFlow()

  private fun loadPresetBundle(): PresetAssetBundle {
    val raw = assetOpener().use { stream ->
      stream.bufferedReader(StandardCharsets.UTF_8).readText()
    }
    return WatchContractJson.decodePresetAssetBundle(raw)
  }

  private fun fallbackLibrary(): WatchRecipeLibrary {
    return WatchRecipeLibrary(
      schemaVersion = WATCH_CONTRACT_VERSION,
      updatedAtEpochMs = 0L,
      recipes = presetBundle.recipes,
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )
  }

  private fun loadInitialLibrary(): WatchRecipeLibrary {
    if (storageFile.exists()) {
      val cached = try {
        val raw = storageFile.readText(StandardCharsets.UTF_8)
        WatchContractJson.decodeRecipeLibraryOrNull(raw)?.takeIf { it.recipes.isNotEmpty() }
      } catch (_: Exception) {
        null
      }
      if (cached != null) {
        return cached
      }
    }
    return fallbackLibrary()
  }

  fun saveSyncedLibrary(rawJson: String): Boolean {
    val decoded = WatchContractJson.decodeRecipeLibraryOrNull(rawJson) ?: return false
    if (decoded.recipes.isEmpty()) return false

    synchronized(writeLock) {
      val current = _libraryState.value
      if (decoded.updatedAtEpochMs <= current.updatedAtEpochMs) {
        return false
      }

      val parent = storageFile.parentFile
      if (parent != null && !parent.exists()) {
        parent.mkdirs()
      }

      val tmpFile = File(parent ?: storageFile.absoluteFile.parentFile, "${storageFile.name}.tmp")
      val canonical = WatchContractJson.encodeRecipeLibrary(decoded)
      tmpFile.writeText(canonical, StandardCharsets.UTF_8)

      try {
        Files.move(
          tmpFile.toPath(),
          storageFile.toPath(),
          StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE,
        )
      } catch (_: Exception) {
        Files.move(
          tmpFile.toPath(),
          storageFile.toPath(),
          StandardCopyOption.REPLACE_EXISTING,
        )
      }

      _libraryState.value = decoded
      return true
    }
  }

  fun getRecipeById(id: String): WatchRecipe? {
    if (id == freeBrewRecipe.id) return freeBrewRecipe
    return _libraryState.value.recipes.firstOrNull { it.id == id }
  }

  companion object {
    private const val PRESET_ASSET_NAME = "preset_recipes.json"
    private const val SYNCED_STORAGE_NAME = "synced_recipes.json"
  }
}
