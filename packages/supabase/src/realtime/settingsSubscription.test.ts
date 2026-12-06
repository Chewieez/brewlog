import { describe, it, expect, vi } from "vitest";
import { UserSettings } from "@brewlog/core";
import {
  areSyncedSettingsEqual,
  serializeSyncedSettings,
  createSettingsEchoGuard,
  subscribeToUserSettings,
} from "../index";

describe("settingsSubscription", () => {
  const baseSettings: UserSettings = {
    weightUnit: "metric",
    temperatureUnit: "celsius",
    defaultTimerMode: "free_brew",
    dateFormat: "locale",
    theme: "system",
  };

  describe("areSyncedSettingsEqual", () => {
    it("returns true when synced fields match regardless of theme", () => {
      expect(
        areSyncedSettingsEqual(
          { ...baseSettings, theme: "tactile_dark" },
          { ...baseSettings, theme: "studio_light" }
        )
      ).toBe(true);

      expect(
        areSyncedSettingsEqual(baseSettings, {
          weightUnit: "metric",
          temperatureUnit: "celsius",
          defaultTimerMode: "free_brew",
          dateFormat: "locale",
        })
      ).toBe(true);
    });

    it("returns false when any synced field differs", () => {
      expect(
        areSyncedSettingsEqual(baseSettings, {
          ...baseSettings,
          weightUnit: "imperial",
        })
      ).toBe(false);
      expect(
        areSyncedSettingsEqual(baseSettings, {
          ...baseSettings,
          temperatureUnit: "fahrenheit",
        })
      ).toBe(false);
      expect(
        areSyncedSettingsEqual(baseSettings, {
          ...baseSettings,
          defaultTimerMode: "recipe",
        })
      ).toBe(false);
      expect(
        areSyncedSettingsEqual(baseSettings, {
          ...baseSettings,
          dateFormat: "YYYY-MM-DD",
        })
      ).toBe(false);
    });
  });

  describe("serializeSyncedSettings", () => {
    it("produces identical keys regardless of theme and distinct keys for synced field changes", () => {
      const darkKey = serializeSyncedSettings({
        ...baseSettings,
        theme: "tactile_dark",
      });
      const lightKey = serializeSyncedSettings({
        ...baseSettings,
        theme: "studio_light",
      });
      const imperialKey = serializeSyncedSettings({
        ...baseSettings,
        weightUnit: "imperial",
      });

      expect(darkKey).toBe(lightKey);
      expect(darkKey).not.toBe(imperialKey);
    });
  });

  describe("createSettingsEchoGuard", () => {
    it("tracks, consumes, and releases pending echoes and expires stale entries", () => {
      vi.useFakeTimers();
      try {
        const guard = createSettingsEchoGuard(1000);
        const imperial = { ...baseSettings, weightUnit: "imperial" as const };

        const token1 = guard.record(imperial);
        const token2 = guard.record(imperial);
        expect(guard.consume(imperial)).toBe(true);
        guard.release(token2);
        expect(guard.consume(imperial)).toBe(false);

        guard.record(imperial);
        vi.advanceTimersByTime(1001);
        expect(guard.consume(imperial)).toBe(false);
      } finally {
        vi.useRealTimers();
      }
    });

    it("does not allow an expired write release token to cancel a newer identical write", () => {
      vi.useFakeTimers();
      try {
        const guard = createSettingsEchoGuard(1000);
        const imperial = { ...baseSettings, weightUnit: "imperial" as const };

        const expiredToken = guard.record(imperial);
        vi.advanceTimersByTime(1001);

        const activeToken = guard.record(imperial);
        expect(expiredToken).not.toBe(activeToken);

        guard.release(expiredToken);
        expect(guard.consume(imperial)).toBe(true);
        expect(guard.consume(imperial)).toBe(false);
      } finally {
        vi.useRealTimers();
      }
    });
  });

  describe("subscribeToUserSettings", () => {
    function createMockClient() {
      const handlers: Record<string, (payload: any) => void> = {};
      let statusCallback: ((status: string, err?: unknown) => void) | undefined;

      const channel: any = {
        on: vi.fn((type: string, filter: { event: string }, cb: (payload: any) => void) => {
          handlers[`${type}:${filter.event}`] = cb;
          return channel;
        }),
        subscribe: vi.fn((cb?: (status: string, err?: unknown) => void) => {
          statusCallback = cb;
          return channel;
        }),
        unsubscribe: vi.fn(),
      };

      const client: any = {
        channel: vi.fn(() => channel),
        removeChannel: vi.fn(),
      };

      return {
        client,
        channel,
        handlers,
        emitStatus: (status: string, err?: unknown) => statusCallback?.(status, err),
      };
    }

    it("subscribes to INSERT and UPDATE postgres_changes scoped to user_id and removes channel on cleanup", () => {
      const { client, channel } = createMockClient();
      const onRemoteSettings = vi.fn();

      const unsubscribe = subscribeToUserSettings(client, "user-123", onRemoteSettings);

      expect(client.channel).toHaveBeenCalledWith("user_settings:user-123");
      expect(channel.on).toHaveBeenCalledWith(
        "postgres_changes",
        {
          event: "INSERT",
          schema: "public",
          table: "user_settings",
          filter: "user_id=eq.user-123",
        },
        expect.any(Function)
      );
      expect(channel.on).toHaveBeenCalledWith(
        "postgres_changes",
        {
          event: "UPDATE",
          schema: "public",
          table: "user_settings",
          filter: "user_id=eq.user-123",
        },
        expect.any(Function)
      );
      expect(channel.subscribe).toHaveBeenCalledTimes(1);

      unsubscribe();
      expect(client.removeChannel).toHaveBeenCalledWith(channel);
    });

    it("maps valid INSERT and UPDATE payloads with mapDbToUserSettings", () => {
      const { client, handlers } = createMockClient();
      const onRemoteSettings = vi.fn();

      subscribeToUserSettings(client, "user-123", onRemoteSettings);

      handlers["postgres_changes:INSERT"]({
        new: {
          user_id: "user-123",
          weight_unit: "imperial",
          temperature_unit: "fahrenheit",
          default_timer_mode: "recipe",
          date_format: "YYYY-MM-DD",
          created_at: "2026-12-05T00:00:00Z",
          updated_at: "2026-12-05T00:00:00Z",
        },
      });

      handlers["postgres_changes:UPDATE"]({
        new: {
          user_id: "user-123",
          weight_unit: "metric",
          temperature_unit: "celsius",
          default_timer_mode: "free_brew",
          date_format: "DD/MM/YYYY",
          created_at: "2026-12-05T00:00:00Z",
          updated_at: "2026-12-05T00:01:00Z",
        },
      });

      expect(onRemoteSettings).toHaveBeenNthCalledWith(1, {
        weightUnit: "imperial",
        temperatureUnit: "fahrenheit",
        defaultTimerMode: "recipe",
        dateFormat: "YYYY-MM-DD",
      });
      expect(onRemoteSettings).toHaveBeenNthCalledWith(2, {
        weightUnit: "metric",
        temperatureUnit: "celsius",
        defaultTimerMode: "free_brew",
        dateFormat: "DD/MM/YYYY",
      });
    });

    it("ignores null, malformed, or cross-user payloads without throwing", () => {
      const { client, handlers } = createMockClient();
      const onRemoteSettings = vi.fn();

      subscribeToUserSettings(client, "user-123", onRemoteSettings);

      const updateHandler = handlers["postgres_changes:UPDATE"];
      expect(() => updateHandler(undefined)).not.toThrow();
      expect(() => updateHandler({ new: null })).not.toThrow();
      expect(() => updateHandler({ new: "not-an-object" })).not.toThrow();
      expect(() => updateHandler({ new: { user_id: "user-123" } })).not.toThrow();
      expect(() =>
        updateHandler({
          new: {
            user_id: "other-user",
            weight_unit: "imperial",
            temperature_unit: "fahrenheit",
            default_timer_mode: "recipe",
            date_format: "YYYY-MM-DD",
          },
        })
      ).not.toThrow();

      expect(onRemoteSettings).not.toHaveBeenCalled();
    });

    it("invokes onError when channel status is CHANNEL_ERROR or TIMED_OUT", () => {
      const { client, emitStatus } = createMockClient();
      const onRemoteSettings = vi.fn();
      const onError = vi.fn();

      subscribeToUserSettings(client, "user-123", onRemoteSettings, onError);

      emitStatus("SUBSCRIBED");
      expect(onError).not.toHaveBeenCalled();

      const explicitError = new Error("Realtime connection dropped");
      emitStatus("CHANNEL_ERROR", explicitError);
      expect(onError).toHaveBeenNthCalledWith(1, explicitError);

      emitStatus("TIMED_OUT");
      expect(onError).toHaveBeenNthCalledWith(
        2,
        expect.objectContaining({ message: "Settings realtime subscription TIMED_OUT" })
      );
    });

    it("handles missing channel method, empty userId, and missing removeChannel fallback safely", () => {
      const noChannelClient: any = {};
      const noop1 = subscribeToUserSettings(noChannelClient, "user-123", vi.fn());
      expect(() => noop1()).not.toThrow();

      const { client, channel } = createMockClient();
      const noop2 = subscribeToUserSettings(client, "", vi.fn());
      expect(client.channel).not.toHaveBeenCalled();
      expect(() => noop2()).not.toThrow();

      delete client.removeChannel;
      const unsubscribe = subscribeToUserSettings(client, "user-123", vi.fn());
      unsubscribe();
      expect(channel.unsubscribe).toHaveBeenCalledTimes(1);
    });

    it("waits for an in-flight removeChannel teardown on the same client and topic before resubscribing", async () => {
      let resolveRemoval!: (value: string) => void;
      const { client, channel } = createMockClient();
      client.removeChannel = vi.fn(
        () =>
          new Promise<string>((resolve) => {
            resolveRemoval = resolve;
          })
      );

      const unsubscribe1 = subscribeToUserSettings(client, "user-123", vi.fn());
      expect(client.channel).toHaveBeenCalledTimes(1);

      unsubscribe1();
      expect(client.removeChannel).toHaveBeenCalledWith(channel);

      // Re-subscribe immediately while phx_leave / removeChannel is still in flight
      const unsubscribe2 = subscribeToUserSettings(client, "user-123", vi.fn());
      expect(client.channel).toHaveBeenCalledTimes(1);

      resolveRemoval("ok");
      await vi.waitFor(() => expect(client.channel).toHaveBeenCalledTimes(2));
      unsubscribe2();
    });

    it("does not subscribe if unsubscribed while awaiting an in-flight removeChannel teardown", async () => {
      let resolveRemoval!: (value: string) => void;
      const { client } = createMockClient();
      client.removeChannel = vi.fn(
        () =>
          new Promise<string>((resolve) => {
            resolveRemoval = resolve;
          })
      );

      const unsubscribe1 = subscribeToUserSettings(client, "user-123", vi.fn());
      unsubscribe1();

      const unsubscribe2 = subscribeToUserSettings(client, "user-123", vi.fn());
      unsubscribe2();

      resolveRemoval("ok");
      await new Promise((resolve) => setTimeout(resolve, 0));

      expect(client.channel).toHaveBeenCalledTimes(1);
    });
  });
});
