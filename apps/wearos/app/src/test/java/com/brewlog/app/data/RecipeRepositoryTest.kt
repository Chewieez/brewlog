package com.brewlog.app.data

import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchWeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream

class RecipeRepositoryTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun openBundledPresets(): FileInputStream {
    val assetFile = File("src/main/assets/preset_recipes.json")
    return FileInputStream(assetFile)
  }

  @Test
  fun initializesFromBundledPresetsWhenSyncedFileMissing() {
    val storageFile = File(tempFolder.root, "synced_recipes.json")
    val repo = RecipeRepository(assetOpener = { openBundledPresets() }, storageFile = storageFile)

    val library = repo.libraryState.value
    assertEquals(WATCH_CONTRACT_VERSION, library.schemaVersion)
    assertEquals(4, library.recipes.size)
    assertEquals(WatchWeightUnit.METRIC, library.weightUnit)
    assertEquals(WatchTempUnit.CELSIUS, library.temperatureUnit)
    assertEquals("preset-free-brew-default", repo.freeBrewRecipe.id)
    assertNotNull(repo.getRecipeById("preset-v60-hoffmann"))
  }

  @Test
  fun savesSyncedLibraryAtomicallyAndPersistsAcrossInstances() {
    val storageFile = File(tempFolder.root, "synced_recipes.json")
    val repo1 = RecipeRepository(assetOpener = { openBundledPresets() }, storageFile = storageFile)

    val syncedJson = """
      {
        "schemaVersion": 1,
        "updatedAtEpochMs": 1700000001000,
        "weightUnit": "imperial",
        "temperatureUnit": "fahrenheit",
        "recipes": [
          {
            "id": "custom-rec-1",
            "name": "Morning Origami",
            "brewMethod": "origami",
            "coffeeDoseGrams": 18.0,
            "waterAmountGrams": 288.0,
            "ratio": 16.0,
            "grindSize": "Medium",
            "waterTempCelsius": 95,
            "totalTimeSeconds": 180,
            "isPreset": false,
            "isFavorite": true,
            "stages": []
          }
        ]
      }
    """.trimIndent()

    assertTrue(repo1.saveSyncedLibrary(syncedJson))
    assertEquals(1, repo1.libraryState.value.recipes.size)
    assertEquals("custom-rec-1", repo1.libraryState.value.recipes.first().id)
    assertEquals(WatchWeightUnit.IMPERIAL, repo1.libraryState.value.weightUnit)
    assertEquals(WatchTempUnit.FAHRENHEIT, repo1.libraryState.value.temperatureUnit)
    assertTrue(storageFile.exists())

    val repo2 = RecipeRepository(assetOpener = { openBundledPresets() }, storageFile = storageFile)
    assertEquals(1, repo2.libraryState.value.recipes.size)
    assertEquals("Morning Origami", repo2.getRecipeById("custom-rec-1")?.name)
    assertEquals(WatchWeightUnit.IMPERIAL, repo2.libraryState.value.weightUnit)
    assertEquals(WatchTempUnit.FAHRENHEIT, repo2.libraryState.value.temperatureUnit)
  }

  @Test
  fun rejectsMalformedUnsupportedAndStaleSnapshotsWithoutOverwritingValidData() {
    val storageFile = File(tempFolder.root, "synced_recipes.json")
    val repo = RecipeRepository(assetOpener = { openBundledPresets() }, storageFile = storageFile)

    val validSnapshot = """
      {
        "schemaVersion": 1,
        "updatedAtEpochMs": 1700000005000,
        "weightUnit": "metric",
        "temperatureUnit": "celsius",
        "recipes": [
          {
            "id": "custom-rec-valid",
            "name": "Valid Recipe",
            "brewMethod": "v60",
            "coffeeDoseGrams": 20.0,
            "waterAmountGrams": 320.0,
            "ratio": 16.0,
            "grindSize": "Medium",
            "waterTempCelsius": 96,
            "totalTimeSeconds": 180,
            "isPreset": false,
            "stages": []
          }
        ]
      }
    """.trimIndent()
    assertTrue(repo.saveSyncedLibrary(validSnapshot))

    assertFalse(repo.saveSyncedLibrary("{not-json"))
    assertFalse(
      repo.saveSyncedLibrary(
        validSnapshot.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
      )
    )
    assertFalse(
      repo.saveSyncedLibrary(
        validSnapshot.replace("1700000005000", "1700000005000")
      )
    )
    assertFalse(
      repo.saveSyncedLibrary(
        validSnapshot.replace("1700000005000", "1700000004000")
      )
    )

    assertEquals(1, repo.libraryState.value.recipes.size)
    assertEquals("custom-rec-valid", repo.libraryState.value.recipes.first().id)
  }

  @Test
  fun fallsBackToBundledPresetsWhenSyncedFileIsCorrupt() {
    val storageFile = File(tempFolder.root, "synced_recipes.json")
    storageFile.writeText("{truncated-corrupt-json")

    val repo = RecipeRepository(assetOpener = { openBundledPresets() }, storageFile = storageFile)
    assertEquals(4, repo.libraryState.value.recipes.size)
    assertNotNull(repo.getRecipeById("preset-v60-hoffmann"))
  }
}
