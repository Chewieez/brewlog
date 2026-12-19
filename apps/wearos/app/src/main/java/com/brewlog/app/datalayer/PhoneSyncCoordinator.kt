package com.brewlog.app.datalayer

import com.brewlog.app.data.RecipeRepository
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.haptics.HapticCue
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.WatchCommandOrigin
import com.brewlog.app.model.WatchCommandPayload
import com.brewlog.app.model.WatchContractJson
import com.brewlog.app.model.WatchSessionState
import com.brewlog.app.model.WatchTimerAction
import com.brewlog.app.timer.BrewTimerEngine

fun interface OutboundCommandSender {
  fun sendCommand(payload: WatchCommandPayload)
}

sealed interface IncomingCommandOutcome {
  data object Ignored : IncomingCommandOutcome
  data class UpdatedActiveSession(val session: WatchSessionState) : IncomingCommandOutcome
  data class NotifyHeadsUp(val session: WatchSessionState) : IncomingCommandOutcome
  data class PromptSwitchConflict(val pendingCommand: WatchCommandPayload) : IncomingCommandOutcome
  data class SessionResetByPhone(val sessionId: String) : IncomingCommandOutcome
}

class PhoneSyncCoordinator(
  val recipeRepository: RecipeRepository,
  val timerEngine: BrewTimerEngine,
  val hapticEngine: BrewHapticEngine,
  private val outboundSender: OutboundCommandSender,
) {
  private val syncLock = Any()
  private val seenCommandTimestamps = mutableMapOf<String, Long>()
  private val dismissedOrFinishedSessionIds = mutableSetOf<String>()

  fun handleRecipesSync(rawJson: String): Boolean {
    return recipeRepository.saveSyncedLibrary(rawJson)
  }

  fun handleIncomingCommand(rawJson: String): IncomingCommandOutcome {
    val command = WatchContractJson.decodeCommandPayloadOrNull(rawJson)
      ?: return IncomingCommandOutcome.Ignored
    if (command.session.origin != WatchCommandOrigin.PHONE) {
      return IncomingCommandOutcome.Ignored
    }

    synchronized(syncLock) {
      val sessionId = command.session.sessionId
      if (sessionId in dismissedOrFinishedSessionIds) {
        return IncomingCommandOutcome.Ignored
      }

      val lastSeen = seenCommandTimestamps[sessionId]
      if (lastSeen != null && command.session.updatedAtEpochMs <= lastSeen) {
        return IncomingCommandOutcome.Ignored
      }

      val current = timerEngine.state.value
      val hasActiveStandalone = current != null && !current.isPhoneLinkedSession && !current.isFinished

      if (hasActiveStandalone) {
        if (command.action == WatchTimerAction.START) {
          recordSeenTimestampLocked(sessionId, command.session.updatedAtEpochMs)
          hapticEngine.emit(HapticCue.PHONE_SYNC_ALERT)
          return IncomingCommandOutcome.PromptSwitchConflict(command)
        }
        return IncomingCommandOutcome.Ignored
      }

      if (current != null && current.isPhoneLinkedSession && current.sessionId == sessionId) {
        recordSeenTimestampLocked(sessionId, command.session.updatedAtEpochMs)
        if (command.action == WatchTimerAction.RESET) {
          timerEngine.clearWatchSessionLocal()
          recordDismissedOrFinishedSessionLocked(sessionId)
          return IncomingCommandOutcome.SessionResetByPhone(sessionId)
        }
        timerEngine.applyRemoteCommand(command)
        return IncomingCommandOutcome.UpdatedActiveSession(command.session)
      }

      val shouldStartNewSession = command.action == WatchTimerAction.START ||
        (command.action == WatchTimerAction.SYNC_STATE &&
          command.session.isRunning &&
          !command.session.isFinished)

      if (shouldStartNewSession) {
        recordSeenTimestampLocked(sessionId, command.session.updatedAtEpochMs)
        if (command.session.isFinished || isExpiredRecipeSession(command.session)) {
          recordDismissedOrFinishedSessionLocked(sessionId)
          return IncomingCommandOutcome.Ignored
        }

        timerEngine.applyRemoteCommand(command)
        hapticEngine.emit(HapticCue.PHONE_SYNC_ALERT)
        return IncomingCommandOutcome.NotifyHeadsUp(command.session)
      }

      return IncomingCommandOutcome.Ignored
    }
  }

  fun confirmSwitchToPhoneBrew(pendingCommand: WatchCommandPayload): IncomingCommandOutcome {
    if (pendingCommand.session.origin != WatchCommandOrigin.PHONE) {
      return IncomingCommandOutcome.Ignored
    }
    synchronized(syncLock) {
      val sessionId = pendingCommand.session.sessionId
      dismissedOrFinishedSessionIds.remove(sessionId)
      val effectiveTimestamp = maxOf(
        seenCommandTimestamps[sessionId] ?: Long.MIN_VALUE,
        pendingCommand.session.updatedAtEpochMs,
      )
      recordSeenTimestampLocked(sessionId, effectiveTimestamp)
      timerEngine.applyRemoteCommand(pendingCommand)
      return IncomingCommandOutcome.NotifyHeadsUp(pendingCommand.session)
    }
  }

  fun pauseFromWatch() {
    timerEngine.pause()
    emitIfPhoneLinked(WatchTimerAction.PAUSE)
  }

  fun resumeFromWatch() {
    timerEngine.resume()
    emitIfPhoneLinked(WatchTimerAction.START)
  }

  fun resetFromWatch() {
    timerEngine.reset()
    emitIfPhoneLinked(WatchTimerAction.RESET)
  }

  fun recordSplitFromWatch() {
    timerEngine.recordSplit()
    emitIfPhoneLinked(WatchTimerAction.RECORD_SPLIT)
  }

  fun finishFromWatch() {
    timerEngine.finish()
    emitIfPhoneLinked(WatchTimerAction.FINISH)
  }

  fun clearSessionLocal() {
    synchronized(syncLock) {
      val current = timerEngine.state.value
      if (current != null && current.isPhoneLinkedSession) {
        recordDismissedOrFinishedSessionLocked(current.sessionId)
      }
      timerEngine.clearWatchSessionLocal()
    }
  }

  private fun isExpiredRecipeSession(session: WatchSessionState): Boolean {
    if (session.mode != WatchBrewMode.RECIPE || session.recipe.totalTimeSeconds <= 0) {
      return false
    }
    val deltaMs = if (session.isRunning) {
      maxOf(0L, timerEngine.currentTimeEpochMs() - session.updatedAtEpochMs)
    } else {
      0L
    }
    val extrapolatedSec = ((session.elapsedMs + deltaMs) / 1000L).toInt()
    return extrapolatedSec >= session.recipe.totalTimeSeconds
  }

  private fun recordDismissedOrFinishedSessionLocked(sessionId: String) {
    dismissedOrFinishedSessionIds.remove(sessionId)
    if (dismissedOrFinishedSessionIds.size >= MAX_TRACKED_SESSIONS) {
      val oldest = dismissedOrFinishedSessionIds.firstOrNull()
      if (oldest != null) {
        dismissedOrFinishedSessionIds.remove(oldest)
      }
    }
    dismissedOrFinishedSessionIds.add(sessionId)
  }

  private fun recordSeenTimestampLocked(sessionId: String, timestampEpochMs: Long) {
    seenCommandTimestamps.remove(sessionId)
    if (seenCommandTimestamps.size >= MAX_TRACKED_SESSIONS) {
      val oldestKey = seenCommandTimestamps.keys.firstOrNull()
      if (oldestKey != null) {
        seenCommandTimestamps.remove(oldestKey)
      }
    }
    seenCommandTimestamps[sessionId] = timestampEpochMs
  }

  private fun emitIfPhoneLinked(action: WatchTimerAction) {
    val current = timerEngine.state.value ?: return
    if (!current.isPhoneLinkedSession) return
    val session = timerEngine.toSessionState() ?: return
    outboundSender.sendCommand(
      WatchCommandPayload(
        schemaVersion = WATCH_CONTRACT_VERSION,
        action = action,
        session = session,
      )
    )
  }

  companion object {
    private const val MAX_TRACKED_SESSIONS = 64
  }
}
