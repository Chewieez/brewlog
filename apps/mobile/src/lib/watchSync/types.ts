import type { WatchCommandPayload, WatchRecipeLibraryPayload } from '@brewlog/core';

export interface WatchSyncAdapter {
  isAvailable(): Promise<boolean>;
  syncRecipeLibrary(library: WatchRecipeLibraryPayload): Promise<boolean>;
  pushCommand(command: WatchCommandPayload): Promise<boolean>;
  subscribe(listener: (command: WatchCommandPayload) => void): () => void;
}
