package com.brewlog.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchRecipe
import com.brewlog.app.model.WatchSplit
import com.brewlog.app.model.WatchStage
import com.brewlog.app.model.WatchTempUnit
import com.brewlog.app.model.WatchWeightUnit
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.theme.BrewLogWearTheme
import com.brewlog.app.timer.BrewTimerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w227dp-h227dp-round")
class WearScreensTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val customRecipe = WatchRecipe(
    id = "custom-1",
    name = "Morning V60",
    brewMethod = "v60",
    coffeeDoseGrams = 18.0,
    waterAmountGrams = 300.0,
    ratio = 16.67,
    grindSize = "Medium-Fine",
    waterTempCelsius = 96.0,
    totalTimeSeconds = 180,
    isPreset = false,
    isFavorite = true,
    stages = listOf(
      WatchStage("s1", "Bloom", 0, 45, 50.0, "Pour 50g", "bloom"),
      WatchStage("s2", "Main Pour", 45, 75, 300.0, "Pour to 300g", "pour"),
    ),
  )

  private val presetRecipe = WatchRecipe(
    id = "preset-v60-hoffmann",
    name = "Ultimate V60",
    brewMethod = "v60",
    coffeeDoseGrams = 30.0,
    waterAmountGrams = 500.0,
    ratio = 16.67,
    grindSize = "Medium-Fine",
    waterTempCelsius = 98.0,
    totalTimeSeconds = 210,
    isPreset = true,
    stages = listOf(
      WatchStage("s1", "Bloom", 0, 45, 60.0, "Pour 60g", "bloom"),
    ),
  )

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun homeScreenRendersFreeBrewSavedRecipesAndPresetsOnSmallRoundViewport() {
    var freeBrewClicks = 0
    var selectedRecipeId: String? = null
    var settingsClicks = 0

    composeTestRule.setContent {
      BrewLogWearTheme {
        HomeScreen(
          customRecipes = listOf(customRecipe),
          presetRecipes = listOf(presetRecipe),
          weightUnit = WatchWeightUnit.METRIC,
          activeSession = null,
          onOpenActiveBrew = {},
          onStartFreeBrew = { freeBrewClicks++ },
          onSelectRecipe = { selectedRecipeId = it.id },
          onOpenSettings = { settingsClicks++ },
        )
      }
    }

    val buttonRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    composeTestRule.onNode(buttonRole and hasText("Free Brew"))
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, freeBrewClicks)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Saved Recipes"))
    composeTestRule.onNodeWithText("Saved Recipes").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Morning V60"))
    composeTestRule.onNode(buttonRole and hasText("Morning V60"))
      .assertIsDisplayed()
      .performClick()
    assertEquals(customRecipe.id, selectedRecipeId)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Presets"))
    composeTestRule.onNodeWithText("Presets").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Ultimate V60"))
    composeTestRule.onNodeWithText("Ultimate V60").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Settings"))
    composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_gear_icon", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Haptics", substring = true).assertDoesNotExist()
    composeTestRule.onNode(buttonRole and hasText("Settings"))
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, settingsClicks)
  }

  @Test
  fun preBrewScreenDisplaysStartBrewAndDoseWaterAboveFoldAndStagesBelowFold() {
    var started = false
    composeTestRule.setContent {
      BrewLogWearTheme {
        PreBrewScreen(
          recipe = customRecipe,
          weightUnit = WatchWeightUnit.METRIC,
          temperatureUnit = WatchTempUnit.CELSIUS,
          onStartBrew = { started = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Morning V60").assertIsDisplayed()
    composeTestRule.onNodeWithText("18g dose • 300g water").assertIsDisplayed()
    composeTestRule.onNodeWithText("Start Brew").assertIsDisplayed().performClick()
    assertTrue(started)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Bloom"))
    composeTestRule.onNodeWithText("Bloom").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Main Pour"))
    composeTestRule.onNodeWithText("Main Pour").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenRendersRecipeModeAndSwitchesToAmbientModeCleanly() {
    var isAmbient by mutableStateOf(false)
    val recipeState = BrewTimerUiState(
      sessionId = "sess-1",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 45_000L,
      elapsedSeconds = 45,
      remainingSeconds = 135,
      currentStageIndex = 1,
      currentStage = customRecipe.stages[1],
      nextStage = null,
      stageProgress = 0.0f,
      totalProgress = 0.25f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = recipeState,
          isAmbient = isAmbient,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.onNodeWithText("00:45").assertIsDisplayed()
    composeTestRule.onNodeWithText("300g by 02:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pause").assertIsDisplayed()

    composeTestRule.runOnUiThread {
      isAmbient = true
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("active_brew_ambient_root").assertIsDisplayed()
    composeTestRule.onNodeWithText("00:45").assertIsDisplayed()
    composeTestRule.onNodeWithText("300g by 02:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pause").assertDoesNotExist()
  }

  @Test
  fun activeBrewScreenRecipeModeHidesFinishUntilPausedThenCompletes() {
    var isRunning by mutableStateOf(true)
    var finished = false
    val baseRecipeState = BrewTimerUiState(
      sessionId = "recipe-finish-1",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 45_000L,
      elapsedSeconds = 45,
      remainingSeconds = 135,
      currentStageIndex = 1,
      currentStage = customRecipe.stages[1],
      nextStage = null,
      stageProgress = 0.0f,
      totalProgress = 0.25f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = baseRecipeState.copy(isRunning = isRunning),
          isAmbient = false,
          onPauseResume = { isRunning = !isRunning },
          onReset = {},
          onSplit = {},
          onFinish = { finished = true },
        )
      }
    }

    composeTestRule.onNodeWithText("00:45").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertDoesNotExist()
    composeTestRule.onNodeWithText("Pause").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed().performClick()
    assertTrue(finished)
  }

  @Test
  fun activeBrewScreenFreeBrewModeRendersSplitAndHidesFinishUntilPaused() {
    var splitCount = 0
    var finished = false
    var isRunning by mutableStateOf(true)
    val baseFreeState = BrewTimerUiState(
      sessionId = "free-1",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.FREE_BREW,
      recipe = customRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList()),
      isRunning = true,
      isFinished = false,
      elapsedMs = 64_000L,
      elapsedSeconds = 64,
      remainingSeconds = 0,
      currentStageIndex = 0,
      currentStage = null,
      nextStage = null,
      stageProgress = 0f,
      totalProgress = 0f,
      splits = listOf(WatchSplit("sp1", 30, 30, "Split 1", "custom")),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = baseFreeState.copy(isRunning = isRunning),
          isAmbient = false,
          onPauseResume = { isRunning = !isRunning },
          onReset = {},
          onSplit = { splitCount++ },
          onFinish = { finished = true },
        )
      }
    }

    composeTestRule.onNodeWithText("01:04").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pause").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertDoesNotExist()
    composeTestRule.onNodeWithText("Split").assertIsDisplayed().performClick()
    assertEquals(1, splitCount)

    composeTestRule.onNodeWithText("Pause").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithText("Split").assertDoesNotExist()
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reset"))
    composeTestRule.onNodeWithText("Reset").assertIsDisplayed()
    composeTestRule.onNodeWithText("Haptics").assertDoesNotExist()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("#1"))
    composeTestRule.onNodeWithText("#1").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Finish"))
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed().performClick()
    assertTrue(finished)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenPausedRecipeAndFreeBrewFitFinishAndHideItAtZero() {
    var mode by mutableStateOf(WatchBrewMode.RECIPE)
    var elapsedMs by mutableStateOf(45_000L)
    var elapsedSeconds by mutableStateOf(45)

    val pausedRecipe = BrewTimerUiState(
      sessionId = "small-round-paused",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = false,
      isFinished = false,
      elapsedMs = 45_000L,
      elapsedSeconds = 45,
      remainingSeconds = 135,
      currentStageIndex = 1,
      currentStage = customRecipe.stages[1],
      nextStage = null,
      stageProgress = 0.0f,
      totalProgress = 0.25f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = pausedRecipe.copy(
            mode = mode,
            elapsedMs = elapsedMs,
            elapsedSeconds = elapsedSeconds,
            recipe = if (mode == WatchBrewMode.FREE_BREW) {
              customRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList())
            } else {
              customRecipe
            },
          ),
          isAmbient = false,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    // Paused Recipe at 192dp
    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()

    // Paused Free Brew at 192dp
    composeTestRule.runOnUiThread { mode = WatchBrewMode.FREE_BREW }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()
    composeTestRule.onNodeWithText("Split").assertDoesNotExist()

    // Reset state (00:00) in Free Brew shows Start and hides Finish
    composeTestRule.runOnUiThread {
      elapsedMs = 0L
      elapsedSeconds = 0
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Start").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertDoesNotExist()

    // Reset state (00:00) in Recipe mode shows Start and hides Finish
    composeTestRule.runOnUiThread { mode = WatchBrewMode.RECIPE }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Start").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertDoesNotExist()
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun brewCompleteScreenDoneClearsWatchLocallyAndScrollsWithRotaryInput() {
    var doneCalls = 0
    var brewAgainCalls = 0

    composeTestRule.setContent {
      BrewLogWearTheme {
        Box(modifier = Modifier.hierarchicalFocusGroup(active = true)) {
          BrewCompleteScreen(
            recipeName = "Morning V60",
            elapsedSeconds = 180,
            mode = WatchBrewMode.RECIPE,
            splitCount = 0,
            onDone = { doneCalls++ },
            onBrewAgain = { brewAgainCalls++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithText("Brew Complete").assertIsDisplayed()
    composeTestRule.onNodeWithText("03:00").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performRotaryScrollInput {
      rotateToScrollVertically(120f)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Brew Again").assertIsDisplayed()
    composeTestRule.onNodeWithText("Done").performScrollTo().performClick()

    assertEquals(1, doneCalls)
    assertEquals(0, brewAgainCalls)
  }

  @Test
  fun computeDialSweepAnglesInterpolatesSubSecondProgressSmoothlyAcrossModes() {
    val freeStateRunning = BrewTimerUiState(
      sessionId = "free-smooth",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.FREE_BREW,
      recipe = customRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList()),
      isRunning = true,
      isFinished = false,
      elapsedMs = 0L,
      elapsedSeconds = 0,
      remainingSeconds = 0,
      currentStageIndex = 0,
      currentStage = null,
      nextStage = null,
      stageProgress = 0f,
      totalProgress = 0f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    assertEquals(0f, computeDialSweepAngles(freeStateRunning, 0L).primarySweepDegrees, 0.01f)
    assertEquals(3f, computeDialSweepAngles(freeStateRunning, 500L).primarySweepDegrees, 0.01f)
    assertEquals(93f, computeDialSweepAngles(freeStateRunning, 15_500L).primarySweepDegrees, 0.01f)
    assertEquals(357f, computeDialSweepAngles(freeStateRunning, 59_500L).primarySweepDegrees, 0.01f)
    assertEquals(0f, computeDialSweepAngles(freeStateRunning, 60_000L).primarySweepDegrees, 0.01f)
    assertEquals(360f, computeDialSweepAngles(freeStateRunning.copy(isRunning = false), 60_000L).primarySweepDegrees, 0.01f)
    assertEquals(91.5f, computeDialSweepAngles(freeStateRunning, 75_250L).primarySweepDegrees, 0.01f)

    val recipeState = BrewTimerUiState(
      sessionId = "recipe-smooth",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe, // Bloom: 0..45s, Main Pour: 45..120s, total: 180s
      isRunning = true,
      isFinished = false,
      elapsedMs = 0L,
      elapsedSeconds = 0,
      remainingSeconds = 180,
      currentStageIndex = 0,
      currentStage = customRecipe.stages[0],
      nextStage = customRecipe.stages[1],
      stageProgress = 0f,
      totalProgress = 0f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    val midBloom = computeDialSweepAngles(recipeState, 22_500L)
    assertEquals(180f, midBloom.primarySweepDegrees, 0.01f)
    assertEquals(0.125f, midBloom.totalProgress ?: 0f, 0.001f)

    val intoSecondStage = computeDialSweepAngles(recipeState, 45_750L)
    assertEquals(3.6f, intoSecondStage.primarySweepDegrees, 0.01f)
    assertEquals(45.75f / 180f, intoSecondStage.totalProgress ?: 0f, 0.001f)
  }

  @Test
  fun wearThemeUsesOutfitTabularNumeralsInsteadOfJetBrainsMono() {
    assertEquals(BrewLogWearColors.OutfitFontFamily, BrewLogWearColors.TimerNumeralStyle.fontFamily)
    assertEquals("tnum", BrewLogWearColors.TimerNumeralStyle.fontFeatureSettings)
    assertEquals(FontWeight.Normal, BrewLogWearColors.TimerNumeralStyle.fontWeight)

    var checked = false
    composeTestRule.setContent {
      BrewLogWearTheme {
        val typo = MaterialTheme.typography
        assertEquals(BrewLogWearColors.OutfitFontFamily, typo.numeralExtraLarge.fontFamily)
        assertEquals("tnum", typo.numeralExtraLarge.fontFeatureSettings)
        assertEquals(FontWeight.Normal, typo.numeralExtraLarge.fontWeight)
        assertEquals(BrewLogWearColors.OutfitFontFamily, typo.numeralLarge.fontFamily)
        assertEquals("tnum", typo.numeralLarge.fontFeatureSettings)
        assertEquals(FontWeight.Normal, typo.numeralLarge.fontWeight)
        assertEquals(BrewLogWearColors.OutfitFontFamily, typo.numeralMedium.fontFamily)
        assertEquals("tnum", typo.numeralMedium.fontFeatureSettings)
        assertEquals(FontWeight.Normal, typo.numeralMedium.fontWeight)
        assertEquals(BrewLogWearColors.OutfitFontFamily, typo.numeralSmall.fontFamily)
        assertEquals("tnum", typo.numeralSmall.fontFeatureSettings)
        assertEquals(FontWeight.Normal, typo.numeralSmall.fontWeight)
        assertEquals(BrewLogWearColors.OutfitFontFamily, typo.numeralExtraSmall.fontFamily)
        assertEquals("tnum", typo.numeralExtraSmall.fontFeatureSettings)
        assertEquals(FontWeight.Normal, typo.numeralExtraSmall.fontWeight)
        checked = true
      }
    }
    composeTestRule.waitForIdle()
    assertTrue(checked)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun settingsScreenTogglesHapticsBetweenOnAndOff() {
    var enabled by mutableStateOf(true)

    composeTestRule.setContent {
      BrewLogWearTheme {
        SettingsScreen(
          hapticsEnabled = enabled,
          onToggleHaptics = { enabled = it },
        )
      }
    }

    composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
    composeTestRule.onNodeWithText("Haptics").assertIsDisplayed()
    composeTestRule.onNodeWithText("On").assertIsDisplayed()

    composeTestRule.onNodeWithText("Haptics").performClick()
    composeTestRule.waitForIdle()

    assertEquals(false, enabled)
    composeTestRule.onNodeWithText("Off").assertIsDisplayed()
  }

  @Test
  fun resolveGuidedStepTargetSecondAndWindowHandleStandardTailAndZeroDurationStages() {
    val bloom = customRecipe.stages[0]
    val mainPour = customRecipe.stages[1]

    assertEquals(45, resolveGuidedStepTargetSecond(bloom, customRecipe, elapsedSeconds = 18))
    assertEquals("00:00 - 00:45 (45s)", formatGuidedStepWindow(bloom, 45))

    // Non-final inter-stage gap targets nextStage.startSecond instead of totalTimeSeconds
    val gappedNext = mainPour.copy(startSecond = 60)
    assertEquals(60, resolveGuidedStepTargetSecond(bloom, customRecipe, elapsedSeconds = 50, nextStage = gappedNext))
    assertEquals(
      "00:00 - 00:45 (45s) · Next at 01:00",
      formatGuidedStepWindow(bloom, 60, hasNextStage = true),
    )

    assertEquals(180, resolveGuidedStepTargetSecond(mainPour, customRecipe, elapsedSeconds = 135))
    assertEquals(
      "00:45 - 02:00 (75s) · Finish by 03:00",
      formatGuidedStepWindow(mainPour, 180),
    )

    val zeroDuration = bloom.copy(durationSeconds = 0)
    assertEquals(180, resolveGuidedStepTargetSecond(zeroDuration, customRecipe, elapsedSeconds = 10))
    assertEquals(null, resolveGuidedStepTargetSecond(null, customRecipe.copy(totalTimeSeconds = 0), elapsedSeconds = 0))
  }

  @Test
  fun resolveStageTimelineStatusKeepsCurrentStageActiveUntilFinished() {
    assertEquals(StageTimelineStatus.PAST, resolveStageTimelineStatus(index = 0, currentStageIndex = 1, isFinished = false))
    assertEquals(StageTimelineStatus.ACTIVE, resolveStageTimelineStatus(index = 1, currentStageIndex = 1, isFinished = false))
    assertEquals(StageTimelineStatus.UPCOMING, resolveStageTimelineStatus(index = 2, currentStageIndex = 1, isFinished = false))
    assertEquals(StageTimelineStatus.PAST, resolveStageTimelineStatus(index = 1, currentStageIndex = 1, isFinished = true))
  }

  @Test
  fun activeBrewScreenRecipeModeShowsStepTargetAndDetailsBelowResetOn227dp() {
    val threeStageRecipe = customRecipe.copy(
      stages = listOf(
        WatchStage("s1", "Bloom", 0, 45, 50.0, "Pour 50g", "bloom"),
        WatchStage("s2", "Main Pour", 45, 75, 300.0, "Pour gently in concentric circles to 300g.", "pour"),
        WatchStage("s3", "Drawdown", 120, 60, 300.0, "Let bed drain flat.", "drawdown"),
      ),
    )
    val state = BrewTimerUiState(
      sessionId = "recipe-details-227",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = threeStageRecipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 60_000L,
      elapsedSeconds = 60,
      remainingSeconds = 120,
      currentStageIndex = 1,
      currentStage = threeStageRecipe.stages[1],
      nextStage = threeStageRecipe.stages[2],
      stageProgress = 0.2f,
      totalProgress = 0.33f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state,
          isAmbient = false,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.onNodeWithText("2/3 • Main Pour").assertIsDisplayed()
    composeTestRule.onNodeWithText("01:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("300g by 02:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Next: Drawdown").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Current Step"))
    composeTestRule.onNodeWithText("Reset").assertIsDisplayed()
    composeTestRule.onNodeWithText("Current Step").assertIsDisplayed()
    val resetTop = composeTestRule.onNodeWithText("Reset").fetchSemanticsNode().boundsInRoot.top
    val currentStepTop = composeTestRule.onNodeWithText("Current Step").fetchSemanticsNode().boundsInRoot.top
    assertTrue("Expected Reset ($resetTop) above Current Step ($currentStepTop)", resetTop < currentStepTop)
    composeTestRule.onNodeWithText("Haptics").assertDoesNotExist()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("00:45 - 02:00 (75s)"))
    composeTestRule.onNodeWithText("00:45 - 02:00 (75s)").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Pour gently in concentric circles to 300g."))
    composeTestRule.onNodeWithText("Pour gently in concentric circles to 300g.").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Stages (2/3)"))
    composeTestRule.onNodeWithText("Stages (2/3)").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Now"))
    composeTestRule.onNodeWithText("1. Bloom").assertIsDisplayed()
    composeTestRule.onNodeWithText("Done").assertIsDisplayed()
    composeTestRule.onNodeWithText("Now").assertIsDisplayed()
    val bloomTop = composeTestRule.onNodeWithText("1. Bloom").fetchSemanticsNode().boundsInRoot.top
    val doneTop = composeTestRule.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot.top
    val nowTop = composeTestRule.onNodeWithText("Now").fetchSemanticsNode().boundsInRoot.top
    val mainPourRowTop = composeTestRule.onAllNodesWithText("2. Main Pour")
      .fetchSemanticsNodes()
      .maxOf { it.boundsInRoot.top }
    assertTrue("Expected Done paired with 1. Bloom", kotlin.math.abs(doneTop - bloomTop) < 30f)
    assertTrue("Expected Now paired with 2. Main Pour", kotlin.math.abs(nowTop - mainPourRowTop) < 30f)
    assertTrue("Expected Bloom ($bloomTop) above Main Pour ($mainPourRowTop)", bloomTop < mainPourRowTop)

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("3. Drawdown"))
    composeTestRule.onNodeWithText("3. Drawdown").assertIsDisplayed()
    val thirdTop = composeTestRule.onNodeWithText("3. Drawdown").fetchSemanticsNode().boundsInRoot.top
    val mainPourAfterScrollTop = composeTestRule.onAllNodesWithText("2. Main Pour")
      .fetchSemanticsNodes()
      .maxOf { it.boundsInRoot.top }
    assertTrue("Expected 2. Main Pour ($mainPourAfterScrollTop) above 3. Drawdown ($thirdTop)", mainPourAfterScrollTop < thirdTop)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenPausedRecipeAndImperialTargetsFitOn192dp() {
    var isAmbient by mutableStateOf(false)
    val threeStageRecipe = customRecipe.copy(
      stages = listOf(
        customRecipe.stages[0],
        customRecipe.stages[1].copy(instruction = ""),
        WatchStage("s3", "Drawdown", 120, 60, 300.0, "Let drain.", "drawdown"),
      ),
    )
    val state = BrewTimerUiState(
      sessionId = "recipe-imperial-192",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = threeStageRecipe,
      isRunning = false,
      isFinished = false,
      elapsedMs = 60_000L,
      elapsedSeconds = 60,
      remainingSeconds = 120,
      currentStageIndex = 1,
      currentStage = threeStageRecipe.stages[1],
      nextStage = threeStageRecipe.stages[2],
      stageProgress = 0.2f,
      totalProgress = 0.33f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.IMPERIAL,
      temperatureUnit = WatchTempUnit.FAHRENHEIT,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state,
          isAmbient = isAmbient,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.onNodeWithText("10.6 oz by 02:00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Next: Drawdown").assertIsDisplayed()
    composeTestRule.onNodeWithText("Resume").assertIsDisplayed()
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Current Step"))
    composeTestRule.onNodeWithText("Current Step").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("00:45 - 02:00 (75s)"))
    composeTestRule.onNodeWithText("00:45 - 02:00 (75s)").assertIsDisplayed()
    composeTestRule.onNodeWithText("").assertDoesNotExist()

    composeTestRule.runOnUiThread { isAmbient = true }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("active_brew_ambient_root").assertIsDisplayed()
    composeTestRule.onNodeWithText("10.6 oz by 02:00").assertIsDisplayed()
  }

  @Test
  fun activeBrewScreenPostFinalStageTailShowsFinishByAndKeepsFinalStageActive() {
    val aeroPress = customRecipe.copy(
      id = "preset-aeropress-inverted",
      name = "AeroPress Inverted",
      waterAmountGrams = 225.0,
      totalTimeSeconds = 150,
      stages = listOf(
        WatchStage("ap3", "Steep", 40, 60, 225.0, "Steep.", "other"),
        WatchStage("ap4", "Gentle Press", 100, 30, 225.0, "Press smoothly.", "press"),
      ),
    )
    val state = BrewTimerUiState(
      sessionId = "tail-test",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = aeroPress,
      isRunning = true,
      isFinished = false,
      elapsedMs = 135_000L,
      elapsedSeconds = 135,
      remainingSeconds = 15,
      currentStageIndex = 1,
      currentStage = aeroPress.stages[1],
      nextStage = null,
      stageProgress = 1f,
      totalProgress = 0.9f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state,
          isAmbient = false,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.onNodeWithText("225g by 02:30").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("01:40 - 02:10 (30s) · Finish by 02:30"))
    composeTestRule.onNodeWithText("01:40 - 02:10 (30s) · Finish by 02:30").assertIsDisplayed()
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Now"))
    composeTestRule.onNodeWithText("Now").assertIsDisplayed()
  }

  @Test
  fun targetReadoutOmitsByWhenNullAndUsesAccentForByWithNeutralValues() {
    val weightOnly = buildTargetReadoutAnnotatedString(
      weightText = "300g",
      targetSecond = null,
      valueColor = BrewLogWearColors.ForegroundSecondary,
      separatorColor = BrewLogWearColors.Accent,
    )
    assertEquals("300g", weightOnly.text)

    val active = buildTargetReadoutAnnotatedString(
      weightText = "300g",
      targetSecond = 75,
      valueColor = BrewLogWearColors.ForegroundSecondary,
      separatorColor = BrewLogWearColors.Accent,
    )
    assertEquals("300g by 01:15", active.text)
    assertEquals(BrewLogWearColors.ForegroundSecondary, active.spanStyles[0].item.color)
    assertEquals(BrewLogWearColors.Accent, active.spanStyles[1].item.color)
    assertEquals(BrewLogWearColors.ForegroundSecondary, active.spanStyles[2].item.color)

    assertTrue(
      "Expected ambient numeric color (${BrewLogWearColors.ForegroundSecondary}) to remain brighter than AmbientAccent ' by ' (${BrewLogWearColors.AmbientAccent})",
      BrewLogWearColors.ForegroundSecondary.luminance() > BrewLogWearColors.AmbientAccent.luminance(),
    )

    fun contrastRatio(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Float {
      val l1 = maxOf(fg.luminance(), bg.luminance())
      val l2 = minOf(fg.luminance(), bg.luminance())
      return (l1 + 0.05f) / (l2 + 0.05f)
    }
    assertTrue(
      "Expected AmbientAccent on AmbientCanvas >= 4.5:1",
      contrastRatio(BrewLogWearColors.AmbientAccent, BrewLogWearColors.AmbientCanvas) >= 4.5f,
    )
    assertTrue(
      "Expected ForegroundSecondary on Panel >= 4.5:1",
      contrastRatio(BrewLogWearColors.ForegroundSecondary, BrewLogWearColors.Panel) >= 4.5f,
    )
    assertTrue(
      "Expected ForegroundSecondary on Canvas >= 4.5:1",
      contrastRatio(BrewLogWearColors.ForegroundSecondary, BrewLogWearColors.Canvas) >= 4.5f,
    )
    assertTrue(
      "Expected ForegroundSecondary on AmbientCanvas >= 4.5:1",
      contrastRatio(BrewLogWearColors.ForegroundSecondary, BrewLogWearColors.AmbientCanvas) >= 4.5f,
    )
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun preBrewScreenImperialSummaryDisplaysFullDoseAndWaterOn192dp() {
    val hoffmann = presetRecipe.copy(
      name = "Ultimate V60",
      coffeeDoseGrams = 30.0,
      waterAmountGrams = 500.0,
    )
    composeTestRule.setContent {
      BrewLogWearTheme {
        PreBrewScreen(
          recipe = hoffmann,
          weightUnit = WatchWeightUnit.IMPERIAL,
          temperatureUnit = WatchTempUnit.FAHRENHEIT,
          onStartBrew = {},
        )
      }
    }

    composeTestRule.onNodeWithText("1.1 oz dose • 17.6 oz water").assertIsDisplayed()
    composeTestRule.onNodeWithText("Start Brew").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun homeScreenSettingsRowShowsGearIconWithoutHapticsSubtitleOn192dp() {
    composeTestRule.setContent {
      BrewLogWearTheme {
        HomeScreen(
          customRecipes = emptyList(),
          presetRecipes = listOf(presetRecipe),
          weightUnit = WatchWeightUnit.METRIC,
          activeSession = null,
          onOpenActiveBrew = {},
          onStartFreeBrew = {},
          onSelectRecipe = {},
          onOpenSettings = {},
        )
      }
    }

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Settings"))
    composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_gear_icon", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Haptics", substring = true).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun homeScreenScrollsBackToTopWhenActiveSessionEnds() {
    val active = BrewTimerUiState(
      sessionId = "active-1",
      isPhoneLinkedSession = true,
      mode = WatchBrewMode.FREE_BREW,
      recipe = customRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList()),
      isRunning = true,
      isFinished = false,
      elapsedMs = 15_000L,
      elapsedSeconds = 15,
      remainingSeconds = 0,
      currentStageIndex = 0,
      currentStage = null,
      nextStage = null,
      stageProgress = 0f,
      totalProgress = 0f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )
    var activeSession by mutableStateOf<BrewTimerUiState?>(active)

    composeTestRule.setContent {
      BrewLogWearTheme {
        HomeScreen(
          customRecipes = listOf(customRecipe),
          presetRecipes = listOf(presetRecipe),
          weightUnit = WatchWeightUnit.METRIC,
          activeSession = activeSession,
          onOpenActiveBrew = {},
          onStartFreeBrew = {},
          onSelectRecipe = {},
          onOpenSettings = {},
        )
      }
    }

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Presets"))
    composeTestRule.onNodeWithText("Presets").assertIsDisplayed()

    composeTestRule.runOnUiThread { activeSession = null }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("BREWLOG").assertIsDisplayed()
    composeTestRule.onNodeWithText("Free Brew").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun homeScreenPreservesScrollPositionWhenSessionIsUnchanged() {
    var weightUnit by mutableStateOf(WatchWeightUnit.METRIC)

    composeTestRule.setContent {
      BrewLogWearTheme {
        HomeScreen(
          customRecipes = listOf(customRecipe),
          presetRecipes = listOf(presetRecipe),
          weightUnit = weightUnit,
          activeSession = null,
          onOpenActiveBrew = {},
          onStartFreeBrew = {},
          onSelectRecipe = {},
          onOpenSettings = {},
        )
      }
    }

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Presets"))
    composeTestRule.onNodeWithText("Presets").assertIsDisplayed()

    composeTestRule.runOnUiThread { weightUnit = WatchWeightUnit.IMPERIAL }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Presets").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenOmitsWhitespaceOnlyInstructionOnDial() {
    val whitespaceStage = customRecipe.stages[1].copy(instruction = "   ")
    val recipe = customRecipe.copy(stages = listOf(customRecipe.stages[0], whitespaceStage))
    val state = BrewTimerUiState(
      sessionId = "recipe-whitespace-192",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = recipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 60_000L,
      elapsedSeconds = 60,
      remainingSeconds = 120,
      currentStageIndex = 1,
      currentStage = whitespaceStage,
      nextStage = null,
      stageProgress = 0.2f,
      totalProgress = 0.33f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state,
          isAmbient = false,
          onPauseResume = {},
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.onNodeWithText("   ").assertDoesNotExist()
    composeTestRule.onNodeWithText("300g by 02:00").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenPrimaryButtonPositionDoesNotShiftBetweenRunningAndPausedOn192dp() {
    var isRunning by mutableStateOf(true)
    val state = BrewTimerUiState(
      sessionId = "recipe-stable-192",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 20_000L,
      elapsedSeconds = 20,
      remainingSeconds = 160,
      currentStageIndex = 0,
      currentStage = customRecipe.stages[0],
      nextStage = customRecipe.stages[1],
      stageProgress = 0.4f,
      totalProgress = 0.11f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state.copy(isRunning = isRunning),
          isAmbient = false,
          onPauseResume = { isRunning = !isRunning },
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    // Compare running <-> paused bounds after initial layout settles (avoids Robolectric's initial TransformingLazyColumn frame scaling).
    composeTestRule.onNodeWithText("Pause").performClick()
    composeTestRule.waitForIdle()
    val resumeTop = composeTestRule.onNodeWithText("Resume").fetchSemanticsNode().boundsInRoot.top
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()

    composeTestRule.onNodeWithText("Resume").performClick()
    composeTestRule.waitForIdle()
    val pauseTop = composeTestRule.onNodeWithText("Pause").fetchSemanticsNode().boundsInRoot.top
    assertEquals("Expected Pause/Resume vertical position to stay fixed on 192dp", resumeTop, pauseTop, 0.5f)
  }

  @Test
  fun activeBrewScreenPrimaryButtonPositionDoesNotShiftBetweenRunningAndPausedOn227dp() {
    var isRunning by mutableStateOf(true)
    val state = BrewTimerUiState(
      sessionId = "recipe-stable-227",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = true,
      isFinished = false,
      elapsedMs = 20_000L,
      elapsedSeconds = 20,
      remainingSeconds = 160,
      currentStageIndex = 0,
      currentStage = customRecipe.stages[0],
      nextStage = customRecipe.stages[1],
      stageProgress = 0.4f,
      totalProgress = 0.11f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state.copy(isRunning = isRunning),
          isAmbient = false,
          onPauseResume = { isRunning = !isRunning },
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    // Compare running <-> paused bounds after initial layout settles (avoids Robolectric's initial TransformingLazyColumn frame scaling).
    composeTestRule.onNodeWithText("Pause").performClick()
    composeTestRule.waitForIdle()
    val resumeTop = composeTestRule.onNodeWithText("Resume").fetchSemanticsNode().boundsInRoot.top
    composeTestRule.onNodeWithText("Finish").assertIsDisplayed()

    composeTestRule.onNodeWithText("Resume").performClick()
    composeTestRule.waitForIdle()
    val pauseTop = composeTestRule.onNodeWithText("Pause").fetchSemanticsNode().boundsInRoot.top
    assertEquals("Expected Pause/Resume vertical position to stay fixed on 227dp", resumeTop, pauseTop, 0.5f)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenPrimaryButtonPositionDoesNotShiftBetweenStartAndPauseOn192dp() {
    var isRunning by mutableStateOf(false)
    var elapsedMs by mutableStateOf(0L)
    val baseState = BrewTimerUiState(
      sessionId = "recipe-start-stable-192",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.RECIPE,
      recipe = customRecipe,
      isRunning = false,
      isFinished = false,
      elapsedMs = 0L,
      elapsedSeconds = 0,
      remainingSeconds = 180,
      currentStageIndex = 0,
      currentStage = customRecipe.stages[0],
      nextStage = customRecipe.stages[1],
      stageProgress = 0f,
      totalProgress = 0f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = baseState.copy(
            isRunning = isRunning,
            elapsedMs = elapsedMs,
            elapsedSeconds = (elapsedMs / 1000L).toInt(),
          ),
          isAmbient = false,
          onPauseResume = {
            if (!isRunning) {
              isRunning = true
              elapsedMs = 1_000L
            } else {
              isRunning = false
            }
          },
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    // Advance once so initial TransformingLazyColumn frame scaling settles, then compare Start <-> Pause.
    composeTestRule.onNodeWithText("Start").performClick()
    composeTestRule.waitForIdle()
    val pauseTop = composeTestRule.onNodeWithText("Pause").fetchSemanticsNode().boundsInRoot.top

    composeTestRule.runOnUiThread {
      isRunning = false
      elapsedMs = 0L
    }
    composeTestRule.waitForIdle()
    val startTop = composeTestRule.onNodeWithText("Start").fetchSemanticsNode().boundsInRoot.top
    assertEquals("Expected Start/Pause vertical position to stay fixed on 192dp", pauseTop, startTop, 0.5f)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun activeBrewScreenButtonsStayFixedBetweenSplitAndFinishInFreeBrewOn192dp() {
    var isRunning by mutableStateOf(true)
    val state = BrewTimerUiState(
      sessionId = "free-stable-192",
      isPhoneLinkedSession = false,
      mode = WatchBrewMode.FREE_BREW,
      recipe = customRecipe.copy(id = "free", name = "Free Brew", totalTimeSeconds = 0, stages = emptyList()),
      isRunning = true,
      isFinished = false,
      elapsedMs = 15_000L,
      elapsedSeconds = 15,
      remainingSeconds = 0,
      currentStageIndex = 0,
      currentStage = null,
      nextStage = null,
      stageProgress = 0f,
      totalProgress = 0f,
      splits = emptyList(),
      weightUnit = WatchWeightUnit.METRIC,
      temperatureUnit = WatchTempUnit.CELSIUS,
    )

    composeTestRule.setContent {
      BrewLogWearTheme {
        ActiveBrewScreen(
          state = state.copy(isRunning = isRunning),
          isAmbient = false,
          onPauseResume = { isRunning = !isRunning },
          onReset = {},
          onSplit = {},
          onFinish = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Pause").performClick()
    composeTestRule.waitForIdle()
    val resumeTop = composeTestRule.onNodeWithText("Resume").fetchSemanticsNode().boundsInRoot.top
    val finishTop = composeTestRule.onNodeWithText("Finish").fetchSemanticsNode().boundsInRoot.top

    composeTestRule.onNodeWithText("Resume").performClick()
    composeTestRule.waitForIdle()
    val pauseTop = composeTestRule.onNodeWithText("Pause").fetchSemanticsNode().boundsInRoot.top
    val splitTop = composeTestRule.onNodeWithText("Split").fetchSemanticsNode().boundsInRoot.top

    assertEquals("Expected Free Brew Pause/Resume vertical position to stay fixed on 192dp", resumeTop, pauseTop, 0.5f)
    assertEquals("Expected Free Brew Split/Finish vertical position to stay fixed on 192dp", finishTop, splitTop, 0.5f)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w192dp-h192dp-round")
  fun preBrewScreenStageStartTimeUsesForegroundSecondaryContrast() {
    composeTestRule.setContent {
      BrewLogWearTheme {
        PreBrewScreen(
          recipe = customRecipe,
          weightUnit = WatchWeightUnit.METRIC,
          temperatureUnit = WatchTempUnit.CELSIUS,
          onStartBrew = {},
        )
      }
    }

    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("00:45"))
    val style = composeTestRule.onNodeWithText("00:45")
      .fetchSemanticsNode()
      .let { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        results.firstOrNull()
      }
    assertEquals(BrewLogWearColors.ForegroundSecondary, style?.layoutInput?.style?.color)
  }
}
