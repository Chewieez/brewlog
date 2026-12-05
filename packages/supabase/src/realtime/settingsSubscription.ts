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

  const channel = client.channel(`user_settings:${userId}`);
  const filter = `user_id=eq.${userId}`;

  const handleChange = (payload: { new?: unknown } | undefined) => {
    if (isValidUserSettingsPayload(payload?.new, userId)) {
      onRemoteSettings(mapDbToUserSettings(payload.new));
    }
  };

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

  return () => {
    if (typeof client.removeChannel === "function") {
      void client.removeChannel(channel);
    } else if (typeof channel.unsubscribe === "function") {
      void channel.unsubscribe();
    }
  };
}
