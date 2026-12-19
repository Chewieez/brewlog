/** @vitest-environment jsdom */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import {
  DEFAULT_PRESET_RECIPES,
  WATCH_CONTRACT_VERSION,
  buildWatchCommandPayload,
  toWatchRecipePayload,
  type WatchCommandPayload,
} from '@brewlog/core';

let capturedSubscriber: ((command: WatchCommandPayload) => void) | null = null;
const mockPushCommand = vi.fn().mockResolvedValue(true);
const mockUnsubscribe = vi.fn();

vi.mock('../lib/watchSync', () => ({
  watchSync: {
    isAvailable: vi.fn().mockResolvedValue(true),
    syncRecipeLibrary: vi.fn().mockResolvedValue(true),
    pushCommand: (...args: any[]) => mockPushCommand(...args),
    subscribe: vi.fn((listener: (command: WatchCommandPayload) => void) => {
      capturedSubscriber = listener;
      return mockUnsubscribe;
    }),
  },
}));

import { useWatchTimerSync } from './useWatchTimerSync';

describe('useWatchTimerSync', () => {
  const baseRecipe = DEFAULT_PRESET_RECIPES[0];

  beforeEach(() => {
    vi.clearAllMocks();
    capturedSubscriber = null;
  });

  it('does not push commands during idle recipe or dose changes', () => {
    const onRemoteCommand = vi.fn();
    const { rerender } = renderHook(
      ({ recipe }) =>
        useWatchTimerSync({
          mode: 'recipe',
          recipe,
          elapsedSeconds: 0,
          isRunning: false,
          isFinished: false,
          splits: [],
          weightUnit: 'metric',
          temperatureUnit: 'celsius',
          onRemoteCommand,
        }),
      {
        initialProps: { recipe: baseRecipe },
      }
    );

    rerender({
      recipe: { ...baseRecipe, coffeeDoseGrams: 18, waterAmountGrams: 300 },
    });

    expect(mockPushCommand).not.toHaveBeenCalled();
  });

  it('generates a sessionId on start, reuses it across pause/resume/split/finish/reset, and clears on reset', () => {
    const onRemoteCommand = vi.fn();
    const { result } = renderHook(() =>
      useWatchTimerSync({
        mode: 'free_brew',
        recipe: { ...baseRecipe, coffeeDoseGrams: 22, waterAmountGrams: 352 },
        elapsedSeconds: 10,
        isRunning: false,
        isFinished: false,
        splits: [],
        weightUnit: 'imperial',
        temperatureUnit: 'fahrenheit',
        onRemoteCommand,
      })
    );

    act(() => {
      result.current.notifyWatchAction('start', { isRunning: true, elapsedMs: 0 });
    });

    expect(mockPushCommand).toHaveBeenCalledTimes(1);
    const startPayload: WatchCommandPayload = mockPushCommand.mock.calls[0][0];
    expect(startPayload.action).toBe('start');
    expect(startPayload.session.origin).toBe('phone');
    expect(startPayload.session.sessionId.length).toBeGreaterThan(0);
    expect(startPayload.session.recipe.coffeeDoseGrams).toBe(22);
    expect(startPayload.session.recipe.waterAmountGrams).toBe(352);
    expect(startPayload.session.weightUnit).toBe('imperial');
    expect(startPayload.session.temperatureUnit).toBe('fahrenheit');

    const sessionId = startPayload.session.sessionId;

    act(() => {
      result.current.notifyWatchAction('pause', { isRunning: false, elapsedMs: 12000 });
      result.current.notifyWatchAction('start', { isRunning: true, elapsedMs: 12000 });
      result.current.notifyWatchAction('record_split', {
        isRunning: true,
        elapsedMs: 25000,
        splits: [
          {
            id: 'sp-1',
            second: 25,
            intervalSeconds: 25,
            label: 'Bloom',
            tag: 'bloom',
          },
        ],
      });
      result.current.notifyWatchAction('finish', { isRunning: false, isFinished: true, elapsedMs: 60000 });
      result.current.notifyWatchAction('reset', {
        isRunning: false,
        isFinished: false,
        elapsedMs: 0,
        splits: [],
      });
    });

    expect(mockPushCommand).toHaveBeenCalledTimes(6);
    for (let i = 1; i < 6; i++) {
      expect(mockPushCommand.mock.calls[i][0].session.sessionId).toBe(sessionId);
    }
    expect(mockPushCommand.mock.calls[5][0].action).toBe('reset');

    // Subsequent reset without an active session should not emit
    act(() => {
      result.current.notifyWatchAction('reset', { isRunning: false, elapsedMs: 0 });
    });
    expect(mockPushCommand).toHaveBeenCalledTimes(6);
  });

  it('applies incoming watch commands for the active session without echoing back', () => {
    const onRemoteCommand = vi.fn();
    const { result } = renderHook(() =>
      useWatchTimerSync({
        mode: 'recipe',
        recipe: baseRecipe,
        elapsedSeconds: 0,
        isRunning: false,
        isFinished: false,
        splits: [],
        weightUnit: 'metric',
        temperatureUnit: 'celsius',
        onRemoteCommand,
      })
    );

    act(() => {
      result.current.notifyWatchAction('start', { isRunning: true, elapsedMs: 0 });
    });

    const activeSessionId = mockPushCommand.mock.calls[0][0].session.sessionId;
    mockPushCommand.mockClear();

    const incomingWatchPause = buildWatchCommandPayload('pause', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: activeSessionId,
      origin: 'watch',
      updatedAtEpochMs: 1700000005000,
      mode: 'recipe',
      isRunning: false,
      isFinished: false,
      elapsedMs: 18000,
      recipe: toWatchRecipePayload(baseRecipe),
      splits: [],
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
    });

    act(() => {
      capturedSubscriber?.(incomingWatchPause);
    });

    expect(onRemoteCommand).toHaveBeenCalledTimes(1);
    expect(onRemoteCommand).toHaveBeenCalledWith(incomingWatchPause);
    expect(mockPushCommand).not.toHaveBeenCalled();
  });

  it('ignores incoming watch commands with foreign sessionId or stale updatedAtEpochMs', () => {
    const onRemoteCommand = vi.fn();
    const { result } = renderHook(() =>
      useWatchTimerSync({
        mode: 'recipe',
        recipe: baseRecipe,
        elapsedSeconds: 0,
        isRunning: false,
        isFinished: false,
        splits: [],
        weightUnit: 'metric',
        temperatureUnit: 'celsius',
        onRemoteCommand,
      })
    );

    act(() => {
      result.current.notifyWatchAction('start', { isRunning: true, elapsedMs: 0 });
    });

    const activeSessionId = mockPushCommand.mock.calls[0][0].session.sessionId;
    const baseSession = {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: activeSessionId,
      origin: 'watch' as const,
      updatedAtEpochMs: 1700000010000,
      mode: 'recipe' as const,
      isRunning: false,
      isFinished: false,
      elapsedMs: 10000,
      recipe: toWatchRecipePayload(baseRecipe),
      splits: [],
      weightUnit: 'metric' as const,
      temperatureUnit: 'celsius' as const,
    };

    // Foreign standalone watch session
    act(() => {
      capturedSubscriber?.(
        buildWatchCommandPayload('start', {
          ...baseSession,
          sessionId: 'foreign-watch-standalone-id',
        })
      );
    });
    expect(onRemoteCommand).not.toHaveBeenCalled();

    // Valid newer command
    act(() => {
      capturedSubscriber?.(buildWatchCommandPayload('pause', baseSession));
    });
    expect(onRemoteCommand).toHaveBeenCalledTimes(1);

    // Equal and older timestamps ignored
    act(() => {
      capturedSubscriber?.(buildWatchCommandPayload('start', baseSession));
      capturedSubscriber?.(
        buildWatchCommandPayload('start', {
          ...baseSession,
          updatedAtEpochMs: baseSession.updatedAtEpochMs - 100,
        })
      );
    });
    expect(onRemoteCommand).toHaveBeenCalledTimes(1);
  });

  it('rounds fractional elapsedMs to whole integer milliseconds in outbound WatchSessionState', () => {
    const onRemoteCommand = vi.fn();
    const { result } = renderHook(() =>
      useWatchTimerSync({
        mode: 'recipe',
        recipe: baseRecipe,
        elapsedSeconds: 4,
        isRunning: true,
        isFinished: false,
        splits: [],
        weightUnit: 'metric',
        temperatureUnit: 'celsius',
        getElapsedMs: () => 4321.789,
        onRemoteCommand,
      })
    );

    act(() => {
      result.current.notifyWatchAction('start', { isRunning: true });
      result.current.notifyWatchAction('pause', { isRunning: false, elapsedMs: 5678.24 });
    });

    expect(mockPushCommand).toHaveBeenCalledTimes(2);
    expect(mockPushCommand.mock.calls[0][0].session.elapsedMs).toBe(4322);
    expect(mockPushCommand.mock.calls[1][0].session.elapsedMs).toBe(5678);
  });
});
