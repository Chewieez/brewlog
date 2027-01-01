-- Migration 007: Harden RLS policies and pin function search_path
--
-- Fixes:
--   1. Prevents authenticated users from inserting/updating/deleting rows in
--      public.recipes with is_preset = TRUE (or modifying stages of presets).
--   2. Pins SET search_path = '' on trigger functions to eliminate mutable
--      search_path warnings in Supabase Security Advisor, and revokes EXECUTE
--      from PUBLIC/anon/authenticated on SECURITY DEFINER handle_new_user().
--   3. Scopes user-owned RLS policies to `TO authenticated` and wraps
--      auth.uid() in `(SELECT auth.uid())` so it is evaluated once per query.
--
-- Before applying to production, verify no user-owned rows are flagged as presets:
--   SELECT id, user_id, name FROM public.recipes
--   WHERE is_preset = TRUE AND user_id IS NOT NULL;

BEGIN;

-- 1. Pin search_path on trigger functions
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
  INSERT INTO public.profiles (id, display_name)
  VALUES (
    NEW.id,
    COALESCE(
      NEW.raw_user_meta_data->>'display_name',
      pg_catalog.split_part(NEW.email, '@', 1)
    )
  );
  RETURN NEW;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.handle_new_user() FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.set_user_settings_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
  NEW.updated_at = pg_catalog.now();
  RETURN NEW;
END;
$$;

-- 2. Profiles policies
DROP POLICY IF EXISTS "Users can view own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can update own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can insert own profile" ON public.profiles;

CREATE POLICY "Users can view own profile" ON public.profiles
  FOR SELECT TO authenticated
  USING ((SELECT auth.uid()) = id);

CREATE POLICY "Users can update own profile" ON public.profiles
  FOR UPDATE TO authenticated
  USING ((SELECT auth.uid()) = id)
  WITH CHECK ((SELECT auth.uid()) = id);

CREATE POLICY "Users can insert own profile" ON public.profiles
  FOR INSERT TO authenticated
  WITH CHECK ((SELECT auth.uid()) = id);

-- 3. Equipment policies
DROP POLICY IF EXISTS "Users can manage own equipment" ON public.equipment;

CREATE POLICY "Users can manage own equipment" ON public.equipment
  FOR ALL TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);

-- 4. Beans policies
DROP POLICY IF EXISTS "Users can manage own beans" ON public.beans;

CREATE POLICY "Users can manage own beans" ON public.beans
  FOR ALL TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);

-- 5. Recipes policies (prevent users from creating or altering presets)
DROP POLICY IF EXISTS "Users can read presets and own recipes" ON public.recipes;
DROP POLICY IF EXISTS "Users can manage own recipes" ON public.recipes;
DROP POLICY IF EXISTS "Users can insert own recipes" ON public.recipes;
DROP POLICY IF EXISTS "Users can update own recipes" ON public.recipes;
DROP POLICY IF EXISTS "Users can delete own recipes" ON public.recipes;

CREATE POLICY "Users can read presets and own recipes" ON public.recipes
  FOR SELECT
  USING (is_preset = TRUE OR (SELECT auth.uid()) = user_id);

CREATE POLICY "Users can insert own recipes" ON public.recipes
  FOR INSERT TO authenticated
  WITH CHECK ((SELECT auth.uid()) = user_id AND is_preset = FALSE);

CREATE POLICY "Users can update own recipes" ON public.recipes
  FOR UPDATE TO authenticated
  USING ((SELECT auth.uid()) = user_id AND is_preset = FALSE)
  WITH CHECK ((SELECT auth.uid()) = user_id AND is_preset = FALSE);

CREATE POLICY "Users can delete own recipes" ON public.recipes
  FOR DELETE TO authenticated
  USING ((SELECT auth.uid()) = user_id AND is_preset = FALSE);

-- 6. Recipe stages policies
DROP POLICY IF EXISTS "Users can read recipe stages" ON public.recipe_stages;
DROP POLICY IF EXISTS "Users can manage stages for own recipes" ON public.recipe_stages;
DROP POLICY IF EXISTS "Users can insert stages for own recipes" ON public.recipe_stages;
DROP POLICY IF EXISTS "Users can update stages for own recipes" ON public.recipe_stages;
DROP POLICY IF EXISTS "Users can delete stages for own recipes" ON public.recipe_stages;

CREATE POLICY "Users can read recipe stages" ON public.recipe_stages
  FOR SELECT
  USING (
    EXISTS (
      SELECT 1
      FROM public.recipes r
      WHERE r.id = recipe_stages.recipe_id
        AND (r.is_preset = TRUE OR r.user_id = (SELECT auth.uid()))
    )
  );

CREATE POLICY "Users can insert stages for own recipes" ON public.recipe_stages
  FOR INSERT TO authenticated
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.recipes r
      WHERE r.id = recipe_stages.recipe_id
        AND r.user_id = (SELECT auth.uid())
        AND r.is_preset = FALSE
    )
  );

CREATE POLICY "Users can update stages for own recipes" ON public.recipe_stages
  FOR UPDATE TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.recipes r
      WHERE r.id = recipe_stages.recipe_id
        AND r.user_id = (SELECT auth.uid())
        AND r.is_preset = FALSE
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.recipes r
      WHERE r.id = recipe_stages.recipe_id
        AND r.user_id = (SELECT auth.uid())
        AND r.is_preset = FALSE
    )
  );

CREATE POLICY "Users can delete stages for own recipes" ON public.recipe_stages
  FOR DELETE TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.recipes r
      WHERE r.id = recipe_stages.recipe_id
        AND r.user_id = (SELECT auth.uid())
        AND r.is_preset = FALSE
    )
  );

-- 7. Tasting logs policies
DROP POLICY IF EXISTS "Users can manage own tasting logs" ON public.tasting_logs;

CREATE POLICY "Users can manage own tasting logs" ON public.tasting_logs
  FOR ALL TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);

-- 8. User settings policies
DROP POLICY IF EXISTS "Users can view own settings" ON public.user_settings;
DROP POLICY IF EXISTS "Users can update own settings" ON public.user_settings;
DROP POLICY IF EXISTS "Users can insert own settings" ON public.user_settings;

CREATE POLICY "Users can view own settings" ON public.user_settings
  FOR SELECT TO authenticated
  USING ((SELECT auth.uid()) = user_id);

CREATE POLICY "Users can update own settings" ON public.user_settings
  FOR UPDATE TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);

CREATE POLICY "Users can insert own settings" ON public.user_settings
  FOR INSERT TO authenticated
  WITH CHECK ((SELECT auth.uid()) = user_id);

COMMIT;
