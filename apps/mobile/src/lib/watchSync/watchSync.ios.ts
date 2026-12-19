import type { WatchCommandPayload, WatchRecipeLibraryPayload } from '@brewlog/core';
import type { WatchSyncAdapter } from './types';

/**
 * Typed iOS WatchSyncAdapter stub for future watchOS WatchConnectivity integration.
 */
export const watchSyncIos: WatchSyncAdapter = {
  async isAvailable(): Promise<boolean> {
    return false;
  },

  async syncRecipeLibrary(_library: WatchRecipeLibraryPayload): Promise<boolean> {
    return false;
  },

  async pushCommand(_command: WatchCommandPayload): Promise<boolean> {
    return false;
  },

  subscribe(_listener: (command: WatchCommandPayload) => void): () => void {
    return () => {};
  },
};

export const watchSync: WatchSyncAdapter = watchSyncIos;
