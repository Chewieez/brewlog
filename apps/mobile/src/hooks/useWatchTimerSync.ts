import { useCallback, useEffect, useRef } from 'react';
import {
  WATCH_CONTRACT_VERSION,
  buildWatchCommandPayload,
  toWatchRecipePayload,
  type BrewRecipe,
  type BrewSplit,
  type TemperatureUnit,
  type TimerMode,
  type WatchCommandPayload,
  type WatchSessionState,
  type WatchTimerAction,
  type WeightUnit,
} from '@brewlog/core';
import { watchSync } from '../lib/watchSync';

export interface UseWatchTimerSyncOptions {
  mode: TimerMode;
  recipe: BrewRecipe;
  elapsedSeconds: number;
  isRunning: boolean;
  isFinished: boolean;
  splits: BrewSplit[];
  weightUnit: WeightUnit;
  temperatureUnit: TemperatureUnit;
  getElapsedMs?: () => number;
  onRemoteCommand: (command: WatchCommandPayload) => void;
}

export interface WatchActionOverrides {
  isRunning?: boolean;
  isFinished?: boolean;
  elapsedMs?: number;
  splits?: BrewSplit[];
}

export interface UseWatchTimerSyncReturn {
  notifyWatchAction: (action: WatchTimerAction, overrides?: WatchActionOverrides) => void;
  resetWatchSession: () => void;
}

function createWatchSessionId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `watch-sess-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

/**
 * Coordinates two-way timer sync with the paired watch for phone-started sessions only.
 * Idle changes and foreign watch-started sessions are ignored.
 */
export function useWatchTimerSync(options: UseWatchTimerSyncOptions): UseWatchTimerSyncReturn {
  const latestRef = useRef<UseWatchTimerSyncOptions>(options);
  latestRef.current = options;

  const activeSyncedSessionIdRef = useRef<string | null>(null);
  const lastRemoteTimestampRef = useRef<number>(0);

  useEffect(() => {
    const unsubscribe = watchSync.subscribe((command) => {
      if (command.session.origin !== 'watch') {
        return;
      }
      const activeId = activeSyncedSessionIdRef.current;
      if (!activeId || command.session.sessionId !== activeId) {
        return;
      }
      if (command.session.updatedAtEpochMs <= lastRemoteTimestampRef.current) {
        return;
      }

      lastRemoteTimestampRef.current = command.session.updatedAtEpochMs;
      latestRef.current.onRemoteCommand(command);
    });

    return unsubscribe;
  }, []);

  const notifyWatchAction = useCallback(
    (action: WatchTimerAction, overrides?: WatchActionOverrides) => {
      if (action === 'start') {
        if (!activeSyncedSessionIdRef.current) {
          activeSyncedSessionIdRef.current = createWatchSessionId();
          lastRemoteTimestampRef.current = 0;
        }
      } else if (!activeSyncedSessionIdRef.current) {
        return;
      }

      const sessionId = activeSyncedSessionIdRef.current;
      const latest = latestRef.current;
      const elapsedMs =
        overrides?.elapsedMs ?? (latest.getElapsedMs ? latest.getElapsedMs() : latest.elapsedSeconds * 1000);

      const session: WatchSessionState = {
        schemaVersion: WATCH_CONTRACT_VERSION,
        sessionId,
        origin: 'phone',
        updatedAtEpochMs: Date.now(),
        mode: latest.mode,
        isRunning: overrides?.isRunning ?? latest.isRunning,
        isFinished: overrides?.isFinished ?? latest.isFinished,
        elapsedMs,
        recipe: toWatchRecipePayload(latest.recipe),
        splits: overrides?.splits ?? latest.splits,
        weightUnit: latest.weightUnit,
        temperatureUnit: latest.temperatureUnit,
      };

      void watchSync.pushCommand(buildWatchCommandPayload(action, session));

      if (action === 'reset') {
        activeSyncedSessionIdRef.current = null;
        lastRemoteTimestampRef.current = 0;
      }
    },
    []
  );

  const resetWatchSession = useCallback(() => {
    activeSyncedSessionIdRef.current = null;
    lastRemoteTimestampRef.current = 0;
  }, []);

  return {
    notifyWatchAction,
    resetWatchSession,
  };
}
