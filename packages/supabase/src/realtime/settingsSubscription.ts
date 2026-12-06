import { SupabaseClient } from "@supabase/supabase-js";
import { UserSettings } from "@brewlog/core";
import { Database, UserSettingsRow } from "../database.types";
import { mapDbToUserSettings } from "../mappers";

/**
 * Compares the four cloud-synced UserSettings fields, ignoring device-local theme.
 */
export function areSyncedSettingsEqual(a: UserSettings, b: UserSettings): boolean {
  return (
    a.weightUnit === b.weightUnit &&
    a.temperatureUnit === b.temperatureUnit &&
    a.defaultTimerMode === b.defaultTimerMode &&
    a.dateFormat === b.dateFormat
  );
}

/**
 * Serializes the four cloud-synced UserSettings fields for echo suppression matching.
 */
export function serializeSyncedSettings(settings: UserSettings): string {
  return `${settings.weightUnit}|${settings.temperatureUnit}|${settings.defaultTimerMode}|${settings.dateFormat}`;
}

export interface SettingsEchoGuard {
  record: (settings: UserSettings) => string;
  consume: (settings: UserSettings) => boolean;
  release: (key: string) => void;
}

interface PendingEchoEntry {
  count: number;
  expiresAt: number;
}

/**
 * Tracks in-flight local settings writes so returning Realtime echoes (including
 * intermediate values during rapid toggles) are suppressed without using timestamps.
 */
export function createSettingsEchoGuard(ttlMs: number = 5000): SettingsEchoGuard {
  const pending = new Map<string, PendingEchoEntry>();

  const prune = (now: number) => {
    for (const [key, entry] of pending.entries()) {
      if (entry.expiresAt <= now) {
        pending.delete(key);
      }
    }
  };

  const decrement = (key: string) => {
    const existing = pending.get(key);
    if (!existing) {
      return false;
    }
    if (existing.count <= 1) {
      pending.delete(key);
    } else {
      pending.set(key, { ...existing, count: existing.count - 1 });
    }
    return true;
  };

  return {
    record(settings: UserSettings): string {
      const now = Date.now();
      prune(now);
      const key = serializeSyncedSettings(settings);
      const existing = pending.get(key);
      pending.set(key, {
        count: (existing?.count ?? 0) + 1,
        expiresAt: now + ttlMs,
      });
      return key;
    },
    consume(settings: UserSettings): boolean {
      prune(Date.now());
      return decrement(serializeSyncedSettings(settings));
    },
    release(key: string): void {
      decrement(key);
    },
  };
}

function isValidUserSettingsPayload(
  row: unknown,
  expectedUserId: string
): row is UserSettingsRow {
  if (!row || typeof row !== "object") {
    return false;
  }

  const candidate = row as Partial<UserSettingsRow>;
  if (candidate.user_id !== expectedUserId) {
    return false;
  }

  return (
    typeof candidate.weight_unit === "string" &&
    typeof candidate.temperature_unit === "string" &&
    typeof candidate.default_timer_mode === "string" &&
    typeof candidate.date_format === "string"
  );
}

const pendingRemovals = new WeakMap<object, Map<string, Promise<unknown>>>();

/**
 * Subscribes to Supabase Realtime INSERT and UPDATE changes on public.user_settings
 * scoped to the given userId, returning a cleanup function.
 */
export function subscribeToUserSettings(
  client: SupabaseClient<Database>,
  userId: string,
  onRemoteSettings: (settings: UserSettings) => void,
  onError?: (error: Error) => void
): () => void {
  if (!client || !userId || typeof client.channel !== "function") {
    return () => {};
  }

  const topic = `user_settings:${userId}`;
  const filter = `user_id=eq.${userId}`;
  let activeChannel: ReturnType<SupabaseClient<Database>["channel"]> | null = null;
  let unsubscribed = false;

  const handleChange = (payload: { new?: unknown } | undefined) => {
    if (isValidUserSettingsPayload(payload?.new, userId)) {
      onRemoteSettings(mapDbToUserSettings(payload.new));
    }
  };

  const startSubscription = () => {
    if (unsubscribed) {
      return;
    }

    const channel = client.channel(topic);
    activeChannel = channel;

    channel
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "user_settings", filter },
        handleChange
      )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "user_settings", filter },
        handleChange
      )
      .subscribe((status, err) => {
        if ((status === "CHANNEL_ERROR" || status === "TIMED_OUT") && onError) {
          onError(
            err instanceof Error
              ? err
              : new Error(`Settings realtime subscription ${status}`)
          );
        }
      });
  };

  const inFlightRemoval = pendingRemovals.get(client)?.get(topic);
  if (inFlightRemoval) {
    void inFlightRemoval.then(() => {
      startSubscription();
    });
  } else {
    startSubscription();
  }

  return () => {
    unsubscribed = true;
    if (!activeChannel) {
      return;
    }

    const channelToRemove = activeChannel;
    activeChannel = null;

    let removalResult: unknown;
    if (typeof client.removeChannel === "function") {
      removalResult = client.removeChannel(channelToRemove);
    } else if (typeof channelToRemove.unsubscribe === "function") {
      removalResult = channelToRemove.unsubscribe();
    }

    if (
      removalResult &&
      typeof (removalResult as PromiseLike<unknown>).then === "function"
    ) {
      let clientMap = pendingRemovals.get(client);
      if (!clientMap) {
        clientMap = new Map<string, Promise<unknown>>();
        pendingRemovals.set(client, clientMap);
      }
      let trackedPromise: Promise<void>;
      const clearRemoval = () => {
        if (clientMap?.get(topic) === trackedPromise) {
          clientMap.delete(topic);
        }
      };
      trackedPromise = Promise.resolve(removalResult).then(clearRemoval, clearRemoval);
      clientMap.set(topic, trackedPromise);
    }
  };
}
