package com.brewlog.app.datalayer

import com.brewlog.app.data.RecipeRepository
import com.brewlog.app.haptics.BrewHapticEngine
import com.brewlog.app.haptics.HapticCue
import com.brewlog.app.model.WATCH_CONTRACT_VERSION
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
}

class PhoneSyncCoordinator(
  val recipeRepository: RecipeRepository,
  val timerEngine: BrewTimerEngine,
  val hapticEngine: BrewHapticEngine,
  private val outboundSender: OutboundCommandSender,
) {
  fun handleRecipesSync(rawJson: String): Boolean {
    return recipeRepository.saveSyncedLibrary(rawJson)
  }

  fun handleIncomingCommand(rawJson: String): IncomingCommandOutcome {
    val command = WatchContractJson.decodeCommandPayloadOrNull(rawJson)
      ?: return IncomingCommandOutcome.Ignored
    if (command.session.origin != WatchCommandOrigin.PHONE) {
      return IncomingCommandOutcome.Ignored
    }

    val current = timerEngine.state.value
    val hasActiveStandalone = current != null && !current.isPhoneLinkedSession && !current.isFinished

    if (hasActiveStandalone) {
      if (command.action == WatchTimerAction.START) {
        hapticEngine.emit(HapticCue.PHONE_SYNC_ALERT)
        return IncomingCommandOutcome.PromptSwitchConflict(command)
      }
      return IncomingCommandOutcome.Ignored
    }

    if (current != null && current.isPhoneLinkedSession && current.sessionId == command.session.sessionId) {
      timerEngine.applyRemoteCommand(command)
      return IncomingCommandOutcome.UpdatedActiveSession(command.session)
    }

    val shouldStartNewSession = command.action == WatchTimerAction.START ||
      (command.action == WatchTimerAction.SYNC_STATE &&
        command.session.isRunning &&
        !command.session.isFinished)

    if (shouldStartNewSession) {
      timerEngine.applyRemoteCommand(command)
      hapticEngine.emit(HapticCue.PHONE_SYNC_ALERT)
      return IncomingCommandOutcome.NotifyHeadsUp(command.session)
    }

    return IncomingCommandOutcome.Ignored
  }

  fun confirmSwitchToPhoneBrew(pendingCommand: WatchCommandPayload): IncomingCommandOutcome {
    if (pendingCommand.session.origin != WatchCommandOrigin.PHONE) {
      return IncomingCommandOutcome.Ignored
    }
    timerEngine.applyRemoteCommand(pendingCommand)
    return IncomingCommandOutcome.NotifyHeadsUp(pendingCommand.session)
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
    timerEngine.clearWatchSessionLocal()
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
}
