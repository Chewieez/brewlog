# Devlog: Issue #44 — Live Cross-Device Settings Sync via Supabase Realtime

**Date:** 2026-12-05
**Issue:** [#44](https://github.com/Chewieez/brewlog/issues/44)
**PR:** [#98](https://github.com/Chewieez/brewlog/pull/98)
**Design Spec:** [`docs/superpowers/specs/2026-11-29-issue-44-settings-realtime-sync-design.md`](../superpowers/specs/2026-11-29-issue-44-settings-realtime-sync-design.md)
**Implementation Plan:** [`docs/superpowers/plans/2026-12-05-issue-44-settings-realtime-sync.md`](../superpowers/plans/2026-12-05-issue-44-settings-realtime-sync.md)

## Executive Summary
Added Supabase Realtime `postgres_changes` subscriptions to `SettingsContext` on both web and mobile so preference updates (`weightUnit`, `temperatureUnit`, `defaultTimerMode`, `dateFormat`) sync live across active sessions without reloading or remounting the provider.

## Problem Statement
Previously, `SettingsContext` only fetched `public.user_settings` on mount or authentication state changes. Modifying a preference on one device left other open web or mobile sessions displaying stale units, timer mode, or date formats until reload.

## Architecture & Cross-Package Deliverables
- **Database Migration (`packages/supabase/migrations/006_enable_user_settings_realtime.sql`):**
  - Idempotently adds `public.user_settings` to the `supabase_realtime` publication if the publication exists and the table is not yet included.
- **Shared Realtime Subscription & Echo Guard (`packages/supabase/src/realtime/settingsSubscription.ts`, re-exported via `packages/supabase/src/index.ts`):**
  - `areSyncedSettingsEqual(a, b)`: compares the four cloud-synced fields (`weightUnit`, `temperatureUnit`, `defaultTimerMode`, `dateFormat`) while ignoring device-local `theme`.
  - `serializeSyncedSettings(settings)`: creates a deterministic key of the four synced fields.
  - `createSettingsEchoGuard(ttlMs = 5000)`: tracks in-flight local mutations by opaque per-write token with TTL pruning so returning self-echoes (including stale intermediate values during rapid toggles such as `metric -> imperial -> metric`) are suppressed cleanly without relying on `updated_at` timestamps or allowing expired write failures to cancel newer identical writes.
  - `subscribeToUserSettings(client, userId, onRemoteSettings, onError?)`: creates channel `user_settings:${userId}`, listens for `INSERT` and `UPDATE` `postgres_changes` filtered by `user_id=eq.${userId}`, validates `payload.new` (ignoring malformed or mismatched `user_id` rows), maps valid payloads via `mapDbToUserSettings()`, surfaces `CHANNEL_ERROR` / `TIMED_OUT` statuses to `onError`, serializes re-subscription behind any in-flight `removeChannel` teardown on the same client/topic via a `WeakMap<object, Map<string, Promise<unknown>>>` (while staying synchronous when no teardown is pending), and returns a cleanup function calling `removeChannel` (with `channel.unsubscribe()` fallback and safe no-ops for unconfigured or partial mock clients).
- **Web & Mobile State (`apps/web/src/features/settings/SettingsContext.tsx` & `apps/mobile/src/features/settings/SettingsContext.tsx`):**
  - Keyed both initial cloud fetch and Realtime subscription effects on `user?.id` so silent JWT token refreshes do not re-fetch or tear down/recreate the WebSocket channel.
  - On mobile, tracked `cacheHydrated` state so Realtime subscriptions wait until `loadCachedSettings()` hydrates `settingsRef.current` from `AsyncStorage`, preventing early remote events from overwriting a persisted local theme with `'system'`.
  - Wired `updateSettings`, `resetToDefaults`, and initial cloud insertion to capture `echoGuardRef.current` before async awaits, record/release per-write tokens safely (including thrown `initSettings` upserts), skip cloud upserts in `updateSettings` when only device-local `theme` changed (`areSyncedSettingsEqual(prev, next)`), and reset the echo guard on `userId` cleanup/account switches so prior-user pending echoes or late rejections cannot interfere with a newly signed-in user.
  - Guarded both `onRemoteSettings` and `onError` callbacks with an active effect flag (`isActive` on web, `isMounted` on mobile) flipped on cleanup to ignore late in-flight frames during async channel teardown.
  - On non-echo remote updates that differ from `settingsRef.current`, merged `{ ...remoteSettings, theme: settingsRef.current.theme ?? 'system' }` to preserve device-local `theme`, updated `settingsRef.current` and React state, and persisted to `localStorage` (web) or `AsyncStorage` (mobile).
  - Routed subscription errors through `captureSyncError('settings', 'fetch', err)` alongside `console.error`.

## Security & Reliability Safeguards
- **Row-Level Scoping:** Subscriptions filter by `user_id=eq.${userId}`, matching `public.user_settings` RLS policies, and `subscribeToUserSettings` verifies `payload.new.user_id === userId` before invoking callbacks.
- **Device-Local Theme Preservation:** `theme` stays local to each device and is preserved across remote `INSERT` and `UPDATE` events (including waiting for initial mobile `AsyncStorage` hydration before subscribing).
- **Clean Teardown & Guardrails:** Channel subscriptions are removed on unmount, sign-out, and account switches; pending `removeChannel` teardowns are awaited before topic reuse; late callbacks during async teardown are ignored; echo guard instances are captured per mutation and cleared across `userId` transitions; and unconfigured/partial mock clients are guarded safely.

## Automated Verification Evidence
- `npm run typecheck`: Passed across all 5 workspaces (`@brewlog/core`, `@brewlog/supabase`, `@brewlog/ui`, `@brewlog/mobile`, `@brewlog/web`).
- `npm test`:
  - `@brewlog/core`: 8 files, 102/102 passed
  - `@brewlog/supabase`: 5 files, 41/41 passed (`settingsSubscription.test.ts`: 12/12 passed)
  - `@brewlog/ui`: 14 files, 81/81 passed
  - `@brewlog/mobile`: 61 files, 572/572 passed (`SettingsContext.test.tsx`: 23/23 passed, `SettingsModalScreen.test.tsx`: 10/10 passed)
  - `@brewlog/web`: 32 files, 336/336 passed (`SettingsContext.test.tsx`: 25/25 passed, `SettingsRoute.test.tsx`: 13/13 passed, `Header.test.tsx`: 5/5 passed)
- `npm run build`: `@brewlog/web` production build (`tsc -b && vite build`) succeeded in 1.39s.
- `npm run test:e2e --workspace=@brewlog/web`: 19/19 Playwright E2E tests passed (8.0s).
- Zero-emoji check (`check_no_emoji.py`): Passed on all modified and created files.
