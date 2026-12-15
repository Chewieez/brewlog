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
import { BrewRecipe, BrewStage, DEFAULT_PRESET_RECIPES, rescaleRecipeDose } from '@brewlog/core';
import {
  mapRecipeRowToDomain,
  mapRecipeDomainToInsert,
  mapRecipeStageDomainToInsert,
} from '@brewlog/supabase';
import { supabase } from '../../lib/supabase';
import { useAuth } from '../auth/AuthContext';
import { captureSyncError } from '../../lib/sentry';
import { useWatchLibrarySync } from './useWatchLibrarySync';

const STORAGE_KEY = '@brewlog/custom_recipes';
/**
 * Storage schema note: Mobile persists { recipeId, dose } in AsyncStorage because
 * the mobile timer relies on RecipeContext's activeTimerDose to sync dial adjustments
 * across tab navigations (Catalog -> Timer -> Bean Stash).
 * Web currently persists { recipeId } in localStorage because custom dose adjustments
 * are held locally within TimerView state rather than in RootLayout context.
 */
export const ACTIVE_RECIPE_STORAGE_KEY = '@brewlog/mobile:last_active_recipe';

export interface SavedActiveRecipe {
  recipeId: string;
  dose?: number;
}

async function loadSavedActiveRecipe(): Promise<SavedActiveRecipe | null> {
  try {
    const raw = await AsyncStorage.getItem(ACTIVE_RECIPE_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed.recipeId === 'string') {
        const dose =
          typeof parsed.dose === 'number' && Number.isFinite(parsed.dose) && parsed.dose > 0
            ? parsed.dose
            : undefined;
        return { recipeId: parsed.recipeId, dose };
      }
    }
  } catch (err) {
    console.error('Failed to read last active recipe from AsyncStorage:', err);
  }
  return null;
}

async function persistSavedActiveRecipe(recipeId: string, dose?: number): Promise<void> {
  try {
    await AsyncStorage.setItem(
      ACTIVE_RECIPE_STORAGE_KEY,
      JSON.stringify({ recipeId, dose })
    );
  } catch (err) {
    console.error('Failed to write last active recipe to AsyncStorage:', err);
  }
}

function generateLocalId(prefix?: string): string {
  const uuid =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
  return prefix ? `${prefix}${uuid}` : uuid;
}

export interface RecipeContextValue {
  recipes: BrewRecipe[];
  customRecipes: BrewRecipe[];
  presets: BrewRecipe[];
  loading: boolean;
  activeTimerRecipe: BrewRecipe;
  activeTimerDose: number;
  isBrewActive?: boolean;
  setIsBrewActive?: (active: boolean) => void;
  timerResetTrigger?: number;
  addRecipe: (recipe: Omit<BrewRecipe, 'id' | 'createdAt'>) => Promise<BrewRecipe>;
  updateRecipe: (id: string, updates: Partial<BrewRecipe>) => Promise<BrewRecipe>;
  deleteRecipe: (id: string) => Promise<void>;
  setActiveTimerRecipe: (
    recipe: BrewRecipe,
    dose?: number,
    options?: { skipReset?: boolean }
  ) => void;
  refreshRecipes: () => Promise<void>;
}

export const RecipeContext = createContext<RecipeContextValue | null>(null);

async function loadCachedRecipes(): Promise<BrewRecipe[]> {
  try {
    const raw = await AsyncStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) {
        return parsed;
      }
    }
  } catch (err) {
    console.error('Failed to read cached recipes from AsyncStorage:', err);
  }
  return [];
}

async function persistCachedRecipes(items: BrewRecipe[]): Promise<void> {
  try {
    await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(items));
  } catch (err) {
    console.error('Failed to write cached recipes to AsyncStorage:', err);
  }
}

export const RecipeProvider: React.FC<{ children: ReactNode }> = ({ children }) => {
  const { user } = useAuth();
  const [customRecipes, setCustomRecipes] = useState<BrewRecipe[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [activeTimerRecipe, setActiveTimerRecipeState] = useState<BrewRecipe>(
    DEFAULT_PRESET_RECIPES[0]
  );
  const [activeTimerDose, setActiveTimerDose] = useState<number>(
    DEFAULT_PRESET_RECIPES[0].coffeeDoseGrams
  );
  const [isBrewActive, setIsBrewActive] = useState<boolean>(false);
  const [timerResetTrigger, setTimerResetTrigger] = useState<number>(0);

  const pendingSavedRecipeRef = useRef<SavedActiveRecipe | null>(null);
  const activeRecipeSetByUserRef = useRef<boolean>(false);

  const applySavedActiveRecipe = useCallback(
    (availableRecipes: BrewRecipe[], saved: SavedActiveRecipe): boolean => {
      const match = availableRecipes.find((r) => r.id === saved.recipeId);
      if (match) {
        const dose =
          typeof saved.dose === 'number' && Number.isFinite(saved.dose) && saved.dose > 0
            ? saved.dose
            : match.coffeeDoseGrams;
        const scaled = rescaleRecipeDose(match, dose);
        setActiveTimerRecipeState(scaled);
        setActiveTimerDose(dose);
        return true;
      }
      return false;
    },
    []
  );

  const fetchRecipes = useCallback(async () => {
    setLoading(true);
    try {
      const [local, savedActive] = await Promise.all([
        loadCachedRecipes(),
        loadSavedActiveRecipe(),
      ]);
      setCustomRecipes(local);

      if (savedActive && !activeRecipeSetByUserRef.current) {
        pendingSavedRecipeRef.current = savedActive;
        const allKnown = [...local, ...DEFAULT_PRESET_RECIPES];
        if (applySavedActiveRecipe(allKnown, savedActive)) {
          pendingSavedRecipeRef.current = null;
        }
      }

      if (!supabase || !user) {
        if (pendingSavedRecipeRef.current && !activeRecipeSetByUserRef.current) {
          const fallback = DEFAULT_PRESET_RECIPES[0];
          setActiveTimerRecipeState(fallback);
          setActiveTimerDose(fallback.coffeeDoseGrams);
          await persistSavedActiveRecipe(fallback.id, fallback.coffeeDoseGrams);
          pendingSavedRecipeRef.current = null;
        }
        return;
      }

      // Auto-sync unsynced local recipes
      const unsynced = local.filter((r) => r.id.startsWith('local-rec-'));
      const syncedIds = new Set<string>();

      if (unsynced.length > 0) {
        for (const item of unsynced) {
          try {
            const payload = mapRecipeDomainToInsert(item, user.id);
            const { data: recData, error: recErr } = await supabase
              .from('recipes')
              .insert(payload)
              .select()
              .single();

            if (!recErr && recData) {
              let stagesSuccess = true;
              if (item.stages && item.stages.length > 0) {
                const stagePayloads = item.stages.map((stage, idx) =>
                  mapRecipeStageDomainToInsert(stage, recData.id, idx)
                );
                const { error: stageErr } = await supabase.from('recipe_stages').insert(stagePayloads);
                if (stageErr) {
                  stagesSuccess = false;
                  console.error('Failed to sync offline recipe stages:', item.name, stageErr);
                  captureSyncError('recipes', 'insert', stageErr, item.id);
                }
              }

              if (stagesSuccess) {
                syncedIds.add(item.id);
              }
            } else if (recErr) {
              console.error('Failed to sync offline recipe:', item.name, recErr);
              captureSyncError('recipes', 'insert', recErr, item.id);
            }
          } catch (syncErr) {
            console.error('Failed to sync offline recipe:', item.name, syncErr);
            captureSyncError('recipes', 'insert', syncErr, item.id);
          }
        }
      }

      // Fetch cloud recipes
      const { data, error } = await supabase
        .from('recipes')
        .select('*, recipe_stages(*)')
        .order('created_at', { ascending: false });

      if (error) {
        console.error('fetchRecipes error:', error);
        captureSyncError('recipes', 'fetch', error);
      } else if (data) {
        const mapped: BrewRecipe[] = data.map((row: any) => {
          const domainRecipe = mapRecipeRowToDomain(row, row.recipe_stages || []);
          if (!domainRecipe.stages || domainRecipe.stages.length === 0) {
            const localMatch = local.find((l) => l.id === domainRecipe.id);
            if (localMatch && localMatch.stages && localMatch.stages.length > 0) {
              domainRecipe.stages = localMatch.stages;
            }
          }
          return domainRecipe;
        });
        const remainingUnsynced = local.filter(
          (r) => r.id.startsWith('local-rec-') && !syncedIds.has(r.id)
        );
        const merged = [...remainingUnsynced, ...mapped];
        setCustomRecipes(merged);
        await persistCachedRecipes(merged);

        if (pendingSavedRecipeRef.current && !activeRecipeSetByUserRef.current) {
          const allKnown = [...merged, ...DEFAULT_PRESET_RECIPES];
          if (!applySavedActiveRecipe(allKnown, pendingSavedRecipeRef.current)) {
            const fallback = DEFAULT_PRESET_RECIPES[0];
            setActiveTimerRecipeState(fallback);
            setActiveTimerDose(fallback.coffeeDoseGrams);
            await persistSavedActiveRecipe(fallback.id, fallback.coffeeDoseGrams);
          }
          pendingSavedRecipeRef.current = null;
        }
      }
    } catch (err) {
      console.error('fetchRecipes error:', err);
      captureSyncError('recipes', 'fetch', err);
    } finally {
      setLoading(false);
    }
  }, [user, applySavedActiveRecipe]);

  useEffect(() => {
    fetchRecipes();
  }, [fetchRecipes]);

  const addRecipe = useCallback(
    async (newRecipe: Omit<BrewRecipe, 'id' | 'createdAt'>): Promise<BrewRecipe> => {
      const localId = generateLocalId('local-rec-');
      const stagesWithIds: BrewStage[] = (newRecipe.stages || []).map((stage) => ({
        ...stage,
        id: stage.id || generateLocalId(),
      }));

      const fallback: BrewRecipe = {
        ...newRecipe,
        id: localId,
        stages: stagesWithIds,
        isPreset: false,
        createdAt: new Date().toISOString(),
      };

      if (!supabase || !user) {
        const nextRecipes = [fallback, ...customRecipes];
        setCustomRecipes(nextRecipes);
        await persistCachedRecipes(nextRecipes);
        return fallback;
      }

      try {
        const payload = mapRecipeDomainToInsert(newRecipe, user.id);
        const { data: recData, error: recError } = await supabase
          .from('recipes')
          .insert(payload)
          .select()
          .single();

        if (recError || !recData) {
          console.error('addRecipe error:', recError);
          captureSyncError('recipes', 'insert', recError, fallback.id);
          const nextRecipes = [fallback, ...customRecipes];
          setCustomRecipes(nextRecipes);
          await persistCachedRecipes(nextRecipes);
          return fallback;
        }

        let createdStages: any[] = [];
        if (stagesWithIds.length > 0) {
          const stageInserts = stagesWithIds.map((st, idx) =>
            mapRecipeStageDomainToInsert(st, recData.id, idx)
          );
          const { data: stageData, error: stageError } = await supabase
            .from('recipe_stages')
            .insert(stageInserts)
            .select();
          if (stageError || !stageData || stageData.length === 0) {
            if (stageError) {
              console.error('addRecipe stages error:', stageError);
              captureSyncError('recipes', 'insert', stageError, fallback.id);
            }
            try {
              await supabase.from('recipes').delete().eq('id', recData.id);
            } catch (cleanupErr) {
              console.error('Failed to clean up orphaned recipe row:', cleanupErr);
            }
            const nextRecipes = [fallback, ...customRecipes];
            setCustomRecipes(nextRecipes);
            await persistCachedRecipes(nextRecipes);
            return fallback;
          }
          createdStages = stageData;
        }

        const created = mapRecipeRowToDomain(recData, createdStages);
        const nextRecipes = [created, ...customRecipes.filter((r) => r.id !== localId)];
        setCustomRecipes(nextRecipes);
        await persistCachedRecipes(nextRecipes);
        return created;
      } catch (err) {
        console.error('addRecipe exception:', err);
        captureSyncError('recipes', 'insert', err, fallback.id);
        const nextRecipes = [fallback, ...customRecipes];
        setCustomRecipes(nextRecipes);
        await persistCachedRecipes(nextRecipes);
        return fallback;
      }
    },
    [user, customRecipes]
  );

  const updateRecipe = useCallback(
    async (id: string, updates: Partial<BrewRecipe>): Promise<BrewRecipe> => {
      if (id.startsWith('preset-') || DEFAULT_PRESET_RECIPES.some((p) => p.id === id)) {
        console.warn('Cannot edit built-in preset recipe:', id);
        throw new Error(`Cannot edit built-in preset recipe: ${id}`);
      }

      const existing = customRecipes.find((r) => r.id === id);
      if (!existing) {
        console.warn('Cannot find recipe to update:', id);
        throw new Error(`Recipe with id ${id} not found`);
      }

      const updatedTarget: BrewRecipe = { ...existing, ...updates };
      const nextRecipes = customRecipes.map((item) => (item.id === id ? updatedTarget : item));
      setCustomRecipes(nextRecipes);
      await persistCachedRecipes(nextRecipes);

      if (supabase && user && !id.startsWith('local-rec-')) {
        try {
          const payload = mapRecipeDomainToInsert(updatedTarget, user.id);
          const { error: updErr } = await supabase.from('recipes').update(payload).eq('id', id);
          if (updErr) {
            console.error('updateRecipe supabase error:', updErr);
            captureSyncError('recipes', 'update', updErr, id);
          }

          if (updates.stages) {
            await supabase.from('recipe_stages').delete().eq('recipe_id', id);
            const stageInserts = updates.stages.map((st, idx) =>
              mapRecipeStageDomainToInsert(st, id, idx)
            );
            const { error: stageErr } = await supabase.from('recipe_stages').insert(stageInserts);
            if (stageErr) {
              console.error('updateRecipe stages error:', stageErr);
              captureSyncError('recipes', 'update', stageErr, id);
            }
          }
        } catch (err) {
          console.error('updateRecipe exception:', err);
          captureSyncError('recipes', 'update', err, id);
        }
      }

      if (activeTimerRecipe.id === id) {
        const rescaled = rescaleRecipeDose(updatedTarget, activeTimerDose);
        setActiveTimerRecipeState(rescaled);
      }

      return updatedTarget;
    },
    [user, customRecipes, activeTimerRecipe.id, activeTimerDose]
  );

  const deleteRecipe = useCallback(
    async (id: string): Promise<void> => {
      if (id.startsWith('preset-') || DEFAULT_PRESET_RECIPES.some((p) => p.id === id)) {
        console.warn('Cannot delete built-in preset recipe:', id);
        return;
      }

      const nextRecipes = customRecipes.filter((r) => r.id !== id);
      setCustomRecipes(nextRecipes);
      await persistCachedRecipes(nextRecipes);

      if (pendingSavedRecipeRef.current?.recipeId === id) {
        pendingSavedRecipeRef.current = null;
      }

      if (activeTimerRecipe.id === id) {
        pendingSavedRecipeRef.current = null;
        const fallback = DEFAULT_PRESET_RECIPES[0];
        setActiveTimerRecipeState(fallback);
        setActiveTimerDose(fallback.coffeeDoseGrams);
        setTimerResetTrigger((prev) => prev + 1);
        persistSavedActiveRecipe(fallback.id, fallback.coffeeDoseGrams);
      }

      if (supabase && user && !id.startsWith('local-rec-')) {
        try {
          const { error: delErr } = await supabase.from('recipes').delete().eq('id', id);
          if (delErr) {
            console.error('deleteRecipe error:', delErr);
            captureSyncError('recipes', 'delete', delErr, id);
          }
        } catch (err) {
          console.error('deleteRecipe exception:', err);
          captureSyncError('recipes', 'delete', err, id);
        }
      }
    },
    [user, customRecipes, activeTimerRecipe.id]
  );

  const setActiveTimerRecipe = useCallback(
    (recipe: BrewRecipe, dose?: number, options?: { skipReset?: boolean }) => {
      activeRecipeSetByUserRef.current = true;
      pendingSavedRecipeRef.current = null;
      setActiveTimerRecipeState(recipe);
      const targetDose = dose !== undefined && dose > 0 ? dose : recipe.coffeeDoseGrams;
      setActiveTimerDose(targetDose);
      if (!options?.skipReset) {
        setTimerResetTrigger((prev) => prev + 1);
      }
      persistSavedActiveRecipe(recipe.id, targetDose);
    },
    []
  );

  const recipes = useMemo(
    () => [...customRecipes, ...DEFAULT_PRESET_RECIPES],
    [customRecipes]
  );

  useWatchLibrarySync(recipes, loading);

  const value = useMemo<RecipeContextValue>(
    () => ({
      recipes,
      customRecipes,
      presets: DEFAULT_PRESET_RECIPES,
      loading,
      activeTimerRecipe,
      activeTimerDose,
      isBrewActive,
      setIsBrewActive,
      timerResetTrigger,
      addRecipe,
      updateRecipe,
      deleteRecipe,
      setActiveTimerRecipe,
      refreshRecipes: fetchRecipes,
    }),
    [
      recipes,
      customRecipes,
      loading,
      activeTimerRecipe,
      activeTimerDose,
      isBrewActive,
      timerResetTrigger,
      addRecipe,
      updateRecipe,
      deleteRecipe,
      setActiveTimerRecipe,
      fetchRecipes,
    ]
  );

  return <RecipeContext.Provider value={value}>{children}</RecipeContext.Provider>;
};

export const useRecipes = (): RecipeContextValue => {
  const context = useContext(RecipeContext);
  if (!context) {
    throw new Error('useRecipes must be used within a RecipeProvider');
  }
  return context;
};

export const useOptionalRecipes = (): RecipeContextValue | null => {
  return useContext(RecipeContext);
};
