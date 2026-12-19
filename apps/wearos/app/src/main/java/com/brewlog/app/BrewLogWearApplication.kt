package com.brewlog.app

import android.app.Application
import com.brewlog.app.data.RecipeRepository
import com.brewlog.app.datalayer.PhoneSyncCoordinator
import com.brewlog.app.datalayer.WearDataLayerClient
import com.brewlog.app.haptics.AndroidHapticPerformer
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.timer.BrewTimerEngine
import kotlinx.coroutines.flow.MutableStateFlow

class BrewLogWearApplication : Application() {
  val recipeRepository: RecipeRepository by lazy { RecipeRepository(this) }
  val hapticEngine: BrewHapticEngine by lazy { BrewHapticEngine(AndroidHapticPerformer(this)) }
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
}
