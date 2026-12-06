import React, {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  useMemo,
  useRef,
  ReactNode,
} from 'react';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { UserSettings, DEFAULT_USER_SETTINGS } from '@brewlog/core';
import {
  mapDbToUserSettings,
  mapUserSettingsToDb,
  subscribeToUserSettings,
  areSyncedSettingsEqual,
  createSettingsEchoGuard,
} from '@brewlog/supabase';
import { useAuth } from '../auth/AuthContext';
import { supabase } from '../../lib/supabase';
import { captureSyncError } from '../../lib/sentry';

export const SETTINGS_STORAGE_KEY = '@brewlog/mobile:settings_cache';

export interface SettingsContextValue {
  settings: UserSettings;
  loading: boolean;
  updateSettings: (updates: Partial<UserSettings>) => Promise<void>;
  resetToDefaults: () => Promise<void>;
}

export const SettingsContext = createContext<SettingsContextValue | null>(null);

async function loadCachedSettings(): Promise<UserSettings | null> {
  try {
    const raw = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === 'object') {
        return {
          ...DEFAULT_USER_SETTINGS,
          ...parsed,
        };
      }
    }
  } catch (err) {
    console.error('Failed to read settings from AsyncStorage:', err);
  }
  return null;
}

async function persistCachedSettings(settings: UserSettings): Promise<void> {
  try {
    await AsyncStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
  } catch (err) {
    console.error('Failed to write settings to AsyncStorage:', err);
  }
}

export const SettingsProvider: React.FC<{ children: ReactNode }> = ({ children }) => {
  const { user } = useAuth();
  const userId = user?.id ?? null;
  const [settings, setSettings] = useState<UserSettings>(DEFAULT_USER_SETTINGS);
  const [loading, setLoading] = useState<boolean>(true);
  const [cacheHydrated, setCacheHydrated] = useState<boolean>(false);
  const settingsRef = useRef<UserSettings>(settings);
  const echoGuardRef = useRef(createSettingsEchoGuard());

  useEffect(() => {
    settingsRef.current = settings;
  }, [settings]);

  useEffect(() => {
    let isMounted = true;

    const initSettings = async () => {
      let current = settingsRef.current;
      try {
        const cached = await loadCachedSettings();
        if (cached) {
          current = cached;
        }
      } catch (err) {
        console.error('Failed to load cached settings:', err);
      }

      if (isMounted) {
        settingsRef.current = current;
        setSettings(current);
        setLoading(false);
        setCacheHydrated(true);
      }

      if (!supabase || !userId) {
        return;
      }

      const echoGuard = echoGuardRef.current;
      let pendingEchoKey: string | null = null;
      try {
        const { data, error } = await supabase
          .from('user_settings')
          .select('*')
          .eq('user_id', userId)
          .maybeSingle();

        if (!isMounted) return;

        if (error) {
          console.error('Failed to fetch settings from Supabase:', error);
          captureSyncError('settings', 'fetch', error);
        } else if (data) {
          const remoteSettings = mapDbToUserSettings(data);
          const merged: UserSettings = {
            ...current,
            ...remoteSettings,
            theme: settingsRef.current.theme ?? current.theme ?? 'system',
          };
          settingsRef.current = merged;
          setSettings(merged);
          await persistCachedSettings(merged);
        } else if (!data) {
          pendingEchoKey = echoGuard.record(current);
          const payload = mapUserSettingsToDb(current, userId);
          const { error: upsertError } = await supabase.from('user_settings').upsert(payload);
          if (upsertError) {
            echoGuard.release(pendingEchoKey);
            pendingEchoKey = null;
            console.error('Failed to sync settings to Supabase:', upsertError);
            captureSyncError('settings', 'insert', upsertError);
          }
        }
      } catch (err) {
        if (pendingEchoKey !== null) {
          echoGuard.release(pendingEchoKey);
        }
        console.error('Failed to sync settings with Supabase:', err);
        captureSyncError('settings', 'fetch', err);
      }
    };

    initSettings();

    return () => {
      isMounted = false;
    };
  }, [userId]);

  useEffect(() => {
    if (!supabase || !userId || !cacheHydrated) {
      return;
    }

    let isMounted = true;

    const unsubscribe = subscribeToUserSettings(
      supabase,
      userId,
      (remoteSettings) => {
        if (!isMounted) {
          return;
        }
        if (echoGuardRef.current.consume(remoteSettings)) {
          return;
        }
        if (areSyncedSettingsEqual(remoteSettings, settingsRef.current)) {
          return;
        }
        const merged: UserSettings = {
          ...remoteSettings,
          theme: settingsRef.current.theme ?? 'system',
        };
        settingsRef.current = merged;
        setSettings(merged);
        void persistCachedSettings(merged);
      },
      (err) => {
        if (!isMounted) {
          return;
        }
        console.error('Settings realtime subscription error:', err);
        captureSyncError('settings', 'fetch', err);
      }
    );

    return () => {
      isMounted = false;
      echoGuardRef.current = createSettingsEchoGuard();
      unsubscribe();
    };
  }, [userId, cacheHydrated]);

  const syncSettingsToCloud = useCallback(
    async (
      nextSettings: UserSettings,
      failureLabel: string,
      echoGuard = echoGuardRef.current
    ) => {
      if (!supabase || !userId) {
        return;
      }
      const echoKey = echoGuard.record(nextSettings);
      try {
        const payload = mapUserSettingsToDb(nextSettings, userId);
        const { error } = await supabase.from('user_settings').upsert(payload);
        if (error) {
          echoGuard.release(echoKey);
          console.error('Failed to sync settings to Supabase:', error);
          captureSyncError('settings', 'update', error);
        }
      } catch (err) {
        echoGuard.release(echoKey);
        console.error(failureLabel, err);
        captureSyncError('settings', 'update', err);
      }
    },
    [userId]
  );

  const updateSettings = useCallback(
    async (updates: Partial<UserSettings>) => {
      const echoGuard = echoGuardRef.current;
      const prevSettings = settingsRef.current;
      const nextSettings: UserSettings = {
        ...prevSettings,
        ...updates,
      };
      settingsRef.current = nextSettings;
      setSettings(nextSettings);
      await persistCachedSettings(nextSettings);

      if (!areSyncedSettingsEqual(prevSettings, nextSettings)) {
        await syncSettingsToCloud(
          nextSettings,
          'Failed to sync updated settings to Supabase:',
          echoGuard
        );
      }
    },
    [syncSettingsToCloud]
  );

  const resetToDefaults = useCallback(async () => {
    const echoGuard = echoGuardRef.current;
    const nextSettings = DEFAULT_USER_SETTINGS;
    settingsRef.current = nextSettings;
    setSettings(nextSettings);
    await persistCachedSettings(nextSettings);

    await syncSettingsToCloud(
      nextSettings,
      'Failed to sync reset settings to Supabase:',
      echoGuard
    );
  }, [syncSettingsToCloud]);

  const value = useMemo<SettingsContextValue>(
    () => ({
      settings,
      loading,
      updateSettings,
      resetToDefaults,
    }),
    [settings, loading, updateSettings, resetToDefaults]
  );

  return <SettingsContext.Provider value={value}>{children}</SettingsContext.Provider>;
};

export const useOptionalSettings = (): SettingsContextValue | null => {
  return useContext(SettingsContext);
};

export const useSettings = (): SettingsContextValue => {
  const context = useContext(SettingsContext);
  if (!context) {
    throw new Error('useSettings must be used within a SettingsProvider');
  }
  return context;
};
