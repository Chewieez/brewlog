import {
  parseWatchCommandPayload,
  type WatchCommandPayload,
  type WatchRecipeLibraryPayload,
} from '@brewlog/core';
import { getWearDataLayerModule } from '../../../modules/wear-datalayer/src';
import type { WatchSyncAdapter } from './types';

export const watchSyncAndroid: WatchSyncAdapter = {
  async isAvailable(): Promise<boolean> {
    const mod = getWearDataLayerModule();
    if (!mod) return false;
    try {
      return await mod.isWatchAvailableAsync();
    } catch {
      return false;
    }
  },

  async syncRecipeLibrary(library: WatchRecipeLibraryPayload): Promise<boolean> {
    const mod = getWearDataLayerModule();
    if (!mod) return false;
    try {
      return await mod.syncRecipeLibraryAsync(JSON.stringify(library));
    } catch {
      return false;
    }
  },

  async pushCommand(command: WatchCommandPayload): Promise<boolean> {
    const mod = getWearDataLayerModule();
    if (!mod) return false;
    try {
      return await mod.sendSessionCommandAsync(JSON.stringify(command));
    } catch {
      return false;
    }
  },

  subscribe(listener: (command: WatchCommandPayload) => void): () => void {
    const mod = getWearDataLayerModule();
    if (!mod) {
      return () => {};
    }
    const subscription = mod.addListener('onWatchCommand', (event) => {
      const parsed = parseWatchCommandPayload(event.payload);
      if (parsed) {
        listener(parsed);
      }
    });
    return () => {
      subscription.remove();
    };
  },
};

export const watchSync: WatchSyncAdapter = watchSyncAndroid;
