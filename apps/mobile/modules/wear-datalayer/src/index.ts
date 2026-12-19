import { requireOptionalNativeModule } from 'expo-modules-core';

export interface WatchCommandEvent {
  payload: string;
}

export interface WearDataLayerNativeModule {
  isWatchAvailableAsync(): Promise<boolean>;
  syncRecipeLibraryAsync(json: string): Promise<boolean>;
  sendSessionCommandAsync(json: string): Promise<boolean>;
  addListener(
    eventName: 'onWatchCommand',
    listener: (event: WatchCommandEvent) => void
  ): { remove: () => void };
}

export function getWearDataLayerModule(): WearDataLayerNativeModule | null {
  return requireOptionalNativeModule<WearDataLayerNativeModule>('WearDataLayer');
}
