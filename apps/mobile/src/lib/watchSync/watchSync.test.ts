import { describe, it, expect, vi, beforeEach } from 'vitest';
import {
  DEFAULT_PRESET_RECIPES,
  WATCH_CONTRACT_VERSION,
  buildWatchCommandPayload,
  buildWatchRecipeLibraryPayload,
  toWatchRecipePayload,
  type WatchCommandPayload,
} from '@brewlog/core';

const mockRequireOptionalNativeModule = vi.fn();

vi.mock('expo-modules-core', () => ({
  requireOptionalNativeModule: mockRequireOptionalNativeModule,
}));

describe('watchSync', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.resetModules();
  });

  it('safely no-ops on Android when WearDataLayer native module is unavailable (Expo Go)', async () => {
    mockRequireOptionalNativeModule.mockReturnValue(null);
    const { watchSyncAndroid } = await import('./watchSync.android');

    const library = buildWatchRecipeLibraryPayload(
      DEFAULT_PRESET_RECIPES,
      { weightUnit: 'metric', temperatureUnit: 'celsius' },
      1700000000000
    );
    const command = buildWatchCommandPayload('start', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: 'sess-1',
      origin: 'phone',
      updatedAtEpochMs: 1700000000000,
      mode: 'recipe',
      isRunning: true,
      isFinished: false,
      elapsedMs: 0,
      recipe: toWatchRecipePayload(DEFAULT_PRESET_RECIPES[0]),
      splits: [],
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
    });

    await expect(watchSyncAndroid.isAvailable()).resolves.toBe(false);
    await expect(watchSyncAndroid.syncRecipeLibrary(library)).resolves.toBe(false);
    await expect(watchSyncAndroid.pushCommand(command)).resolves.toBe(false);

    const unsubscribe = watchSyncAndroid.subscribe(() => {});
    expect(() => unsubscribe()).not.toThrow();
  });

  it('serializes payloads and dispatches valid onWatchCommand events when WearDataLayer is present', async () => {
    let capturedListener: ((event: { payload: string }) => void) | null = null;
    const removeSpy = vi.fn();
    const nativeModule = {
      isWatchAvailableAsync: vi.fn().mockResolvedValue(true),
      syncRecipeLibraryAsync: vi.fn().mockResolvedValue(true),
      sendSessionCommandAsync: vi.fn().mockResolvedValue(true),
      addListener: vi.fn((eventName: string, listener: (event: { payload: string }) => void) => {
        if (eventName === 'onWatchCommand') {
          capturedListener = listener;
        }
        return { remove: removeSpy };
      }),
    };
    mockRequireOptionalNativeModule.mockReturnValue(nativeModule);

    const { watchSyncAndroid } = await import('./watchSync.android');

    const library = buildWatchRecipeLibraryPayload(
      DEFAULT_PRESET_RECIPES,
      { weightUnit: 'imperial', temperatureUnit: 'fahrenheit' },
      1700000000100
    );
    const command = buildWatchCommandPayload('pause', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: 'sess-2',
      origin: 'phone',
      updatedAtEpochMs: 1700000000200,
      mode: 'recipe',
      isRunning: false,
      isFinished: false,
      elapsedMs: 15000,
      recipe: toWatchRecipePayload(DEFAULT_PRESET_RECIPES[0]),
      splits: [],
      weightUnit: 'imperial',
      temperatureUnit: 'fahrenheit',
    });

    await expect(watchSyncAndroid.isAvailable()).resolves.toBe(true);
    await expect(watchSyncAndroid.syncRecipeLibrary(library)).resolves.toBe(true);
    expect(nativeModule.syncRecipeLibraryAsync).toHaveBeenCalledWith(JSON.stringify(library));

    await expect(watchSyncAndroid.pushCommand(command)).resolves.toBe(true);
    expect(nativeModule.sendSessionCommandAsync).toHaveBeenCalledWith(JSON.stringify(command));

    const received: WatchCommandPayload[] = [];
    const unsubscribe = watchSyncAndroid.subscribe((cmd) => {
      received.push(cmd);
    });

    expect(capturedListener).not.toBeNull();
    capturedListener!({ payload: 'not-valid-json' });
    capturedListener!({ payload: JSON.stringify({ schemaVersion: 99 }) });

    const watchResponse = buildWatchCommandPayload('start', {
      ...command.session,
      origin: 'watch',
      isRunning: true,
      updatedAtEpochMs: 1700000000500,
    });
    capturedListener!({ payload: JSON.stringify(watchResponse) });

    expect(received).toEqual([watchResponse]);
    unsubscribe();
    expect(removeSpy).toHaveBeenCalledTimes(1);
  });

  it('provides a safe no-op WatchSyncAdapter on iOS', async () => {
    const { watchSyncIos } = await import('./watchSync.ios');
    const library = buildWatchRecipeLibraryPayload(
      DEFAULT_PRESET_RECIPES,
      { weightUnit: 'metric', temperatureUnit: 'celsius' },
      1700000000000
    );
    const command = buildWatchCommandPayload('start', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: 'sess-ios',
      origin: 'phone',
      updatedAtEpochMs: 1700000000000,
      mode: 'free_brew',
      isRunning: true,
      isFinished: false,
      elapsedMs: 0,
      recipe: toWatchRecipePayload(DEFAULT_PRESET_RECIPES[0]),
      splits: [],
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
    });

    await expect(watchSyncIos.isAvailable()).resolves.toBe(false);
    await expect(watchSyncIos.syncRecipeLibrary(library)).resolves.toBe(false);
    await expect(watchSyncIos.pushCommand(command)).resolves.toBe(false);
    const unsubscribe = watchSyncIos.subscribe(() => {});
    expect(() => unsubscribe()).not.toThrow();
  });
});
