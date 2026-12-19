import { useEffect, useRef } from 'react';
import {
  DEFAULT_USER_SETTINGS,
  buildWatchRecipeLibraryPayload,
  type BrewRecipe,
} from '@brewlog/core';
import { watchSync } from '../../lib/watchSync';
import { useOptionalSettings } from '../settings/SettingsContext';

/**
 * Passively replicates saved recipes and display units to the watch via Wearable DataClient
 * whenever hydrated recipe or unit state changes, deduplicating identical snapshots.
 */
export function useWatchLibrarySync(recipes: BrewRecipe[], recipesLoading: boolean): void {
  const settingsContext = useOptionalSettings();
  const settingsLoading = settingsContext?.loading ?? false;
  const weightUnit = settingsContext?.settings.weightUnit ?? DEFAULT_USER_SETTINGS.weightUnit;
  const temperatureUnit =
    settingsContext?.settings.temperatureUnit ?? DEFAULT_USER_SETTINGS.temperatureUnit;

  const lastSignatureRef = useRef<string | null>(null);

  useEffect(() => {
    if (recipesLoading || settingsLoading) {
      return;
    }

    const signaturePayload = buildWatchRecipeLibraryPayload(
      recipes,
      { weightUnit, temperatureUnit },
      0
    );
    const signature = JSON.stringify(signaturePayload);
    if (signature === lastSignatureRef.current) {
      return;
    }

    lastSignatureRef.current = signature;
    const payload = buildWatchRecipeLibraryPayload(recipes, { weightUnit, temperatureUnit });
    void watchSync.syncRecipeLibrary(payload);
  }, [recipes, recipesLoading, settingsLoading, weightUnit, temperatureUnit]);
}
