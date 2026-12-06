# Issue #44: Live Cross-Device Settings Sync via Supabase Realtime

**Date:** 2026-11-29
**Size:** Small change
**Status:** Approved & Implemented ([PR #98](https://github.com/Chewieez/brewlog/pull/98))

## Intent & Why
Authenticated baristas often switch between web and mobile sessions during a brew workflow. Today, `SettingsContext` only fetches `public.user_settings` on provider mount or auth changes, leaving other active sessions with stale units, timer mode, or date formatting until reload. Subscribing to live database changes keeps preferences synchronized immediately across open devices.

## Goals
- Enable Supabase Realtime replication on `public.user_settings` via a new SQL migration.
- Export a shared `subscribeToUserSettings` subscription helper and synced-field helpers from `@brewlog/supabase`.
- Wire live `INSERT` and `UPDATE` subscriptions into both web (`apps/web`) and mobile (`apps/mobile`) `SettingsContext` providers, updating React state and device cache (`localStorage` / `AsyncStorage`) on remote changes.
- Suppress redundant echoes from optimistic local writes without causing rapid-toggle flicker.
- Preserve each device's local `theme` preference when applying remote settings rows.

## Non-Goals & Anti-Goals
- Do not sync `theme` (`'system' | 'tactile_dark' | 'studio_light'`) to Supabase; `theme` remains device-local.
- Do not add Realtime subscriptions to `beans`, `recipes`, `recipe_stages`, `equipment`, or `tasting_logs` in this change (tracked for a dedicated follow-up).
- Do not subscribe to `DELETE` events on `public.user_settings`.
- Do not rely on `updated_at` timestamp comparisons for echo suppression, because `tr_user_settings_updated_at` overwrites client timestamps with PostgreSQL `NOW()`.

## Constraints
- `user_settings` RLS (`auth.uid() = user_id`) already restricts row access; Realtime listeners must still filter by `user_id=eq.${userId}` and guard unconfigured (`supabase === null`) or partial test-mock clients.
- Subscription `useEffect` must key on `user?.id` so silent token refreshes do not tear down and recreate the WebSocket channel.
- Unmount, sign-out, and account switches must cleanly remove the Realtime channel.
- Zero emoji in code, comments, tests, or documentation.

## Approaches Considered
- **Approach A — Shared `@brewlog/supabase` subscription helper + synced-field diff & pending-echo guard (Selected):** Centralizes channel naming, `INSERT`/`UPDATE` filter configuration, `mapDbToUserSettings()` parsing, and `removeChannel` cleanup in `@brewlog/supabase`, while each `SettingsContext` handles local storage, `theme` preservation, and echo suppression. Chosen because web and mobile already share `@brewlog/supabase` settings mappers, and a pending-echo signature guard prevents rapid sequential toggles (e.g., `metric -> imperial -> metric`) from flickering on intermediate echoes.
- **Approach B — Inline `supabase.channel()` per app + field-equality check only (Rejected):** Leaves `@brewlog/supabase` untouched, but duplicates identical subscription/cleanup logic in web and mobile and risks intermediate-echo flicker on rapid local toggles.
- **Approach C — Supabase Broadcast channel (Dropped):** Requires every writer to manually broadcast and misses direct database/SQL edits, whereas `postgres_changes` keeps PostgreSQL as the single source of truth.

## Design Decisions
- **Database Migration (`packages/supabase/migrations/006_enable_user_settings_realtime.sql`):**
  - Idempotently add `public.user_settings` to the `supabase_realtime` publication if not already present.
- **Shared Realtime Helper (`packages/supabase/src/realtime/settingsSubscription.ts`, re-exported from `packages/supabase/src/index.ts`):**
  - `areSyncedSettingsEqual(a, b)`: compares the four cloud-synced fields (`weightUnit`, `temperatureUnit`, `defaultTimerMode`, `dateFormat`), ignoring `theme`.
  - `serializeSyncedSettings(settings)`: returns a deterministic string key of the four cloud-synced fields.
  - `subscribeToUserSettings(client, userId, onRemoteSettings, onError?)`:
    - Returns a no-op cleanup if `typeof client.channel !== 'function'`.
    - Creates channel `user_settings:${userId}` and listens to `postgres_changes` for `INSERT` and `UPDATE` on `{ schema: 'public', table: 'user_settings', filter: \`user_id=eq.${userId}\` }`.
    - Validates `payload.new` is a non-null object, maps it via `mapDbToUserSettings()`, and invokes `onRemoteSettings`.
    - Subscribes with a status callback that invokes `onError` on `CHANNEL_ERROR` or `TIMED_OUT`.
    - Returns a cleanup function calling `client.removeChannel(channel)` (falling back to `channel.unsubscribe()` if needed).
- **Web & Mobile `SettingsContext.tsx`:**
  - Key both initial cloud fetch and Realtime subscription effects on `user?.id` so JWT refreshes do not re-fetch or churn the channel.
  - Maintain `pendingEchoesRef` (`Map<string, number>` mapping `serializeSyncedSettings(...)` to an expiry timestamp, e.g. `now + 5000ms`).
  - Before executing an authenticated `upsert` in `updateSettings` or `resetToDefaults`, record the serialized synced fields in `pendingEchoesRef` (only clearing/pruning expired entries).
  - On incoming `onRemoteSettings(remoteSettings)`:
    1. Prune expired entries from `pendingEchoesRef`.
    2. If `pendingEchoesRef` contains `serializeSyncedSettings(remoteSettings)`, delete that entry and skip (self-echo suppressed).
    3. If `areSyncedSettingsEqual(remoteSettings, settingsRef.current)` is true, skip (no-op).
    4. Otherwise merge `{ ...remoteSettings, theme: settingsRef.current.theme ?? 'system' }`, update `settingsRef.current` and React state, and persist to `localStorage` (web) / `AsyncStorage` (mobile).
  - On subscription status error (`onError`), log and report via `captureSyncError('settings', 'fetch', err)` consistently with existing sync error handling.
- **Left to Planning / Implementation:**
  - Exact unit test structure across `@brewlog/supabase`, `@brewlog/web`, and `@brewlog/mobile`, plus ensuring existing test mocks that render `<SettingsProvider>` stay compatible.
  - Required documentation updates (`README.md`, `docs/ROADMAP.md`, `docs/devlogs/`) per `AGENTS.md` prior to PR completion.
