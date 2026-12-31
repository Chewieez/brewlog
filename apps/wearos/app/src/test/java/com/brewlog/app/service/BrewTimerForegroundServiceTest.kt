package com.brewlog.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.wear.ongoing.OngoingActivity
import com.brewlog.app.BrewLogWearApplication
import com.brewlog.app.R
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchCommandOrigin
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.model.WatchSessionState
import com.brewlog.app.model.WatchTimerAction
import com.brewlog.app.theme.BrewLogWearColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrewTimerForegroundServiceTest {
  @Test
  fun switchConflictNotificationUsesActivityPendingIntentTargetingMainActivity() {
    val context = ApplicationProvider.getApplicationContext<BrewLogWearApplication>()
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val pendingJson = WatchContractJson.encodeCommandPayload(
      WatchCommandPayload(
        schemaVersion = WATCH_CONTRACT_VERSION,
        action = WatchTimerAction.START,
        session = WatchSessionState(
          schemaVersion = WATCH_CONTRACT_VERSION,
          sessionId = "phone-notif-1",
          origin = WatchCommandOrigin.PHONE,
          updatedAtEpochMs = 1_700_000_000_000L,
          mode = WatchBrewMode.RECIPE,
          isRunning = true,
          isFinished = false,
          elapsedMs = 0L,
          recipe = context.recipeRepository.freeBrewRecipe,
        ),
      )
    )

    BrewTimerForegroundService.postSwitchConflictNotification(
      context = context,
      recipeName = "Ultimate V60",
      pendingCommandJson = pendingJson,
    )

    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val notification = shadowOf(nm).getNotification(BrewTimerForegroundService.NOTIFICATION_ID_SYNC)
    val switchAction = notification.actions.first { it.title == "Switch to Phone Brew" }
    val shadowPendingIntent = shadowOf(switchAction.actionIntent)
    assertTrue(shadowPendingIntent.isActivityIntent)
    assertEquals("com.brewlog.app.MainActivity", shadowPendingIntent.savedIntent.component?.className)
    assertEquals(BrewTimerForegroundService.ACTION_SWITCH_TO_PHONE_BREW, shadowPendingIntent.savedIntent.action)
  }

  @Test
  fun promotesForegroundBeforeStoppingWhenIdleAndManagesPartialWakeLock() {
    val context = ApplicationProvider.getApplicationContext<BrewLogWearApplication>()
    context.timerEngine.clearWatchSessionLocal()

    val controller = Robolectric.buildService(
      BrewTimerForegroundService::class.java,
      Intent(context, BrewTimerForegroundService::class.java).apply {
        action = BrewTimerForegroundService.ACTION_START_OR_SYNC
      },
    )
    val service = controller.create().startCommand(0, 0).get()
    val shadowService = shadowOf(service)
    assertTrue(shadowService.isStoppedBySelf)
    assertTrue(shadowService.isForegroundStopped)
    assertEquals(BrewTimerForegroundService.NOTIFICATION_ID_ONGOING, shadowService.lastForegroundNotificationId)

    // Now start an active brew and verify wake lock is held while running, released when paused
    context.timerEngine.startStandalone(context.recipeRepository.freeBrewRecipe, WatchBrewMode.FREE_BREW)
    val activeController = Robolectric.buildService(
      BrewTimerForegroundService::class.java,
      Intent(context, BrewTimerForegroundService::class.java).apply {
        action = BrewTimerForegroundService.ACTION_START_OR_SYNC
      },
    )
    activeController.create().startCommand(0, 0)
    val latestWakeLock = ShadowPowerManager.getLatestWakeLock()
    assertTrue(latestWakeLock != null && latestWakeLock.isHeld)

    context.timerEngine.pause()
    activeController.startCommand(0, 0)
    assertFalse(latestWakeLock!!.isHeld)
  }

  @Test
  fun cancelSyncNotificationRemovesStaleSyncNotification() {
    val context = ApplicationProvider.getApplicationContext<BrewLogWearApplication>()
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    BrewTimerForegroundService.postPhoneSyncNotification(context, "Ultimate V60")

    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    assertTrue(shadowOf(nm).getNotification(BrewTimerForegroundService.NOTIFICATION_ID_SYNC) != null)

    BrewTimerForegroundService.cancelSyncNotification(context)
    assertTrue(shadowOf(nm).getNotification(BrewTimerForegroundService.NOTIFICATION_ID_SYNC) == null)
  }

  @Test
  fun ongoingNotificationUsesBrewLogAccentColorAndPlatformStaticIcon() {
    val context = ApplicationProvider.getApplicationContext<BrewLogWearApplication>()
    assertEquals(
      R.drawable.ic_brewlog_ongoing,
      BrewTimerForegroundService.ongoingStaticIconResId("samsung"),
    )
    assertEquals(
      R.drawable.ic_brewlog_ongoing,
      BrewTimerForegroundService.ongoingStaticIconResId("Samsung"),
    )
    assertEquals(
      R.drawable.ic_brewlog_status,
      BrewTimerForegroundService.ongoingStaticIconResId("Google"),
    )

    context.timerEngine.startStandalone(context.recipeRepository.freeBrewRecipe, WatchBrewMode.FREE_BREW)
    val controller = Robolectric.buildService(
      BrewTimerForegroundService::class.java,
      Intent(context, BrewTimerForegroundService::class.java).apply {
        action = BrewTimerForegroundService.ACTION_START_OR_SYNC
      },
    )
    try {
      val service = controller.create().startCommand(0, 0).get()
      val notification = shadowOf(service).lastForegroundNotification
      assertEquals(BrewLogWearColors.Accent.toArgb(), notification.color)
      assertEquals(R.drawable.ic_brewlog_status, notification.smallIcon.resId)

      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      // Robolectric's startForeground does not populate activeNotifications, so publish it here for recovery.
      nm.notify(BrewTimerForegroundService.NOTIFICATION_ID_ONGOING, notification)
      val ongoingActivity = OngoingActivity.recoverOngoingActivity(context) {
        it.notificationId == BrewTimerForegroundService.NOTIFICATION_ID_ONGOING
      }
      assertTrue(ongoingActivity != null)
      assertEquals(
        BrewTimerForegroundService.ongoingStaticIconResId(),
        ongoingActivity!!.staticIcon.resId,
      )
    } finally {
      (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        .cancel(BrewTimerForegroundService.NOTIFICATION_ID_ONGOING)
      context.timerEngine.pause()
      controller.startCommand(0, 0)
      controller.destroy()
      context.timerEngine.clearWatchSessionLocal()
    }
  }

  @Test
  fun syncNotificationsRemainUntinted() {
    val context = ApplicationProvider.getApplicationContext<BrewLogWearApplication>()
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    BrewTimerForegroundService.postPhoneSyncNotification(context, "Ultimate V60")
    assertEquals(
      Notification.COLOR_DEFAULT,
      shadowOf(nm).getNotification(BrewTimerForegroundService.NOTIFICATION_ID_SYNC).color,
    )

    val pendingJson = WatchContractJson.encodeCommandPayload(
      WatchCommandPayload(
        schemaVersion = WATCH_CONTRACT_VERSION,
        action = WatchTimerAction.START,
        session = WatchSessionState(
          schemaVersion = WATCH_CONTRACT_VERSION,
          sessionId = "phone-untinted-1",
          origin = WatchCommandOrigin.PHONE,
          updatedAtEpochMs = 1_700_000_000_000L,
          mode = WatchBrewMode.RECIPE,
          isRunning = true,
          isFinished = false,
          elapsedMs = 0L,
          recipe = context.recipeRepository.freeBrewRecipe,
        ),
      )
    )
    BrewTimerForegroundService.postSwitchConflictNotification(
      context = context,
      recipeName = "Ultimate V60",
      pendingCommandJson = pendingJson,
    )
    assertEquals(
      Notification.COLOR_DEFAULT,
      shadowOf(nm).getNotification(BrewTimerForegroundService.NOTIFICATION_ID_SYNC).color,
    )

    BrewTimerForegroundService.cancelSyncNotification(context)
  }
}
