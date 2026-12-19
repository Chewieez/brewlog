package com.brewlog.app

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.brewlog.app.datalayer.IncomingCommandOutcome
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.service.BrewTimerForegroundService
import com.brewlog.app.theme.BrewLogWearTheme
import com.brewlog.app.timer.BrewTimerUnits
import com.brewlog.app.ui.ActiveBrewScreen
import com.brewlog.app.ui.BrewCompleteScreen
import com.brewlog.app.ui.HomeScreen
import com.brewlog.app.ui.PreBrewScreen
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class MainActivity : ComponentActivity() {
  private val app: BrewLogWearApplication
    get() = application as BrewLogWearApplication

  private val isAmbientState = mutableStateOf(false)
  private val ambientUpdateCounter = mutableIntStateOf(0)
  private val openActiveBrewTrigger = mutableIntStateOf(0)
  private var requestedNotifications = false

  private val notificationPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) {
    // Timer continues cleanly in-process even if POST_NOTIFICATIONS is denied.
  }

  private val ambientCallback = object : androidx.wear.ambient.AmbientLifecycleObserver.AmbientLifecycleCallback {
    override fun onEnterAmbient(
      ambientDetails: androidx.wear.ambient.AmbientLifecycleObserver.AmbientDetails,
    ) {
      isAmbientState.value = true
      app.timerEngine.tick()
    }

    override fun onExitAmbient() {
      isAmbientState.value = false
      app.timerEngine.tick()
    }

    override fun onUpdateAmbient() {
      app.timerEngine.tick()
      ambientUpdateCounter.intValue += 1
    }
  }

  private lateinit var ambientObserver: androidx.wear.ambient.AmbientLifecycleObserver

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    ambientObserver = androidx.wear.ambient.AmbientLifecycleObserver(this, ambientCallback)
    lifecycle.addObserver(ambientObserver)

    ensureNotificationPermissionRequested()
    handleIncomingIntent(intent)

    setContent {
      val library by app.recipeRepository.libraryState.collectAsState()
      val timerState by app.timerEngine.state.collectAsState()
      val hapticsEnabled by app.hapticEngine.isEnabled.collectAsState()
      val isAmbient = isAmbientState.value
      val openTrigger = openActiveBrewTrigger.intValue
      @Suppress("UNUSED_VARIABLE")
      val ambientTick = ambientUpdateCounter.intValue

      val navController = rememberSwipeDismissableNavController()

      LaunchedEffect(openTrigger) {
        if (openTrigger > 0 && app.timerEngine.state.value != null) {
          navController.navigate(ROUTE_ACTIVE_BREW) {
            popUpTo(ROUTE_HOME)
            launchSingleTop = true
          }
        }
      }

      LaunchedEffect(timerState?.sessionId, timerState?.isPhoneLinkedSession) {
        val current = timerState ?: return@LaunchedEffect
        if (current.isPhoneLinkedSession && !current.isFinished) {
          ensureNotificationPermissionRequested()
          BrewTimerForegroundService.startOrSync(this@MainActivity)
          if (navController.currentDestination?.route != ROUTE_ACTIVE_BREW) {
            navController.navigate(ROUTE_ACTIVE_BREW) {
              popUpTo(ROUTE_HOME)
              launchSingleTop = true
            }
          }
        }
      }

      LaunchedEffect(timerState) {
        val route = navController.currentDestination?.route
        if (timerState == null && (route == ROUTE_ACTIVE_BREW || route == ROUTE_BREW_COMPLETE)) {
          BrewTimerForegroundService.stop(this@MainActivity)
          navController.popBackStack(ROUTE_HOME, inclusive = false)
        }
      }

      LaunchedEffect(timerState?.isFinished) {
        val current = timerState
        if (current != null && current.isFinished &&
          navController.currentDestination?.route == ROUTE_ACTIVE_BREW
        ) {
          BrewTimerForegroundService.stop(this@MainActivity)
          navController.navigate(ROUTE_BREW_COMPLETE) {
            popUpTo(ROUTE_HOME)
            launchSingleTop = true
          }
        }
      }

      BrewLogWearTheme {
        AppScaffold(timeText = {}) {
          SwipeDismissableNavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
          ) {
            composable(ROUTE_HOME) {
              val customRecipes = library.recipes.filter { !it.isPreset }
              val presetRecipes = library.recipes.filter { it.isPreset }

              HomeScreen(
                customRecipes = customRecipes,
                presetRecipes = presetRecipes,
                weightUnit = library.weightUnit,
                activeSession = timerState,
                onOpenActiveBrew = {
                  navController.navigate(ROUTE_ACTIVE_BREW) {
                    launchSingleTop = true
                  }
                },
                onStartFreeBrew = {
                  ensureNotificationPermissionRequested()
                  app.timerEngine.startStandalone(
                    recipe = app.recipeRepository.freeBrewRecipe,
                    mode = WatchBrewMode.FREE_BREW,
                    units = BrewTimerUnits(library.weightUnit, library.temperatureUnit),
                  )
                  BrewTimerForegroundService.startOrSync(this@MainActivity)
                  navController.navigate(ROUTE_ACTIVE_BREW) {
                    launchSingleTop = true
                  }
                },
                onSelectRecipe = { recipe ->
                  val encodedId = URLEncoder.encode(recipe.id, StandardCharsets.UTF_8.name())
                  navController.navigate("pre_brew/$encodedId")
                },
              )
            }

            composable(
              route = ROUTE_PRE_BREW,
              arguments = listOf(navArgument(ARG_RECIPE_ID) { type = NavType.StringType }),
            ) { backStackEntry ->
              val encodedId = backStackEntry.arguments?.getString(ARG_RECIPE_ID).orEmpty()
              val recipeId = URLDecoder.decode(encodedId, StandardCharsets.UTF_8.name())
              val recipe = app.recipeRepository.getRecipeById(recipeId)

              if (recipe != null) {
                PreBrewScreen(
                  recipe = recipe,
                  weightUnit = library.weightUnit,
                  temperatureUnit = library.temperatureUnit,
                  onStartBrew = {
                    ensureNotificationPermissionRequested()
                    app.timerEngine.startStandalone(
                      recipe = recipe,
                      mode = WatchBrewMode.RECIPE,
                      units = BrewTimerUnits(library.weightUnit, library.temperatureUnit),
                    )
                    BrewTimerForegroundService.startOrSync(this@MainActivity)
                    navController.navigate(ROUTE_ACTIVE_BREW) {
                      popUpTo(ROUTE_HOME)
                      launchSingleTop = true
                    }
                  },
                )
              }
            }

            composable(ROUTE_ACTIVE_BREW) {
              val currentState = timerState
              if (currentState != null) {
                ActiveBrewScreen(
                  state = currentState,
                  hapticsEnabled = hapticsEnabled,
                  isAmbient = isAmbient,
                  onPauseResume = {
                    if (currentState.isRunning) {
                      app.phoneSyncCoordinator.pauseFromWatch()
                    } else {
                      app.phoneSyncCoordinator.resumeFromWatch()
                    }
                  },
                  onReset = {
                    app.phoneSyncCoordinator.resetFromWatch()
                  },
                  onSplit = {
                    app.phoneSyncCoordinator.recordSplitFromWatch()
                  },
                  onFinish = {
                    app.phoneSyncCoordinator.finishFromWatch()
                    BrewTimerForegroundService.stop(this@MainActivity)
                  },
                  onToggleHaptics = { enabled ->
                    app.hapticEngine.setEnabled(enabled)
                  },
                )
              }
            }

            composable(ROUTE_BREW_COMPLETE) {
              val currentState = timerState
              if (currentState != null) {
                BrewCompleteScreen(
                  recipeName = currentState.recipe.name,
                  elapsedSeconds = currentState.elapsedSeconds,
                  mode = currentState.mode,
                  splitCount = currentState.splits.size,
                  onDone = {
                    app.phoneSyncCoordinator.clearSessionLocal()
                    BrewTimerForegroundService.stop(this@MainActivity)
                    navController.popBackStack(ROUTE_HOME, inclusive = false)
                  },
                  onBrewAgain = {
                    ensureNotificationPermissionRequested()
                    app.timerEngine.startStandalone(
                      recipe = currentState.recipe,
                      mode = currentState.mode,
                      units = BrewTimerUnits(currentState.weightUnit, currentState.temperatureUnit),
                    )
                    BrewTimerForegroundService.startOrSync(this@MainActivity)
                    navController.navigate(ROUTE_ACTIVE_BREW) {
                      popUpTo(ROUTE_HOME)
                      launchSingleTop = true
                    }
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return
    if (intent.action == BrewTimerForegroundService.ACTION_SWITCH_TO_PHONE_BREW) {
      val rawPending = intent.getStringExtra(BrewTimerForegroundService.EXTRA_PENDING_COMMAND_JSON)
      if (!rawPending.isNullOrEmpty()) {
        val pending = WatchContractJson.decodeCommandPayloadOrNull(rawPending)
        if (pending != null) {
          app.phoneSyncCoordinator.confirmSwitchToPhoneBrew(pending)
          getSystemService(NotificationManager::class.java)
            ?.cancel(BrewTimerForegroundService.NOTIFICATION_ID_SYNC)
          BrewTimerForegroundService.startOrSync(this)
          openActiveBrewTrigger.intValue += 1
        }
      }
      return
    }

    if (intent.getBooleanExtra(BrewTimerForegroundService.EXTRA_OPEN_ACTIVE_BREW, false)) {
      openActiveBrewTrigger.intValue += 1
    }
  }

  override fun onResume() {
    super.onResume()
    app.isMainActivityForeground.value = true
    lifecycleScope.launch {
      val outcome = app.dataLayerClient.pullLatestSyncedData(app.phoneSyncCoordinator)
      if (outcome is IncomingCommandOutcome.NotifyHeadsUp) {
        BrewTimerForegroundService.startOrSync(this@MainActivity)
        openActiveBrewTrigger.intValue += 1
      } else if (outcome is IncomingCommandOutcome.SessionResetByPhone) {
        BrewTimerForegroundService.stop(this@MainActivity)
      }
    }
  }

  override fun onPause() {
    app.isMainActivityForeground.value = false
    super.onPause()
  }

  private fun ensureNotificationPermissionRequested() {
    if (requestedNotifications) return
    requestedNotifications = true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  companion object {
    private const val ROUTE_HOME = "home"
    private const val ARG_RECIPE_ID = "recipeId"
    private const val ROUTE_PRE_BREW = "pre_brew/{recipeId}"
    private const val ROUTE_ACTIVE_BREW = "active_brew"
    private const val ROUTE_BREW_COMPLETE = "brew_complete"
  }
}
