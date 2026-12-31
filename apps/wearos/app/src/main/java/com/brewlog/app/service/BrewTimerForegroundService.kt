package com.brewlog.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.brewlog.app.BrewLogWearApplication
import com.brewlog.app.R
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.theme.BrewLogWearColors
import com.brewlog.app.timer.BrewTimerUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BrewTimerForegroundService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var tickerJob: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var lastPublishedSecond: Int = -1
  private var lastPublishedRunning: Boolean? = null

  override fun onCreate() {
    super.onCreate()
    ensureChannels(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val app = application as? BrewLogWearApplication
    if (app == null) {
      promoteFallbackAndStop()
      return START_NOT_STICKY
    }

    if (intent?.action == ACTION_STOP_SERVICE) {
      promoteFallbackAndStop()
      return START_NOT_STICKY
    }

    val state = app.timerEngine.state.value
    if (state == null || state.isFinished) {
      promoteFallbackAndStop()
      return START_NOT_STICKY
    }

    promoteToForeground(state)
    updateWakeLock(state.isRunning && !state.isFinished)
    ensureTickerRunning(app)
    return START_STICKY
  }

  private fun ensureTickerRunning(app: BrewLogWearApplication) {
    if (tickerJob?.isActive == true) return
    tickerJob = serviceScope.launch {
      while (isActive) {
        app.timerEngine.tick()
        val current = app.timerEngine.state.value
        if (current == null || current.isFinished) {
          stopTickerAndService()
          break
        }
        updateWakeLock(current.isRunning && !current.isFinished)
        if (current.elapsedSeconds != lastPublishedSecond || current.isRunning != lastPublishedRunning) {
          updateOngoingNotification(current)
        }
        delay(TICK_INTERVAL_MS)
      }
    }
  }

  private fun promoteToForeground(state: BrewTimerUiState) {
    val notification = buildOngoingNotification(this, state)
    lastPublishedSecond = state.elapsedSeconds
    lastPublishedRunning = state.isRunning
    startForegroundCompat(notification)
  }

  private fun promoteFallbackAndStop() {
    startForegroundCompat(buildStoppingNotification(this))
    stopTickerAndService()
  }

  private fun startForegroundCompat(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      ServiceCompat.startForeground(
        this,
        NOTIFICATION_ID_ONGOING,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID_ONGOING, notification)
    }
  }

  private fun updateOngoingNotification(state: BrewTimerUiState) {
    lastPublishedSecond = state.elapsedSeconds
    lastPublishedRunning = state.isRunning
    if (!hasNotificationPermission(this)) return
    val manager = getSystemService(NotificationManager::class.java) ?: return
    manager.notify(NOTIFICATION_ID_ONGOING, buildOngoingNotification(this, state))
  }

  private fun updateWakeLock(shouldHold: Boolean) {
    if (shouldHold) {
      val existing = wakeLock
      if (existing == null) {
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        wakeLock = powerManager.newWakeLock(
          PowerManager.PARTIAL_WAKE_LOCK,
          WAKE_LOCK_TAG,
        ).apply {
          setReferenceCounted(false)
          acquire(MAX_WAKE_LOCK_MS)
        }
      } else if (!existing.isHeld) {
        existing.acquire(MAX_WAKE_LOCK_MS)
      }
    } else {
      releaseWakeLock()
    }
  }

  private fun releaseWakeLock() {
    val lock = wakeLock ?: return
    if (lock.isHeld) {
      try {
        lock.release()
      } catch (_: Exception) {
        // Already released
      }
    }
  }

  private fun stopTickerAndService() {
    tickerJob?.cancel()
    tickerJob = null
    releaseWakeLock()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    releaseWakeLock()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val CHANNEL_TIMER = "brewlog_active_timer"
    const val CHANNEL_SYNC = "brewlog_phone_sync"
    const val NOTIFICATION_ID_ONGOING = 1001
    const val NOTIFICATION_ID_SYNC = 1002

    const val ACTION_START_OR_SYNC = "com.brewlog.app.action.START_OR_SYNC"
    const val ACTION_STOP_SERVICE = "com.brewlog.app.action.STOP_SERVICE"
    const val ACTION_SWITCH_TO_PHONE_BREW = "com.brewlog.app.action.SWITCH_TO_PHONE_BREW"
    const val EXTRA_OPEN_ACTIVE_BREW = "open_active_brew"
    const val EXTRA_PENDING_COMMAND_JSON = "pending_command_json"

    private const val TICK_INTERVAL_MS = 200L
    private const val WAKE_LOCK_TAG = "BrewLog:BrewTimerWakeLock"
    private const val MAX_WAKE_LOCK_MS = 4 * 60 * 60 * 1000L

    fun ensureChannels(context: Context) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val timerChannel = NotificationChannel(
        CHANNEL_TIMER,
        context.getString(R.string.notification_channel_timer),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        setShowBadge(false)
      }
      val syncChannel = NotificationChannel(
        CHANNEL_SYNC,
        context.getString(R.string.notification_channel_sync),
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        enableVibration(true)
      }
      manager.createNotificationChannel(timerChannel)
      manager.createNotificationChannel(syncChannel)
    }

    fun startOrSync(context: Context) {
      ensureChannels(context)
      val intent = Intent(context, BrewTimerForegroundService::class.java).apply {
        action = ACTION_START_OR_SYNC
      }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Exception) {
        // Degrade gracefully when background FGS start is restricted; in-process timer still updates.
      }
    }

    fun stop(context: Context) {
      try {
        context.stopService(Intent(context, BrewTimerForegroundService::class.java))
      } catch (_: Exception) {
        // Service not running
      }
    }

    fun cancelSyncNotification(context: Context) {
      context.getSystemService(NotificationManager::class.java)
        ?.cancel(NOTIFICATION_ID_SYNC)
    }

    fun postPhoneSyncNotification(context: Context, recipeName: String) {
      ensureChannels(context)
      if (!hasNotificationPermission(context)) return

      val touchIntent = PendingIntent.getActivity(
        context,
        201,
        buildOpenActiveBrewIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
        .setSmallIcon(R.drawable.ic_brewlog_status)
        .setContentTitle("Brew started on phone")
        .setContentText(recipeName)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(touchIntent)
        .build()

      context.getSystemService(NotificationManager::class.java)
        ?.notify(NOTIFICATION_ID_SYNC, notification)
    }

    fun postSwitchConflictNotification(
      context: Context,
      recipeName: String,
      pendingCommandJson: String,
    ) {
      ensureChannels(context)
      if (!hasNotificationPermission(context)) return

      val switchIntent = PendingIntent.getActivity(
        context,
        202,
        buildSwitchToPhoneBrewIntent(context, pendingCommandJson),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
        .setSmallIcon(R.drawable.ic_brewlog_status)
        .setContentTitle("Phone brew started")
        .setContentText(recipeName)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .addAction(0, "Switch to Phone Brew", switchIntent)
        .build()

      context.getSystemService(NotificationManager::class.java)
        ?.notify(NOTIFICATION_ID_SYNC, notification)
    }

    private fun buildStoppingNotification(context: Context): Notification {
      return NotificationCompat.Builder(context, CHANNEL_TIMER)
        .setSmallIcon(R.drawable.ic_brewlog_status)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText("Brew timer stopped")
        .setOngoing(false)
        .build()
    }

    private fun buildOngoingNotification(context: Context, state: BrewTimerUiState): Notification {
      val touchIntent = PendingIntent.getActivity(
        context,
        101,
        buildOpenActiveBrewIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val clockText = formatTimerClock(state.elapsedSeconds)
      val stageLabel = state.currentStage?.name ?: state.recipe.name
      val contentText = "$stageLabel - $clockText"

      val builder = NotificationCompat.Builder(context, CHANNEL_TIMER)
        .setSmallIcon(R.drawable.ic_brewlog_status)
        .setColor(BrewLogWearColors.Accent.toArgb())
        .setContentTitle(state.recipe.name)
        .setContentText(contentText)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(touchIntent)

      val status = Status.Builder()
        .addTemplate("#title# #time#")
        .addPart("title", Status.TextPart(state.recipe.name))
        .addPart("time", Status.TextPart(clockText))
        .build()

      val ongoingActivity = OngoingActivity.Builder(context, NOTIFICATION_ID_ONGOING, builder)
        .setStaticIcon(ongoingStaticIconResId())
        .setTouchIntent(touchIntent)
        .setTitle(state.recipe.name)
        .setStatus(status)
        .build()
      ongoingActivity.apply(context)

      return builder.build()
    }

    internal fun ongoingStaticIconResId(manufacturer: String = Build.MANUFACTURER): Int {
      return if (manufacturer.equals("samsung", ignoreCase = true)) {
        R.drawable.ic_brewlog_ongoing
      } else {
        R.drawable.ic_brewlog_status
      }
    }

    private fun buildOpenActiveBrewIntent(context: Context): Intent {
      return Intent().apply {
        setClassName(context.packageName, "com.brewlog.app.MainActivity")
        putExtra(EXTRA_OPEN_ACTIVE_BREW, true)
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      }
    }

    private fun buildSwitchToPhoneBrewIntent(
      context: Context,
      pendingCommandJson: String,
    ): Intent {
      return Intent().apply {
        setClassName(context.packageName, "com.brewlog.app.MainActivity")
        action = ACTION_SWITCH_TO_PHONE_BREW
        putExtra(EXTRA_PENDING_COMMAND_JSON, pendingCommandJson)
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      }
    }

    private fun hasNotificationPermission(context: Context): Boolean {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
      return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    }
  }
}
