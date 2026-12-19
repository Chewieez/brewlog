import { watchSyncIos } from './watchSync.ios';
import type { WatchSyncAdapter } from './types';

/**
 * Default/web fallback; Metro resolves watchSync.android.ts or watchSync.ios.ts on native platforms.
 */
export const watchSync: WatchSyncAdapter = watchSyncIos;
