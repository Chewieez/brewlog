/** @vitest-environment jsdom */
import React from 'react';
import { renderHook, act, waitFor } from '@testing-library/react';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { SettingsProvider, useSettings, SETTINGS_STORAGE_KEY } from './SettingsContext';
import { DEFAULT_USER_SETTINGS, UserSettings } from '@brewlog/core';
import { useAuth } from '../auth/AuthContext';
import { supabase } from '../../lib/supabase';

vi.mock('../auth/AuthContext', () => ({
  useAuth: vi.fn(() => ({ user: null })),
}));

const mockMaybeSingle = vi.fn();
const mockUpsert = vi.fn();
const mockEq = vi.fn();
const mockSelect = vi.fn();
const mockFrom = vi.fn();
const mockOn = vi.fn();
const mockSubscribe = vi.fn();
const mockUnsubscribe = vi.fn();
const mockChannel = vi.fn();
const mockRemoveChannel = vi.fn();

let realtimeHandlers: Record<string, (payload: any) => void> = {};
let realtimeStatusCallback: ((status: string, err?: unknown) => void) | undefined;
let mockChannelObj: any;

const mockCaptureSyncError = vi.fn();

vi.mock('../../lib/sentry', () => ({
  captureSyncError: (...args: any[]) => mockCaptureSyncError(...args),
}));

vi.mock('../../lib/supabase', () => ({
  supabase: {
    from: (...args: any[]) => mockFrom(...args),
    channel: (...args: any[]) => mockChannel(...args),
    removeChannel: (...args: any[]) => mockRemoveChannel(...args),
  },
}));

describe('SettingsContext (Mobile)', () => {
  beforeEach(async () => {
    await AsyncStorage.clear();
    vi.clearAllMocks();

    vi.mocked(useAuth).mockReturnValue({
      user: null,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    mockMaybeSingle.mockResolvedValue({ data: null, error: null });
    mockUpsert.mockResolvedValue({ data: null, error: null });
    mockEq.mockReturnValue({
      maybeSingle: mockMaybeSingle,
    });
    mockSelect.mockReturnValue({
      eq: mockEq,
    });
    mockFrom.mockReturnValue({
      select: mockSelect,
      eq: mockEq,
      maybeSingle: mockMaybeSingle,
      upsert: mockUpsert,
    });

    realtimeHandlers = {};
    realtimeStatusCallback = undefined;
    mockOn.mockImplementation((type: string, filter: { event: string }, cb: (payload: any) => void) => {
      realtimeHandlers[`${type}:${filter.event}`] = cb;
      return mockChannelObj;
    });
    mockSubscribe.mockImplementation((cb?: (status: string, err?: unknown) => void) => {
      realtimeStatusCallback = cb;
      return mockChannelObj;
    });
    mockChannelObj = {
      on: mockOn,
      subscribe: mockSubscribe,
      unsubscribe: mockUnsubscribe,
    };
    mockChannel.mockReturnValue(mockChannelObj);
    mockRemoveChannel.mockResolvedValue('ok');
  });

  it('hydrates with default settings when storage is empty', async () => {
    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.settings).toEqual(DEFAULT_USER_SETTINGS);
  });

  it('updates settings and persists to AsyncStorage immediately', async () => {
    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });

    expect(result.current.settings.weightUnit).toBe('imperial');
    const stored = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    expect(JSON.parse(stored!)).toMatchObject({ weightUnit: 'imperial' });
  });

  it('resets settings to defaults on resetToDefaults()', async () => {
    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial', temperatureUnit: 'fahrenheit' });
    });

    await act(async () => {
      await result.current.resetToDefaults();
    });

    expect(result.current.settings).toEqual(DEFAULT_USER_SETTINGS);
  });

  it('hydrates with cached settings from AsyncStorage when present', async () => {
    const customSettings: UserSettings = {
      weightUnit: 'imperial',
      temperatureUnit: 'fahrenheit',
      defaultTimerMode: 'recipe',
      dateFormat: 'MM/DD/YYYY',
      theme: 'system',
    };
    await AsyncStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(customSettings));

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.settings).toEqual(customSettings);
  });

  it('fetches and hydrates remote settings when user is signed in and remote row exists', async () => {
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-456' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    mockMaybeSingle.mockResolvedValueOnce({
      data: {
        user_id: 'user-456',
        weight_unit: 'imperial',
        temperature_unit: 'fahrenheit',
        default_timer_mode: 'recipe',
        date_format: 'YYYY-MM-DD',
        created_at: '2026-10-18T00:00:00Z',
        updated_at: '2026-10-18T00:00:00Z',
      },
      error: null,
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => {
      expect(result.current.settings).toEqual({
        weightUnit: 'imperial',
        temperatureUnit: 'fahrenheit',
        defaultTimerMode: 'recipe',
        dateFormat: 'YYYY-MM-DD',
        theme: 'system',
      });
    });

    const stored = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    expect(JSON.parse(stored!)).toMatchObject({
      weightUnit: 'imperial',
      temperatureUnit: 'fahrenheit',
      defaultTimerMode: 'recipe',
      dateFormat: 'YYYY-MM-DD',
    });
  });

  it('upserts local settings to cloud when user is signed in and no remote row exists', async () => {
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-789' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    mockMaybeSingle.mockResolvedValueOnce({
      data: null,
      error: null,
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await waitFor(() => {
      expect(mockUpsert).toHaveBeenCalledWith(
        expect.objectContaining({
          user_id: 'user-789',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
        })
      );
    });
  });

  it('syncs setting updates to Supabase when user is authenticated', async () => {
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-789' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });

    expect(mockUpsert).toHaveBeenCalledWith(
      expect.objectContaining({
        user_id: 'user-789',
        weight_unit: 'imperial',
      })
    );
  });

  it('preserves sequential synchronous updates using settingsRef', async () => {
    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      const p1 = result.current.updateSettings({ weightUnit: 'imperial' });
      const p2 = result.current.updateSettings({ temperatureUnit: 'fahrenheit' });
      await Promise.all([p1, p2]);
    });

    expect(result.current.settings.weightUnit).toBe('imperial');
    expect(result.current.settings.temperatureUnit).toBe('fahrenheit');
    const stored = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    expect(JSON.parse(stored!)).toMatchObject({
      weightUnit: 'imperial',
      temperatureUnit: 'fahrenheit',
    });
  });

  it('logs an error when Supabase upsert fails with an error', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-err' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    mockUpsert.mockResolvedValueOnce({
      data: null,
      error: { message: 'RLS check failed', code: '42501' },
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });

    expect(consoleErrorSpy).toHaveBeenCalledWith(
      'Failed to sync settings to Supabase:',
      { message: 'RLS check failed', code: '42501' }
    );
    consoleErrorSpy.mockRestore();
  });

  it('throws an error when useSettings is used outside of SettingsProvider', () => {
    // Suppress React boundary console.error during expected throw
    const originalError = console.error;
    console.error = vi.fn();
    try {
      expect(() => renderHook(() => useSettings())).toThrow(
        'useSettings must be used within a SettingsProvider'
      );
    } finally {
      console.error = originalError;
    }
  });

  it('subscribes to user_settings realtime channel for signed-in user and cleans up on sign-out and unmount', async () => {
    const authValue = {
      user: { id: 'user-456' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    };
    vi.mocked(useAuth).mockReturnValue(authValue);

    const { rerender, unmount } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(mockChannel).toHaveBeenCalledWith('user_settings:user-456'));
    expect(mockOn).toHaveBeenCalledWith(
      'postgres_changes',
      expect.objectContaining({
        event: 'INSERT',
        schema: 'public',
        table: 'user_settings',
        filter: 'user_id=eq.user-456',
      }),
      expect.any(Function)
    );
    expect(mockOn).toHaveBeenCalledWith(
      'postgres_changes',
      expect.objectContaining({
        event: 'UPDATE',
        schema: 'public',
        table: 'user_settings',
        filter: 'user_id=eq.user-456',
      }),
      expect.any(Function)
    );
    expect(mockSubscribe).toHaveBeenCalledTimes(1);

    vi.mocked(useAuth).mockReturnValue({ ...authValue, user: null });
    rerender();
    await waitFor(() => expect(mockRemoveChannel).toHaveBeenCalledWith(mockChannelObj));

    vi.mocked(useAuth).mockReturnValue(authValue);
    rerender();
    await waitFor(() => expect(mockChannel).toHaveBeenCalledTimes(2));

    unmount();
    expect(mockRemoveChannel).toHaveBeenCalledTimes(2);
  });

  it('applies remote UPDATE and INSERT payloads to state and AsyncStorage while preserving local theme', async () => {
    await AsyncStorage.setItem(
      SETTINGS_STORAGE_KEY,
      JSON.stringify({
        ...DEFAULT_USER_SETTINGS,
        theme: 'studio_light',
      })
    );
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-456' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(realtimeHandlers['postgres_changes:UPDATE']).toBeDefined());

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'user-456',
          weight_unit: 'imperial',
          temperature_unit: 'fahrenheit',
          default_timer_mode: 'recipe',
          date_format: 'YYYY-MM-DD',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:01:00Z',
        },
      });
    });

    expect(result.current.settings).toEqual({
      weightUnit: 'imperial',
      temperatureUnit: 'fahrenheit',
      defaultTimerMode: 'recipe',
      dateFormat: 'YYYY-MM-DD',
      theme: 'studio_light',
    });

    await waitFor(async () => {
      const stored = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
      expect(JSON.parse(stored!)).toEqual({
        weightUnit: 'imperial',
        temperatureUnit: 'fahrenheit',
        defaultTimerMode: 'recipe',
        dateFormat: 'YYYY-MM-DD',
        theme: 'studio_light',
      });
    });

    act(() => {
      realtimeHandlers['postgres_changes:INSERT']({
        new: {
          user_id: 'user-456',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'DD/MM/YYYY',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:02:00Z',
        },
      });
    });

    expect(result.current.settings).toEqual({
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
      defaultTimerMode: 'free_brew',
      dateFormat: 'DD/MM/YYYY',
      theme: 'studio_light',
    });
  });

  it('suppresses local optimistic echoes including rapid sequential toggles and resets', async () => {
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-456' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(realtimeHandlers['postgres_changes:UPDATE']).toBeDefined());

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
      await result.current.updateSettings({ weightUnit: 'metric' });
    });

    const setItemSpy = vi.spyOn(AsyncStorage, 'setItem');
    setItemSpy.mockClear();

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'user-456',
          weight_unit: 'imperial',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:01:00Z',
        },
      });
    });

    expect(result.current.settings.weightUnit).toBe('metric');
    expect(setItemSpy).not.toHaveBeenCalled();

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'user-456',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:01:01Z',
        },
      });
    });

    expect(setItemSpy).not.toHaveBeenCalled();

    await act(async () => {
      await result.current.updateSettings({ temperatureUnit: 'fahrenheit' });
      await result.current.resetToDefaults();
    });
    setItemSpy.mockClear();

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'user-456',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:02:00Z',
        },
      });
    });

    expect(result.current.settings).toEqual(DEFAULT_USER_SETTINGS);
    expect(setItemSpy).not.toHaveBeenCalled();
    setItemSpy.mockRestore();
  });

  it('does not re-subscribe or re-fetch when user object reference changes with the same id', async () => {
    mockMaybeSingle.mockResolvedValueOnce({
      data: {
        user_id: 'user-456',
        weight_unit: 'metric',
        temperature_unit: 'celsius',
        default_timer_mode: 'free_brew',
        date_format: 'locale',
        created_at: '2026-12-05T00:00:00Z',
        updated_at: '2026-12-05T00:00:00Z',
      },
      error: null,
    });

    const baseAuth = {
      user: { id: 'user-456', email: 'barista@brewlog.app' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    };
    vi.mocked(useAuth).mockReturnValue(baseAuth);

    const { rerender } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(mockChannel).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(mockFrom).toHaveBeenCalledTimes(1));

    vi.mocked(useAuth).mockReturnValue({
      ...baseAuth,
      user: { id: 'user-456', email: 'barista@brewlog.app' } as any,
    });
    rerender();

    expect(mockChannel).toHaveBeenCalledTimes(1);
    expect(mockRemoveChannel).not.toHaveBeenCalled();
    expect(mockFrom).toHaveBeenCalledTimes(1);
  });

  it('reports realtime channel errors safely without crashing', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-err' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(realtimeStatusCallback).toBeDefined());

    const socketErr = new Error('Socket disconnected');
    act(() => {
      realtimeStatusCallback?.('CHANNEL_ERROR', socketErr);
      realtimeStatusCallback?.('TIMED_OUT');
    });

    expect(consoleErrorSpy).toHaveBeenCalledWith(
      'Settings realtime subscription error:',
      expect.objectContaining({ message: 'Socket disconnected' })
    );
    expect(mockCaptureSyncError).toHaveBeenNthCalledWith(1, 'settings', 'fetch', socketErr);
    expect(mockCaptureSyncError).toHaveBeenNthCalledWith(
      2,
      'settings',
      'fetch',
      expect.objectContaining({ message: 'Settings realtime subscription TIMED_OUT' })
    );
    expect(result.current.settings).toEqual(DEFAULT_USER_SETTINGS);
    consoleErrorSpy.mockRestore();
  });

  it('ignores late realtime callbacks and errors after sign-out cleanup', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    const authValue = {
      user: { id: 'mobile-user-a' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    };
    vi.mocked(useAuth).mockReturnValue(authValue);

    const { result, rerender } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(realtimeHandlers['postgres_changes:UPDATE']).toBeDefined());
    const staleUpdate = realtimeHandlers['postgres_changes:UPDATE'];
    const staleStatus = realtimeStatusCallback;

    vi.mocked(useAuth).mockReturnValue({ ...authValue, user: null });
    rerender();
    await waitFor(() => expect(mockRemoveChannel).toHaveBeenCalledTimes(1));

    const setItemSpy = vi.spyOn(AsyncStorage, 'setItem');
    setItemSpy.mockClear();

    act(() => {
      staleUpdate({
        new: {
          user_id: 'mobile-user-a',
          weight_unit: 'imperial',
          temperature_unit: 'fahrenheit',
          default_timer_mode: 'recipe',
          date_format: 'YYYY-MM-DD',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:01:00Z',
        },
      });
      staleStatus?.('CHANNEL_ERROR', new Error('Late socket error'));
    });

    expect(result.current.settings).toEqual(DEFAULT_USER_SETTINGS);
    expect(setItemSpy).not.toHaveBeenCalled();
    expect(consoleErrorSpy).not.toHaveBeenCalled();
    expect(mockCaptureSyncError).not.toHaveBeenCalled();
    setItemSpy.mockRestore();
    consoleErrorSpy.mockRestore();
  });

  it('clears pending echo guard across account switches so matching remote updates for the new user are applied', async () => {
    mockMaybeSingle
      .mockResolvedValueOnce({ data: null, error: null })
      .mockResolvedValueOnce({
        data: {
          user_id: 'mobile-user-b',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:00:00Z',
        },
        error: null,
      });

    const baseAuth = {
      user: { id: 'mobile-user-a' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    };
    vi.mocked(useAuth).mockReturnValue(baseAuth);

    const { result, rerender } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });

    vi.mocked(useAuth).mockReturnValue({
      ...baseAuth,
      user: { id: 'mobile-user-b' } as any,
    });
    rerender();

    await waitFor(() => expect(result.current.settings.weightUnit).toBe('metric'));
    await waitFor(() => expect(mockChannel).toHaveBeenCalledWith('user_settings:mobile-user-b'));

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'mobile-user-b',
          weight_unit: 'imperial',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-05T00:00:00Z',
          updated_at: '2026-12-05T00:02:00Z',
        },
      });
    });

    expect(result.current.settings.weightUnit).toBe('imperial');
  });

  it('defers realtime subscription until AsyncStorage hydration completes so local theme is preserved', async () => {
    let resolveGetItem!: (value: string | null) => void;
    const getItemSpy = vi.spyOn(AsyncStorage, 'getItem').mockImplementationOnce(
      () =>
        new Promise<string | null>((resolve) => {
          resolveGetItem = resolve;
        })
    );

    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'user-hydration' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await Promise.resolve();
    expect(mockChannel).not.toHaveBeenCalled();

    await act(async () => {
      resolveGetItem(
        JSON.stringify({
          ...DEFAULT_USER_SETTINGS,
          theme: 'studio_light',
        })
      );
      await Promise.resolve();
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(mockChannel).toHaveBeenCalledWith('user_settings:user-hydration'));

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'user-hydration',
          weight_unit: 'imperial',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-06T00:00:00Z',
          updated_at: '2026-12-06T00:01:00Z',
        },
      });
    });

    expect(result.current.settings.theme).toBe('studio_light');
    expect(result.current.settings.weightUnit).toBe('imperial');
    getItemSpy.mockRestore();
  });

  it('skips redundant state and storage writes when remote synced fields equal local state despite differing theme', async () => {
    await AsyncStorage.setItem(
      SETTINGS_STORAGE_KEY,
      JSON.stringify({
        ...DEFAULT_USER_SETTINGS,
        theme: 'studio_light',
      })
    );
    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'mobile-user-noop' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(realtimeHandlers['postgres_changes:UPDATE']).toBeDefined());

    const setItemSpy = vi.spyOn(AsyncStorage, 'setItem');
    setItemSpy.mockClear();

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'mobile-user-noop',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-06T00:00:00Z',
          updated_at: '2026-12-06T00:01:00Z',
        },
      });
    });

    expect(setItemSpy).not.toHaveBeenCalled();
    expect(result.current.settings.theme).toBe('studio_light');
    setItemSpy.mockRestore();
  });

  it('releases echo guard when initSettings upsert throws so subsequent remote updates apply', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    mockMaybeSingle.mockResolvedValueOnce({ data: null, error: null });
    mockUpsert.mockRejectedValueOnce(new Error('Initial insert failed'));

    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'mobile-user-init-err' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(mockUpsert).toHaveBeenCalledTimes(1));
    await waitFor(() =>
      expect(mockCaptureSyncError).toHaveBeenCalledWith('settings', 'fetch', expect.any(Error))
    );

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'mobile-user-init-err',
          weight_unit: 'metric',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-06T00:00:00Z',
          updated_at: '2026-12-06T00:01:00Z',
        },
      });
    });

    expect(result.current.settings.weightUnit).toBe('metric');
    consoleErrorSpy.mockRestore();
  });

  it('releases echo guard when updateSettings upsert rejects so subsequent remote updates apply', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    mockMaybeSingle.mockResolvedValueOnce({
      data: {
        user_id: 'mobile-user-upd-err',
        weight_unit: 'metric',
        temperature_unit: 'celsius',
        default_timer_mode: 'free_brew',
        date_format: 'locale',
        created_at: '2026-12-06T00:00:00Z',
        updated_at: '2026-12-06T00:00:00Z',
      },
      error: null,
    });

    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'mobile-user-upd-err' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(realtimeHandlers['postgres_changes:UPDATE']).toBeDefined());

    mockUpsert.mockRejectedValueOnce(new Error('Update failed'));
    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
    });
    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'metric' });
    });

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'mobile-user-upd-err',
          weight_unit: 'imperial',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-06T00:00:00Z',
          updated_at: '2026-12-06T00:02:00Z',
        },
      });
    });

    expect(result.current.settings.weightUnit).toBe('imperial');
    consoleErrorSpy.mockRestore();
  });

  it('does not let a late failed upsert from a previous user release the new user echo guard', async () => {
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    let rejectUserAUpsert!: (err: Error) => void;
    mockMaybeSingle.mockResolvedValue({
      data: {
        user_id: 'mobile-user-a',
        weight_unit: 'metric',
        temperature_unit: 'celsius',
        default_timer_mode: 'free_brew',
        date_format: 'locale',
        created_at: '2026-12-06T00:00:00Z',
        updated_at: '2026-12-06T00:00:00Z',
      },
      error: null,
    });

    const baseAuth = {
      user: { id: 'mobile-user-a' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    };
    vi.mocked(useAuth).mockReturnValue(baseAuth);

    const { result, rerender } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));

    mockUpsert.mockImplementationOnce(
      () =>
        new Promise((_, reject) => {
          rejectUserAUpsert = reject;
        })
    );

    let userAWritePromise!: Promise<void>;
    act(() => {
      userAWritePromise = result.current.updateSettings({ weightUnit: 'imperial' });
    });

    await waitFor(() => expect(mockUpsert).toHaveBeenCalledTimes(1));

    vi.mocked(useAuth).mockReturnValue({
      ...baseAuth,
      user: { id: 'mobile-user-b' } as any,
    });
    rerender();

    await waitFor(() => expect(mockChannel).toHaveBeenCalledWith('user_settings:mobile-user-b'));

    await act(async () => {
      await result.current.updateSettings({ weightUnit: 'imperial' });
      await result.current.updateSettings({ weightUnit: 'metric' });
    });

    await act(async () => {
      rejectUserAUpsert(new Error('Late User A failure'));
      await userAWritePromise;
    });

    act(() => {
      realtimeHandlers['postgres_changes:UPDATE']({
        new: {
          user_id: 'mobile-user-b',
          weight_unit: 'imperial',
          temperature_unit: 'celsius',
          default_timer_mode: 'free_brew',
          date_format: 'locale',
          created_at: '2026-12-06T00:00:00Z',
          updated_at: '2026-12-06T00:02:00Z',
        },
      });
    });

    expect(result.current.settings.weightUnit).toBe('metric');
    consoleErrorSpy.mockRestore();
  });

  it('skips Supabase upsert when updateSettings only changes device-local theme', async () => {
    mockMaybeSingle.mockResolvedValueOnce({
      data: {
        user_id: 'mobile-user-theme',
        weight_unit: 'metric',
        temperature_unit: 'celsius',
        default_timer_mode: 'free_brew',
        date_format: 'locale',
        created_at: '2026-12-06T00:00:00Z',
        updated_at: '2026-12-06T00:00:00Z',
      },
      error: null,
    });

    vi.mocked(useAuth).mockReturnValue({
      user: { id: 'mobile-user-theme' } as any,
      session: null,
      loading: false,
      isConfigured: true,
      signInWithEmail: vi.fn(),
      signUpWithEmail: vi.fn(),
      resetPasswordForEmail: vi.fn(),
      signOut: vi.fn(),
    });

    const { result } = renderHook(() => useSettings(), {
      wrapper: ({ children }) => <SettingsProvider>{children}</SettingsProvider>,
    });

    await waitFor(() => expect(result.current.loading).toBe(false));
    await waitFor(() => expect(mockMaybeSingle).toHaveBeenCalledTimes(1));

    await act(async () => {
      await result.current.updateSettings({ theme: 'studio_light' });
    });

    expect(result.current.settings.theme).toBe('studio_light');
    const stored = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    expect(JSON.parse(stored!).theme).toBe('studio_light');
    expect(mockUpsert).not.toHaveBeenCalled();

    await act(async () => {
      await result.current.updateSettings({ theme: 'tactile_dark', weightUnit: 'imperial' });
    });

    expect(mockUpsert).toHaveBeenCalledTimes(1);
    expect(mockUpsert).toHaveBeenCalledWith(
      expect.objectContaining({
        user_id: 'mobile-user-theme',
        weight_unit: 'imperial',
      })
    );
  });
});
