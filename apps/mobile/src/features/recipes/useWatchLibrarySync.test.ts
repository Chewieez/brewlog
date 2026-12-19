/** @vitest-environment jsdom */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook } from '@testing-library/react';
import {
  DEFAULT_PRESET_RECIPES,
  DEFAULT_USER_SETTINGS,
  toWatchRecipePayload,
  type BrewRecipe,
  type UserSettings,
} from '@brewlog/core';

const mockSyncRecipeLibrary = vi.fn().mockResolvedValue(true);

vi.mock('../../lib/watchSync', () => ({
  watchSync: {
    isAvailable: vi.fn().mockResolvedValue(true),
    syncRecipeLibrary: (...args: any[]) => mockSyncRecipeLibrary(...args),
    pushCommand: vi.fn().mockResolvedValue(true),
    subscribe: vi.fn(() => () => {}),
  },
}));

let mockSettingsValue: { settings: UserSettings; loading: boolean } | null = {
  settings: { ...DEFAULT_USER_SETTINGS },
  loading: false,
};

vi.mock('../settings/SettingsContext', () => ({
  useOptionalSettings: () => mockSettingsValue,
}));

import { useWatchLibrarySync } from './useWatchLibrarySync';

describe('useWatchLibrarySync', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockSettingsValue = {
      settings: { ...DEFAULT_USER_SETTINGS },
      loading: false,
    };
  });

  it('does not sync while recipesLoading or settingsLoading is true', () => {
    const { rerender } = renderHook(
      ({ recipes, loading }) => useWatchLibrarySync(recipes, loading),
      {
        initialProps: { recipes: DEFAULT_PRESET_RECIPES, loading: true },
      }
    );

    expect(mockSyncRecipeLibrary).not.toHaveBeenCalled();

    mockSettingsValue = {
      settings: { ...DEFAULT_USER_SETTINGS },
      loading: true,
    };
    rerender({ recipes: DEFAULT_PRESET_RECIPES, loading: false });

    expect(mockSyncRecipeLibrary).not.toHaveBeenCalled();
  });

  it('syncs all recipes and display units once both recipes and settings finish loading', () => {
    mockSettingsValue = {
      settings: {
        ...DEFAULT_USER_SETTINGS,
        weightUnit: 'imperial',
        temperatureUnit: 'fahrenheit',
      },
      loading: false,
    };

    renderHook(() => useWatchLibrarySync(DEFAULT_PRESET_RECIPES, false));

    expect(mockSyncRecipeLibrary).toHaveBeenCalledTimes(1);
    const payload = mockSyncRecipeLibrary.mock.calls[0][0];
    expect(payload.schemaVersion).toBe(1);
    expect(payload.weightUnit).toBe('imperial');
    expect(payload.temperatureUnit).toBe('fahrenheit');
    expect(payload.recipes).toEqual(DEFAULT_PRESET_RECIPES.map(toWatchRecipePayload));
  });

  it('re-syncs when recipes or units change and deduplicates identical snapshots', () => {
    const { rerender } = renderHook(
      ({ recipes, loading }: { recipes: BrewRecipe[]; loading: boolean }) =>
        useWatchLibrarySync(recipes, loading),
      {
        initialProps: { recipes: DEFAULT_PRESET_RECIPES, loading: false },
      }
    );

    expect(mockSyncRecipeLibrary).toHaveBeenCalledTimes(1);

    // Unrelated theme change + new array reference with identical recipe contents
    mockSettingsValue = {
      settings: { ...DEFAULT_USER_SETTINGS, theme: 'studio_light' },
      loading: false,
    };
    rerender({ recipes: [...DEFAULT_PRESET_RECIPES], loading: false });
    expect(mockSyncRecipeLibrary).toHaveBeenCalledTimes(1);

    // Unit change triggers re-sync
    mockSettingsValue = {
      settings: { ...DEFAULT_USER_SETTINGS, weightUnit: 'imperial' },
      loading: false,
    };
    rerender({ recipes: [...DEFAULT_PRESET_RECIPES], loading: false });
    expect(mockSyncRecipeLibrary).toHaveBeenCalledTimes(2);
    expect(mockSyncRecipeLibrary.mock.calls[1][0].weightUnit).toBe('imperial');

    // Recipe addition triggers re-sync
    const customRecipe: BrewRecipe = {
      ...DEFAULT_PRESET_RECIPES[0],
      id: 'local-rec-1',
      name: 'My Custom V60',
      isPreset: false,
    };
    rerender({ recipes: [customRecipe, ...DEFAULT_PRESET_RECIPES], loading: false });
    expect(mockSyncRecipeLibrary).toHaveBeenCalledTimes(3);
    expect(mockSyncRecipeLibrary.mock.calls[2][0].recipes[0].id).toBe('local-rec-1');
  });
});
