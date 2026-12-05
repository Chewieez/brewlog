# Issue #44: Live Cross-Device Settings Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable live cross-device synchronization of user preferences across web and mobile `SettingsContext` providers via Supabase Realtime `postgres_changes` subscriptions.

**Architecture:** Add a SQL migration enabling `supabase_realtime` replication on `public.user_settings`, export a shared `subscribeToUserSettings` helper (plus synced-field equality/serialization helpers) from `@brewlog/supabase`, and wire both web and mobile `SettingsContext` providers to subscribe by `user.id`, suppress local optimistic echoes, preserve device-local `theme`, and update React state plus device storage.

**Tech Stack:** PostgreSQL / Supabase Realtime (`@supabase/supabase-js` v2), TypeScript, React 19, React Native (Expo SDK 58), `localStorage`, `@react-native-async-storage/async-storage`, Vitest, React Testing Library.

**Spec:** `docs/superpowers/specs/2026-11-29-issue-44-settings-realtime-sync-design.md`

## Global Constraints
- Keep `theme` (`'system' | 'tactile_dark' | 'studio_light'`) strictly device-local; incoming remote `user_settings` rows must merge with `settingsRef.current.theme ?? 'system'`.
- Do not add Realtime subscriptions to `beans`, `recipes`, `recipe_stages`, `equipment`, or `tasting_logs` in this plan.
- Do not subscribe to `DELETE` events on `public.user_settings`.
- Do not rely on `updated_at` comparisons for echo detection (overwritten by `tr_user_settings_updated_at`).
- Key Realtime and initial fetch effects on `user?.id` so silent JWT token refreshes do not re-fetch or churn the WebSocket channel.
- Guard cleanly when `supabase` is `null` or lacks `.channel` (partial test mocks), and remove the channel on unmount/sign-out/account switch.
- Zero emoji in code, comments, tests, commit messages, or documentation.

## Review Focus
1. **Device-local `theme` preservation on remote `INSERT`/`UPDATE`:** Incoming `user_settings` payloads lack `theme`; applying a remote event must retain `settingsRef.current.theme ?? 'system'` rather than clearing it or resetting to `'system'`. *(Pinned in Tasks 3, 4)*
2. **Rapid sequential toggles / intermediate echoes:** Toggling `metric -> imperial -> metric` before the first upsert's Realtime echo arrives must not revert state or local storage back to `imperial` when the first echo arrives. *(Pinned in Tasks 3, 4)*
3. **Malformed or unexpected `payload.new`:** If `payload.new` is missing, `null`, non-object, or carries a mismatched `user_id`, `subscribeToUserSettings` must ignore it safely without throwing or invoking `onRemoteSettings`. *(Pinned in Task 2)*
4. **Channel cleanup & partial test mocks / unconfigured client:** Signing out, switching users, or unmounting must call `removeChannel(channel)` (or `channel.unsubscribe()` fallback), and missing `client.channel` must return a safe no-op cleanup. *(Pinned in Tasks 2, 3, 4)*
5. **JWT token refresh stability:** Updating `useAuth().user` to a new object reference with the same `user.id` must not tear down and recreate the channel or re-run `initSettings`. *(Pinned in Tasks 3, 4)*

---

### Task 1: Enable Supabase Realtime Publication for `public.user_settings`

**Files:**
- Create: `packages/supabase/migrations/006_enable_user_settings_realtime.sql`

**Interfaces:**
- Consumes: `public.user_settings` table created in `packages/supabase/migrations/005_create_user_settings.sql`
- Produces: Idempotent SQL migration adding `public.user_settings` to the `supabase_realtime` publication

- [ ] **Step 1: Create `packages/supabase/migrations/006_enable_user_settings_realtime.sql`**

Write an idempotent PostgreSQL migration block that checks `pg_publication_tables` for `pubname = 'supabase_realtime'`, `schemaname = 'public'`, and `tablename = 'user_settings'`, and runs `ALTER PUBLICATION supabase_realtime ADD TABLE public.user_settings;` only if missing (and only if the `supabase_realtime` publication exists, or standard `pg_publication` check).

```sql
-- Migration 006: Enable Supabase Realtime for user_settings
DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM pg_publication
    WHERE pubname = 'supabase_realtime'
  ) AND NOT EXISTS (
    SELECT 1
    FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'user_settings'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.user_settings;
  END IF;
END
$$;
```

- [ ] **Step 2: Verify migration syntax and zero-emoji compliance**

Check the file contents and verify no non-ASCII emoji characters or destructive DDL exist.

- [ ] **Step 3: Commit**

```bash
git add packages/supabase/migrations/006_enable_user_settings_realtime.sql
git commit -m "feat(supabase): enable realtime publication on user_settings"
```

---

### Task 2: Shared `subscribeToUserSettings` Helper in `@brewlog/supabase`

**Files:**
- Create: `packages/supabase/src/realtime/settingsSubscription.ts`
- Modify: `packages/supabase/src/index.ts:1-6`
- Test: `packages/supabase/src/realtime/settingsSubscription.test.ts`

**Interfaces:**
- Consumes: `SupabaseClient`, `Database`, `UserSettingsRow` from `../database.types`, `mapDbToUserSettings` from `../mappers`, `UserSettings` from `@brewlog/core`
- Produces (exported from `packages/supabase/src/index.ts`):
  - `export function areSyncedSettingsEqual(a: UserSettings, b: UserSettings): boolean`
  - `export function serializeSyncedSettings(settings: UserSettings): string`
  - `export function subscribeToUserSettings(client: SupabaseClient<Database>, userId: string, onRemoteSettings: (settings: UserSettings) => void, onError?: (error: Error) => void): () => void`

- [ ] **Step 1: Write failing unit tests in `packages/supabase/src/realtime/settingsSubscription.test.ts`**

Create unit tests importing `areSyncedSettingsEqual`, `serializeSyncedSettings`, and `subscribeToUserSettings` from `../index`:
1. `areSyncedSettingsEqual` returns `true` when `weightUnit`, `temperatureUnit`, `defaultTimerMode`, and `dateFormat` match even if `theme` differs (`'tactile_dark'` vs `'studio_light'` or `undefined`), and `false` when any of the 4 synced fields differs.
2. `serializeSyncedSettings` produces identical keys regardless of `theme`, and distinct keys when any of the 4 synced fields changes.
3. `subscribeToUserSettings` subscribes on channel `user_settings:${userId}` with `postgres_changes` listeners for both `event: 'INSERT'` and `event: 'UPDATE'` (`schema: 'public'`, `table: 'user_settings'`, `filter: 'user_id=eq.' + userId`), calls `subscribe()`, and returns an unsubscribe function that invokes `client.removeChannel(channel)`.
4. Incoming `INSERT` and `UPDATE` payloads with valid `payload.new` rows invoke `onRemoteSettings` with `mapDbToUserSettings(row)`.
5. Malformed payloads (`payload.new` is `null`, `undefined`, or missing required string fields) or payloads with a different `payload.new.user_id` than `userId` are safely ignored without throwing or calling `onRemoteSettings`.
6. Channel status `'CHANNEL_ERROR'` or `'TIMED_OUT'` invokes `onError` with an `Error` instance (preserving the passed error message when provided).
7. When `client.channel` is missing (partial mock) or `userId` is empty, returns a no-op cleanup without throwing; when `client.removeChannel` is absent on cleanup, falls back to `channel.unsubscribe()`.

- [ ] **Step 2: Run test to verify it fails**

Run: `npm --workspace=@brewlog/supabase test -- src/realtime/settingsSubscription.test.ts`
Expected: FAIL because `./realtime/settingsSubscription` does not exist.

- [ ] **Step 3: Implement `settingsSubscription.ts` and export from `packages/supabase/src/index.ts`**

Create `packages/supabase/src/realtime/settingsSubscription.ts`:
- `areSyncedSettingsEqual(a: UserSettings, b: UserSettings): boolean`: compares `weightUnit`, `temperatureUnit`, `defaultTimerMode`, and `dateFormat`.
- `serializeSyncedSettings(settings: UserSettings): string`: returns `` `${settings.weightUnit}|${settings.temperatureUnit}|${settings.defaultTimerMode}|${settings.dateFormat}` ``.
- `isValidUserSettingsPayload(row: unknown, expectedUserId: string): row is UserSettingsRow`: checks `row !== null && typeof row === 'object'`, checks `(row as Partial<UserSettingsRow>).user_id === expectedUserId` (if `user_id` is present on row, or requires `typeof user_id === 'string' && user_id === expectedUserId`), and verifies `weight_unit`, `temperature_unit`, `default_timer_mode`, `date_format` are strings.
- `subscribeToUserSettings(client, userId, onRemoteSettings, onError?)`:
  - Guard `if (!client || !userId || typeof client.channel !== 'function') return () => {};`.
  - Create `const channel = client.channel(\`user_settings:${userId}\`);`.
  - Define `handleChange = (payload: { new?: unknown }) => { if (isValidUserSettingsPayload(payload?.new, userId)) { onRemoteSettings(mapDbToUserSettings(payload.new)); } };`.
  - Chain `.on('postgres_changes', { event: 'INSERT', schema: 'public', table: 'user_settings', filter: \`user_id=eq.${userId}\` }, handleChange)` and `.on('postgres_changes', { event: 'UPDATE', schema: 'public', table: 'user_settings', filter: \`user_id=eq.${userId}\` }, handleChange)`.
  - Call `.subscribe((status, err) => { if ((status === 'CHANNEL_ERROR' || status === 'TIMED_OUT') && onError) { onError(err instanceof Error ? err : new Error(\`Settings realtime subscription ${status}\`)); } })`.
  - Return cleanup `() => { if (typeof client.removeChannel === 'function') { void client.removeChannel(channel); } else if (typeof channel?.unsubscribe === 'function') { void channel.unsubscribe(); } }`.
- Re-export `export * from "./realtime/settingsSubscription";` in `packages/supabase/src/index.ts`.

- [ ] **Step 4: Run tests and typecheck to verify pass**

Run: `npm --workspace=@brewlog/supabase test && npm --workspace=@brewlog/supabase run typecheck`
Expected: PASS (all `@brewlog/supabase` tests green, 0 TypeScript errors).

- [ ] **Step 5: Commit**

```bash
git add packages/supabase/src/realtime/settingsSubscription.ts packages/supabase/src/realtime/settingsSubscription.test.ts packages/supabase/src/index.ts
git commit -m "feat(supabase): add subscribeToUserSettings realtime helper"
```

---

### Task 3: Wire Realtime Sync & Echo Guard into Web `SettingsContext`

**Files:**
- Modify: `apps/web/src/features/settings/SettingsContext.tsx:1-218`
- Test: `apps/web/src/features/settings/SettingsContext.test.tsx:1-400`

**Interfaces:**
- Consumes: `subscribeToUserSettings`, `areSyncedSettingsEqual`, `serializeSyncedSettings` from `@brewlog/supabase`; `captureSyncError` from `../../lib/sentry`
- Produces: Live cross-device sync in web `SettingsProvider` preserving local `theme`, keyed on `user?.id`, with pending-echo suppression

- [ ] **Step 1: Extend mock and write failing tests in `apps/web/src/features/settings/SettingsContext.test.tsx`**

In `apps/web/src/features/settings/SettingsContext.test.tsx`:
- Add `mockChannel`, `mockRemoveChannel`, `mockOn`, `mockSubscribe`, `mockUnsubscribe` to the `../../lib/supabase` mock and reset them in `beforeEach` (capturing registered `postgres_changes` callbacks and `subscribe` status callback so tests can simulate `INSERT`, `UPDATE`, and `CHANNEL_ERROR`).
- Add tests:
  1. `subscribes to user_settings realtime channel for signed-in user and cleans up on sign-out and unmount`: asserts `mockChannel` called with `'user_settings:web-user-123'`, `INSERT` and `UPDATE` listeners registered with `filter: 'user_id=eq.web-user-123'`, and `mockRemoveChannel` called when `user` becomes `null` or hook unmounts.
  2. `applies remote UPDATE and INSERT payloads to state and localStorage while preserving local theme`: start with `theme: 'studio_light'`, trigger simulated remote `UPDATE` (`weight_unit: 'imperial'`, `default_timer_mode: 'recipe'`), verify `result.current.settings` updates synced fields while keeping `theme: 'studio_light'`, `document.documentElement.getAttribute('data-theme') === 'studio-light'`, and `localStorage` reflects the merged settings; verify `INSERT` also hydrates remote settings.
  3. `suppresses local optimistic echoes including rapid sequential toggles`:
     - Call `updateSettings({ weightUnit: 'imperial' })` then `updateSettings({ weightUnit: 'metric' })`, then simulate the stale intermediate `'imperial'` echo followed by `'metric'` echo; verify `result.current.settings.weightUnit` remains `'metric'` throughout without reverting to `'imperial'`, and verify `resetToDefaults()` echo is also suppressed.
  4. `does not re-subscribe or re-fetch when user object reference changes with the same id`: rerender with a cloned `{ id: 'web-user-123', email: 'a@b.com' }` user object and verify `mockChannel`, `mockRemoveChannel`, and `mockFrom` call counts do not increase.
  5. `reports realtime channel errors safely without crashing`: trigger `subscribe` callback with `'CHANNEL_ERROR'`, verify `console.error` (or Sentry capture) is called without breaking settings state.

- [ ] **Step 2: Run targeted web test to verify failure**

Run: `npm --workspace=@brewlog/web test -- src/features/settings/SettingsContext.test.tsx`
Expected: FAIL because `SettingsContext.tsx` does not subscribe to Realtime yet.

- [ ] **Step 3: Implement Realtime sync & echo guard in `apps/web/src/features/settings/SettingsContext.tsx`**

In `apps/web/src/features/settings/SettingsContext.tsx`:
- Import `subscribeToUserSettings`, `areSyncedSettingsEqual`, `serializeSyncedSettings` from `@brewlog/supabase`.
- Add `const pendingEchoesRef = useRef<Map<string, number>>(new Map());` with a constant `ECHO_SUPPRESSION_TTL_MS = 5000` and helper functions `pruneExpiredEchoes(map, now)` / `recordPendingEcho(settings)` / `consumePendingEcho(settings)`.
- Extract `const userId = user?.id ?? null;` and update the initial sync `useEffect` dependency from `[user]` to `[userId]` (also keeping `settingsRef.current = merged` in sync when `initSettings` applies remote data).
- Add a Realtime subscription `useEffect` keyed on `[userId]`:
  - If `!supabase || !userId`, return.
  - Subscribe via `subscribeToUserSettings(supabase, userId, handleRemoteSettings, handleRealtimeError)`.
  - In `handleRemoteSettings(remoteSettings)`:
    - Prune expired entries in `pendingEchoesRef.current`.
    - If `consumePendingEcho(remoteSettings)` returns `true`, return (suppressed self-echo).
    - If `areSyncedSettingsEqual(remoteSettings, settingsRef.current)`, return (already in sync).
    - Merge `{ ...remoteSettings, theme: settingsRef.current.theme ?? 'system' }`, assign `settingsRef.current = merged`, call `setSettings(merged)`, and `persistCachedSettings(merged)`.
  - In `handleRealtimeError(err)`: log error and call `captureSyncError('settings', 'fetch', err)`.
  - Return the unsubscribe cleanup function.
- In `updateSettings` and `resetToDefaults`: when `supabase && userId`, record `serializeSyncedSettings(nextSettings)` in `pendingEchoesRef.current` before `upsert` (and delete that entry if `upsert` returns an error or throws). Use `userId` in `useCallback` dependencies (`[userId]`).

- [ ] **Step 4: Run web tests and typecheck to verify pass**

Run: `npm --workspace=@brewlog/web test -- src/features/settings/SettingsContext.test.tsx src/routes/SettingsRoute.test.tsx src/components/shared/Header.test.tsx && npm --workspace=@brewlog/web run typecheck`
Expected: PASS across all three test suites and 0 TypeScript errors.

- [ ] **Step 5: Commit**

```bash
git add apps/web/src/features/settings/SettingsContext.tsx apps/web/src/features/settings/SettingsContext.test.tsx
git commit -m "feat(web): subscribe to user_settings realtime updates in SettingsContext"
```

---

### Task 4: Wire Realtime Sync & Echo Guard into Mobile `SettingsContext`

**Files:**
- Modify: `apps/mobile/src/features/settings/SettingsContext.tsx:1-201`
- Test: `apps/mobile/src/features/settings/SettingsContext.test.tsx:1-304`

**Interfaces:**
- Consumes: `subscribeToUserSettings`, `areSyncedSettingsEqual`, `serializeSyncedSettings` from `@brewlog/supabase`; `captureSyncError` from `../../lib/sentry`
- Produces: Live cross-device sync in mobile `SettingsProvider` preserving local `theme`, keyed on `user?.id`, persisting remote updates to `AsyncStorage`

- [ ] **Step 1: Extend mock and write failing tests in `apps/mobile/src/features/settings/SettingsContext.test.tsx`**

In `apps/mobile/src/features/settings/SettingsContext.test.tsx`:
- Extend the `../../lib/supabase` mock with `channel` and `removeChannel` (capturing `postgres_changes` `INSERT`/`UPDATE` handlers and `subscribe` status callback).
- Add tests mirroring Task 3 for mobile + `AsyncStorage`:
  1. Subscribes to `user_settings:${user.id}` for `INSERT`/`UPDATE` when signed in and cleans up via `removeChannel` on sign-out / unmount.
  2. Applies remote `UPDATE` and `INSERT` payloads to `result.current.settings` and `AsyncStorage` (`SETTINGS_STORAGE_KEY`) while preserving local `theme`.
  3. Suppresses local echoes for `updateSettings` (including rapid `imperial -> metric` intermediate echo) and `resetToDefaults`.
  4. Does not re-subscribe or re-fetch when `user` object reference changes with the same `user.id`.
  5. Reports `CHANNEL_ERROR` safely without corrupting settings state.

- [ ] **Step 2: Run targeted mobile test to verify failure**

Run: `npm --workspace=@brewlog/mobile test -- src/features/settings/SettingsContext.test.tsx`
Expected: FAIL because mobile `SettingsContext.tsx` does not subscribe to Realtime yet.

- [ ] **Step 3: Implement Realtime sync & echo guard in `apps/mobile/src/features/settings/SettingsContext.tsx`**

Mirror Task 3 in `apps/mobile/src/features/settings/SettingsContext.tsx`:
- Import `subscribeToUserSettings`, `areSyncedSettingsEqual`, `serializeSyncedSettings` from `@brewlog/supabase`.
- Extract `const userId = user?.id ?? null;`, key `initSettings` and the new Realtime subscription `useEffect` on `[userId]`, and keep `settingsRef.current = merged` synchronized on remote hydration.
- Track `pendingEchoesRef` (`ECHO_SUPPRESSION_TTL_MS = 5000`) in `updateSettings` and `resetToDefaults` when `supabase && userId` (removing the entry on upsert error/exception).
- In `handleRemoteSettings(remoteSettings)`: suppress pending echoes and equal synced states; otherwise merge `{ ...remoteSettings, theme: settingsRef.current.theme ?? 'system' }`, update `settingsRef.current` and `setSettings(merged)`, and persist via `void persistCachedSettings(merged)` (checking `isMounted` before state updates if needed, though unsubscribing on cleanup already prevents stale callbacks).
- On subscription error, log and call `captureSyncError('settings', 'fetch', err)`.

- [ ] **Step 4: Run mobile tests and typecheck to verify pass**

Run: `npm --workspace=@brewlog/mobile test -- src/features/settings/SettingsContext.test.tsx src/features/settings/screens/SettingsModalScreen.test.tsx && npm --workspace=@brewlog/mobile run typecheck`
Expected: PASS across both test suites and 0 TypeScript errors.

- [ ] **Step 5: Commit**

```bash
git add apps/mobile/src/features/settings/SettingsContext.tsx apps/mobile/src/features/settings/SettingsContext.test.tsx
git commit -m "feat(mobile): subscribe to user_settings realtime updates in SettingsContext"
```

---

### Task 5: Full Monorepo Verification & Documentation Protocol (`AGENTS.md`)

**Files:**
- Modify: `README.md` (Key Features: User Preferences & Instrument Calibration)
- Modify: `docs/ROADMAP.md` (Completed Milestones)
- Create: `docs/devlogs/YYYY-MM-DD-issue-44-settings-realtime-sync.md`

**Interfaces:**
- Consumes: Verified deliverables and observed outputs from Tasks 1-4

- [ ] **Step 1: Run full monorepo typecheck, unit tests, and build**

Run:
```bash
npm run typecheck && npm test && npm run build
```
Expected: 0 TypeScript errors across all workspaces, all Vitest suites passing, production build succeeds.

- [ ] **Step 2: Run Playwright E2E settings verification (if any settings E2E exists) and zero-emoji scan**

Check `apps/web/e2e` for existing settings/smoke E2E coverage and run `npm run test:e2e --workspace=@brewlog/web` (or targeted Playwright specs if full E2E requires live env; verify exact command and output). Verify zero emoji characters across all modified/created files.

- [ ] **Step 3: Update `README.md`, `docs/ROADMAP.md`, and create `docs/devlogs/YYYY-MM-DD-issue-44-settings-realtime-sync.md`**

Per `AGENTS.md`:
- Update `README.md` Key Features (`User Preferences & Instrument Calibration`) to note live Supabase Realtime cross-device preference sync.
- Add a Completed Milestones entry in `docs/ROADMAP.md` referencing Issue #44 and the new devlog.
- Create `docs/devlogs/YYYY-MM-DD-issue-44-settings-realtime-sync.md` with executive summary, architecture/deliverables (`006_enable_user_settings_realtime.sql`, `@brewlog/supabase` `subscribeToUserSettings`, web/mobile `SettingsContext` echo suppression & `theme` preservation), security/privacy safeguards (RLS + `user_id` channel filter + local-only `theme`), and exact observed verification results from Step 1 & Step 2.

- [ ] **Step 4: Commit documentation updates and verify clean working tree**

```bash
git add README.md docs/ROADMAP.md docs/devlogs/
git commit -m "docs(settings): document realtime preference sync for issue #44"
git status
```
Expected: Clean working tree with all tasks committed.
