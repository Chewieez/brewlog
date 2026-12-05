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
import { UserSettings, DEFAULT_USER_SETTINGS } from '@brewlog/core';
import { resolveTheme } from '@brewlog/ui';
import {
  mapDbToUserSettings,
  mapUserSettingsToDb,
  subscribeToUserSettings,
  areSyncedSettingsEqual,
  serializeSyncedSettings,
} from '@brewlog/supabase';
import { useAuth } from '../auth/AuthContext';
import { supabase } from '../../lib/supabase';
import { captureSyncError } from '../../lib/sentry';

export const WEB_SETTINGS_STORAGE_KEY = 'brewlog_settings_cache';
export const SETTINGS_STORAGE_KEY = WEB_SETTINGS_STORAGE_KEY;

const ECHO_SUPPRESSION_TTL_MS = 5000;

interface PendingEchoEntry {
  count: number;
  expiresAt: number;
}

function pruneExpiredEchoes(
  pendingEchoes: Map<string, PendingEchoEntry>,
  now: number = Date.now()
): void {
  for (const [key, entry] of pendingEchoes.entries()) {
    if (entry.expiresAt <= now) {
      pendingEchoes.delete(key);
    }
  }
}

function recordPendingEcho(
  pendingEchoes: Map<string, PendingEchoEntry>,
  settings: UserSettings
): string {
  const now = Date.now();
  pruneExpiredEchoes(pendingEchoes, now);
  const key = serializeSyncedSettings(settings);
  const existing = pendingEchoes.get(key);
  pendingEchoes.set(key, {
    count: (existing?.count ?? 0) + 1,
    expiresAt: now + ECHO_SUPPRESSION_TTL_MS,
  });
  return key;
}

function consumePendingEcho(
  pendingEchoes: Map<string, PendingEchoEntry>,
  settings: UserSettings
): boolean {
  const now = Date.now();
  pruneExpiredEchoes(pendingEchoes, now);
  const key = serializeSyncedSettings(settings);
  const existing = pendingEchoes.get(key);
  if (!existing) {
    return false;
  }
  if (existing.count <= 1) {
    pendingEchoes.delete(key);
  } else {
    pendingEchoes.set(key, { ...existing, count: existing.count - 1 });
  }
  return true;
}

function releasePendingEcho(
  pendingEchoes: Map<string, PendingEchoEntry>,
  key: string
): void {
  const existing = pendingEchoes.get(key);
  if (!existing) {
    return;
  }
  if (existing.count <= 1) {
    pendingEchoes.delete(key);
  } else {
    pendingEchoes.set(key, { ...existing, count: existing.count - 1 });
  }
}

export interface SettingsContextValue {
  settings: UserSettings;
  loading: boolean;
  updateSettings: (updates: Partial<UserSettings>) => Promise<void>;
  resetToDefaults: () => Promise<void>;
}

export const SettingsContext = createContext<SettingsContextValue | null>(null);

function loadCachedSettings(): UserSettings | null {
  try {
    const raw = localStorage.getItem(WEB_SETTINGS_STORAGE_KEY);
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
    console.error('Failed to read settings from localStorage:', err);
  }
  return null;
}

function persistCachedSettings(settings: UserSettings): void {
  try {
    localStorage.setItem(WEB_SETTINGS_STORAGE_KEY, JSON.stringify(settings));
  } catch (err) {
    console.error('Failed to write settings to localStorage:', err);
  }
}

export const SettingsProvider: React.FC<{ children: ReactNode }> = ({ children }) => {
  const { user } = useAuth();
  const userId = user?.id ?? null;
  const [settings, setSettings] = useState<UserSettings>(() => {
    return loadCachedSettings() ?? DEFAULT_USER_SETTINGS;
  });
  const [loading, setLoading] = useState<boolean>(true);
  const settingsRef = useRef<UserSettings>(settings);
  const pendingEchoesRef = useRef<Map<string, PendingEchoEntry>>(new Map());

  useEffect(() => {
    settingsRef.current = settings;
  }, [settings]);

  useEffect(() => {
    if (typeof window === 'undefined') return;

    const applyCurrentTheme = () => {
      const isSystemDark =
        window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
      const resolved = resolveTheme(settings.theme, isSystemDark);

      document.documentElement.setAttribute('data-theme', resolved.id);
      document.documentElement.classList.toggle('dark', resolved.isDark);
      Object.entries(resolved.colors).forEach(([key, value]) => {
        const kebab = key.replace(/([A-Z])/g, '-$1').toLowerCase();
        document.documentElement.style.setProperty(`--color-${kebab}`, value);
      });
    };

    applyCurrentTheme();

    if ((settings.theme === 'system' || !settings.theme) && window.matchMedia) {
      const mql = window.matchMedia('(prefers-color-scheme: dark)');
      const handleChange = () => applyCurrentTheme();
      mql.addEventListener('change', handleChange);
      return () => mql.removeEventListener('change', handleChange);
    }
  }, [settings.theme]);

  useEffect(() => {
    let isMounted = true;

    const initSettings = async () => {
      const current = loadCachedSettings() ?? settingsRef.current;

      if (isMounted) {
        settingsRef.current = current;
        setSettings(current);
        setLoading(false);
      }

      if (!supabase || !userId) {
        return;
      }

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
          persistCachedSettings(merged);
        } else if (!data) {
          const echoKey = recordPendingEcho(pendingEchoesRef.current, current);
          const payload = mapUserSettingsToDb(current, userId);
          const { error: upsertError } = await supabase.from('user_settings').upsert(payload);
          if (upsertError) {
            releasePendingEcho(pendingEchoesRef.current, echoKey);
            console.error('Failed to sync settings to Supabase:', upsertError);
            captureSyncError('settings', 'insert', upsertError);
          }
        }
      } catch (err) {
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
    if (!supabase || !userId) {
      return;
    }

    return subscribeToUserSettings(
      supabase,
      userId,
      (remoteSettings) => {
        if (consumePendingEcho(pendingEchoesRef.current, remoteSettings)) {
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
        persistCachedSettings(merged);
      },
      (err) => {
        console.error('Settings realtime subscription error:', err);
        captureSyncError('settings', 'fetch', err);
      }
    );
  }, [userId]);

  const syncSettingsToCloud = useCallback(
    async (nextSettings: UserSettings, failureLabel: string) => {
      if (!supabase || !userId) {
        return;
      }
      const echoKey = recordPendingEcho(pendingEchoesRef.current, nextSettings);
      try {
        const payload = mapUserSettingsToDb(nextSettings, userId);
        const { error } = await supabase.from('user_settings').upsert(payload);
        if (error) {
          releasePendingEcho(pendingEchoesRef.current, echoKey);
          console.error('Failed to sync settings to Supabase:', error);
          captureSyncError('settings', 'update', error);
        }
      } catch (err) {
        releasePendingEcho(pendingEchoesRef.current, echoKey);
        console.error(failureLabel, err);
        captureSyncError('settings', 'update', err);
      }
    },
    [userId]
  );

  const updateSettings = useCallback(
    async (updates: Partial<UserSettings>) => {
      const nextSettings: UserSettings = {
        ...settingsRef.current,
        ...updates,
      };
      settingsRef.current = nextSettings;
      setSettings(nextSettings);
      persistCachedSettings(nextSettings);

      await syncSettingsToCloud(nextSettings, 'Failed to sync updated settings to Supabase:');
    },
    [syncSettingsToCloud]
  );

  const resetToDefaults = useCallback(async () => {
    const nextSettings = DEFAULT_USER_SETTINGS;
    settingsRef.current = nextSettings;
    setSettings(nextSettings);
    persistCachedSettings(nextSettings);

    await syncSettingsToCloud(nextSettings, 'Failed to sync reset settings to Supabase:');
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

export const useSettings = (): SettingsContextValue => {
  const context = useContext(SettingsContext);
  if (!context) {
    throw new Error('useSettings must be used within a SettingsProvider');
  }
  return context;
};
