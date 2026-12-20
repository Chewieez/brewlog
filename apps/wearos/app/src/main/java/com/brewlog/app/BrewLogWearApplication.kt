package com.brewlog.app

import android.app.Application
import android.content.Context
import com.brewlog.app.data.RecipeRepository
import com.brewlog.app.datalayer.PhoneSyncCoordinator
import com.brewlog.app.datalayer.WearDataLayerClient
import com.brewlog.app.haptics.AndroidHapticPerformer
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.timer.BrewTimerEngine
import kotlinx.coroutines.flow.MutableStateFlow

class BrewLogWearApplication : Application() {
  val recipeRepository: RecipeRepository by lazy { RecipeRepository(this) }
  val hapticEngine: BrewHapticEngine by lazy {
    val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val initialEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
    BrewHapticEngine(
      performer = AndroidHapticPerformer(this),
      initialEnabled = initialEnabled,
      onEnabledChanged = { enabled ->
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
      },
    )
  }
  val timerEngine: BrewTimerEngine by lazy { BrewTimerEngine(hapticEngine) }
  val dataLayerClient: WearDataLayerClient by lazy { WearDataLayerClient(this) }
  val phoneSyncCoordinator: PhoneSyncCoordinator by lazy {
    PhoneSyncCoordinator(
      recipeRepository = recipeRepository,
      timerEngine = timerEngine,
      hapticEngine = hapticEngine,
      outboundSender = dataLayerClient,
    )
  }

  val isMainActivityForeground = MutableStateFlow(false)

  companion object {
    private const val PREFS_NAME = "brewlog_wear_prefs"
    private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
  }
}
