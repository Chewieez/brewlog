# Issue #110: Harden Supabase RLS Policies and Trigger `search_path`

**Date:** 2027-01-01
**Issue:** [Chewieez/brewlog#110](https://github.com/Chewieez/brewlog/issues/110)
**Scope:** `@brewlog/supabase` SQL migration (`007_harden_rls_and_functions.sql`) and documentation

## Executive Summary & Problem Statement

A read-only Supabase security audit of `brewlog` surfaced three findings across the PostgreSQL schema migrations (`001_initial_schema.sql` through `006_enable_user_settings_realtime.sql`):

1. **Medium — `public.recipes` preset privilege gap**: The previous `FOR ALL` policy on `public.recipes` allowed authenticated users to insert, update, or delete rows with `is_preset = TRUE` under their own `user_id`, exposing arbitrary user recipes (and their `public.recipe_stages`) to other users as global presets.
2. **Low — Mutable `search_path` on trigger functions**: `public.handle_new_user()` (`SECURITY DEFINER`) and `public.set_user_settings_updated_at()` did not pin `SET search_path = ''`, triggering Supabase Security Advisor lint `0011_function_search_path_mutable`.
3. **Advisor hygiene**: User-owned RLS policies lacked explicit `TO authenticated` scoping, explicit `WITH CHECK` clauses on several update/`FOR ALL` policies, and `(SELECT auth.uid())` initplan wrapping (`0003_auth_rls_initplan`). Additionally, during review of the draft migration, `public.recipe_stages` still paired a `FOR SELECT` policy (applying to `PUBLIC`) with a `FOR ALL TO authenticated` policy, which would have triggered `0006_multiple_permissive_policies` for `authenticated` on `SELECT`.

## Deliverables

- **`packages/supabase/migrations/007_harden_rls_and_functions.sql`**:
  - **Trigger functions**: Redefines `public.handle_new_user()` and `public.set_user_settings_updated_at()` via `CREATE OR REPLACE FUNCTION` with `SET search_path = ''`, qualifying `public.profiles`, `pg_catalog.split_part(...)`, and `pg_catalog.now()`. Revokes `EXECUTE` on `public.handle_new_user()` from `PUBLIC`, `anon`, and `authenticated` to resolve Supabase Security Advisor lints `0028` and `0029`. Existing trigger bindings (`on_auth_user_created` and `tr_user_settings_updated_at`) are preserved.
  - **`public.profiles` & `public.user_settings`**: Scopes `SELECT`, `UPDATE` (with explicit `USING` and `WITH CHECK`), and `INSERT` (with `WITH CHECK`) policies `TO authenticated` using `(SELECT auth.uid())`. No `DELETE` policies are added (matching `001` and `005`; `ON DELETE CASCADE` handles account deletion).
  - **`public.equipment`, `public.beans`, `public.tasting_logs`**: Scopes `FOR ALL TO authenticated` policies with both `USING` and `WITH CHECK` enforcing `(SELECT auth.uid()) = user_id`.
  - **`public.recipes`**: Keeps `FOR SELECT` without a `TO` restriction so global presets (`is_preset = TRUE`) remain readable without requiring `authenticated` (`anon` resolves `auth.uid()` to `NULL`). Splits writes into `FOR INSERT`, `FOR UPDATE`, and `FOR DELETE` policies `TO authenticated`, each requiring `(SELECT auth.uid()) = user_id AND is_preset = FALSE` (both `USING` and `WITH CHECK` on `UPDATE`).
  - **`public.recipe_stages`**: Keeps `FOR SELECT` readable for presets and own recipes without requiring `authenticated`, and splits write access from the draft's `FOR ALL` policy into separate `FOR INSERT`, `FOR UPDATE`, and `FOR DELETE` policies `TO authenticated`. Each checks the parent recipe satisfies `r.user_id = (SELECT auth.uid()) AND r.is_preset = FALSE` (both `USING` and `WITH CHECK` on `UPDATE`), eliminating overlapping permissive `SELECT` policies (`0006_multiple_permissive_policies`).

## Security & Client Compatibility Analysis

- **Users cannot create or promote presets**: `public.recipes.is_preset` is `BOOLEAN NOT NULL DEFAULT FALSE` (`001_initial_schema.sql`), so `NULL` cannot bypass `is_preset = FALSE`. Authenticated users cannot insert `is_preset = TRUE`, cannot flip an existing custom recipe to `TRUE`, cannot update/delete presets, and cannot add/edit/delete/reparent `recipe_stages` onto presets or other users' recipes. Only roles that bypass RLS (migrations, SQL Editor, `service_role`) can manage presets.
- **No client assumptions broken**:
  - All writes to `beans`, `equipment`, `recipes`, `recipe_stages`, `tasting_logs`, and `user_settings` across `apps/web` and `apps/mobile` are already gated on an authenticated `user` / `userId`.
  - `packages/supabase/src/mappers/recipeMappers.ts` maps `is_preset: recipe.isPreset ?? false`.
  - Web `RecipeBuilderModal.tsx` preserves `initialRecipe.isPreset` only when editing custom recipes (edit buttons are gated on `!recipe.isPreset && !recipe.id.startsWith('preset-')`).
  - `user_settings` upserts and Supabase Realtime `postgres_changes` subscriptions (`006_enable_user_settings_realtime.sql`) run under `authenticated` and continue to match the `SELECT`, `INSERT`, and `UPDATE` policies.
- **Pre-existing note (unchanged in this SQL-only migration)**: Both web and mobile `RecipeContext` implementations query `.from('recipes').select('*, recipe_stages(*)')` without filtering `is_preset = false`, relying on UI `isCustom` guards. Mobile `RecipeContext.tsx` passes `newRecipe` rather than `fallback` into `mapRecipeDomainToInsert` (defaults to `false` via mapper and enforced by RLS).

## Verification & Rollout Evidence

- **Static review completed**:
  - Audited all migrations (`001`–`007`) confirming no other tables or functions exist.
  - Verified all `recipe_stages` and `recipes` policies are idempotent (`DROP POLICY IF EXISTS` for both legacy and new split policy names) with no overlapping permissive `SELECT` policies.
  - Verified `git diff` across SQL and documentation files.
- **Automated verification (post `npm ci` in worktree)**:
  - `npm run typecheck`: passed across all 5 workspaces (`@brewlog/core`, `@brewlog/supabase`, `@brewlog/ui`, `@brewlog/mobile`, `@brewlog/web`).
  - `npm test`:
    - `@brewlog/core`: 9/9 test files, 109/109 tests passed.
    - `@brewlog/supabase`: 5/5 test files, 41/41 tests passed.
    - `@brewlog/ui`: 14/14 test files, 81/81 tests passed.
    - `@brewlog/mobile`: 64/64 test files, 585/585 tests passed.
    - `@brewlog/web`: 31/32 files (335/336 tests) passed on initial parallel run (`ReviewsView.test.tsx:160` timed out at 5000ms under CPU contention); re-running `src/features/reviews/ReviewsView.test.tsx` isolated passed 28/28 tests (`12.22s`).
  - `npm run test:e2e`: 19/19 Playwright tests passed (`35.3s`).
  - SQL syntax/execution against a live PostgreSQL instance could not be run locally (`psql`, `supabase`, and `docker` are not installed in this environment).
- **Live Supabase rollout & Advisor results (2027-01-01)**:
  1. Pre-check query returned 0 rows.
  2. Initial `007_harden_rls_and_functions.sql` executed successfully in Supabase SQL Editor.
  3. **Performance Advisor**: 0 errors, 0 warnings (11 info suggestions only) — confirming `(SELECT auth.uid())` initplan caching and split `recipe_stages` write policies resolved `auth_rls_initplan` and `multiple_permissive_policies`.
  4. **Security Advisor**: 0 errors; `function_search_path_mutable` warnings cleared. Remaining warnings:
     - `0028`/`0029` on `public.handle_new_user()` — addressed by adding `REVOKE EXECUTE ON FUNCTION public.handle_new_user() FROM PUBLIC, anon, authenticated;` to `007` (run this statement manually in Supabase SQL Editor to clear on the already-migrated project).
     - `0028`/`0029` on `public.rls_auto_enable()` — project-level function not defined in this repo; inspect via `pg_get_functiondef` and revoke `EXECUTE` if it is an event trigger.
     - `auth_leaked_password_protection` — dashboard Auth setting (depends on Supabase plan).
  5. **Still pending**: verify Netlify `VITE_SUPABASE_ANON_KEY` is the publishable/anon key and review Supabase Auth Redirect URLs and sign-up settings.
