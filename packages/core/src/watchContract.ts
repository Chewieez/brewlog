import type {
  BrewMethodType,
  BrewRecipe,
  BrewSplit,
  BrewStage,
  TemperatureUnit,
  WeightUnit,
} from './types';

export const WATCH_CONTRACT_VERSION = 1 as const;

export type WatchBrewMode = 'recipe' | 'free_brew';

export type WatchCommandOrigin = 'phone' | 'watch';

export type WatchTimerAction =
  | 'start'
  | 'pause'
  | 'reset'
  | 'finish'
  | 'sync_state'
  | 'record_split';

export interface WatchRecipePayload {
  id: string;
  name: string;
  brewMethod: BrewMethodType;
  coffeeDoseGrams: number;
  waterAmountGrams: number;
  ratio: number;
  grindSize: string;
  waterTempCelsius: number;
  totalTimeSeconds: number;
  isPreset?: boolean;
  isFavorite?: boolean;
  stages: BrewStage[];
}

export interface WatchRecipeLibraryPayload {
  schemaVersion: typeof WATCH_CONTRACT_VERSION;
  updatedAtEpochMs: number;
  recipes: WatchRecipePayload[];
  weightUnit: WeightUnit;
  temperatureUnit: TemperatureUnit;
}

export type WatchSplitPayload = BrewSplit;

export interface WatchSessionState {
  schemaVersion: typeof WATCH_CONTRACT_VERSION;
  sessionId: string;
  origin: WatchCommandOrigin;
  updatedAtEpochMs: number;
  mode: WatchBrewMode;
  isRunning: boolean;
  isFinished: boolean;
  elapsedMs: number;
  recipe: WatchRecipePayload;
  splits: WatchSplitPayload[];
  weightUnit: WeightUnit;
  temperatureUnit: TemperatureUnit;
}

export interface WatchCommandPayload {
  schemaVersion: typeof WATCH_CONTRACT_VERSION;
  action: WatchTimerAction;
  session: WatchSessionState;
}

const VALID_ACTIONS: ReadonlySet<string> = new Set<WatchTimerAction>([
  'start',
  'pause',
  'reset',
  'finish',
  'sync_state',
  'record_split',
]);

const VALID_ORIGINS: ReadonlySet<string> = new Set<WatchCommandOrigin>(['phone', 'watch']);
const VALID_MODES: ReadonlySet<string> = new Set<WatchBrewMode>(['recipe', 'free_brew']);
const VALID_WEIGHT_UNITS: ReadonlySet<string> = new Set<WeightUnit>(['metric', 'imperial']);
const VALID_TEMP_UNITS: ReadonlySet<string> = new Set<TemperatureUnit>(['celsius', 'fahrenheit']);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isValidWatchStage(value: unknown): value is BrewStage {
  if (!isRecord(value)) return false;
  return (
    typeof value.id === 'string' &&
    value.id.length > 0 &&
    typeof value.name === 'string' &&
    typeof value.startSecond === 'number' &&
    Number.isFinite(value.startSecond) &&
    typeof value.durationSeconds === 'number' &&
    Number.isFinite(value.durationSeconds) &&
    typeof value.targetWaterWeightGrams === 'number' &&
    Number.isFinite(value.targetWaterWeightGrams) &&
    typeof value.instruction === 'string' &&
    typeof value.stageType === 'string'
  );
}

function isValidWatchSplit(value: unknown): value is WatchSplitPayload {
  if (!isRecord(value)) return false;
  const tagValid = value.tag === undefined || value.tag === null || typeof value.tag === 'string';
  const weightValid =
    value.waterWeightGrams === undefined ||
    value.waterWeightGrams === null ||
    (typeof value.waterWeightGrams === 'number' && Number.isFinite(value.waterWeightGrams));

  return (
    typeof value.id === 'string' &&
    value.id.length > 0 &&
    typeof value.second === 'number' &&
    Number.isFinite(value.second) &&
    typeof value.intervalSeconds === 'number' &&
    Number.isFinite(value.intervalSeconds) &&
    typeof value.label === 'string' &&
    tagValid &&
    weightValid
  );
}

function isValidWatchRecipe(value: unknown): value is WatchRecipePayload {
  if (!isRecord(value)) return false;
  return (
    typeof value.id === 'string' &&
    value.id.length > 0 &&
    typeof value.name === 'string' &&
    typeof value.brewMethod === 'string' &&
    typeof value.coffeeDoseGrams === 'number' &&
    Number.isFinite(value.coffeeDoseGrams) &&
    typeof value.waterAmountGrams === 'number' &&
    Number.isFinite(value.waterAmountGrams) &&
    typeof value.ratio === 'number' &&
    Number.isFinite(value.ratio) &&
    typeof value.grindSize === 'string' &&
    typeof value.waterTempCelsius === 'number' &&
    Number.isFinite(value.waterTempCelsius) &&
    typeof value.totalTimeSeconds === 'number' &&
    Number.isFinite(value.totalTimeSeconds) &&
    Array.isArray(value.stages) &&
    value.stages.every(isValidWatchStage)
  );
}

/**
 * Strips heavy optional fields from a BrewRecipe to form a compact watch snapshot.
 */
export function toWatchRecipePayload(recipe: BrewRecipe): WatchRecipePayload {
  const payload: WatchRecipePayload = {
    id: recipe.id,
    name: recipe.name,
    brewMethod: recipe.brewMethod,
    coffeeDoseGrams: recipe.coffeeDoseGrams,
    waterAmountGrams: recipe.waterAmountGrams,
    ratio: recipe.ratio,
    grindSize: recipe.grindSize,
    waterTempCelsius: recipe.waterTempCelsius,
    totalTimeSeconds: recipe.totalTimeSeconds,
    stages: recipe.stages.map((stage) => ({
      id: stage.id,
      name: stage.name,
      startSecond: stage.startSecond,
      durationSeconds: stage.durationSeconds,
      targetWaterWeightGrams: stage.targetWaterWeightGrams,
      instruction: stage.instruction,
      stageType: stage.stageType,
    })),
  };

  if (recipe.isPreset !== undefined) {
    payload.isPreset = recipe.isPreset;
  }
  if (recipe.isFavorite !== undefined) {
    payload.isFavorite = recipe.isFavorite;
  }

  return payload;
}

/**
 * Builds a versioned WatchRecipeLibraryPayload for passive DataClient replication.
 */
export function buildWatchRecipeLibraryPayload(
  recipes: BrewRecipe[],
  units: { weightUnit: WeightUnit; temperatureUnit: TemperatureUnit },
  updatedAtEpochMs: number = Date.now()
): WatchRecipeLibraryPayload {
  return {
    schemaVersion: WATCH_CONTRACT_VERSION,
    updatedAtEpochMs,
    recipes: recipes.map(toWatchRecipePayload),
    weightUnit: units.weightUnit,
    temperatureUnit: units.temperatureUnit,
  };
}

/**
 * Wraps a WatchSessionState and WatchTimerAction in a versioned WatchCommandPayload.
 */
export function buildWatchCommandPayload(
  action: WatchTimerAction,
  session: WatchSessionState
): WatchCommandPayload {
  return {
    schemaVersion: WATCH_CONTRACT_VERSION,
    action,
    session,
  };
}

/**
 * Parses and validates a raw JSON string into WatchCommandPayload, returning null on invalid input.
 */
export function parseWatchCommandPayload(raw: string): WatchCommandPayload | null {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!isRecord(parsed)) return null;
    if (parsed.schemaVersion !== WATCH_CONTRACT_VERSION) return null;
    if (typeof parsed.action !== 'string' || !VALID_ACTIONS.has(parsed.action)) return null;

    const session = parsed.session;
    if (!isRecord(session)) return null;
    if (session.schemaVersion !== WATCH_CONTRACT_VERSION) return null;
    if (typeof session.sessionId !== 'string' || session.sessionId.length === 0) return null;
    if (typeof session.origin !== 'string' || !VALID_ORIGINS.has(session.origin)) return null;
    if (typeof session.updatedAtEpochMs !== 'number' || !Number.isFinite(session.updatedAtEpochMs)) {
      return null;
    }
    if (typeof session.mode !== 'string' || !VALID_MODES.has(session.mode)) return null;
    if (typeof session.isRunning !== 'boolean' || typeof session.isFinished !== 'boolean') {
      return null;
    }
    if (typeof session.elapsedMs !== 'number' || !Number.isFinite(session.elapsedMs)) return null;
    if (!isValidWatchRecipe(session.recipe)) return null;
    if (!Array.isArray(session.splits) || !session.splits.every(isValidWatchSplit)) return null;
    if (typeof session.weightUnit !== 'string' || !VALID_WEIGHT_UNITS.has(session.weightUnit)) {
      return null;
    }
    if (
      typeof session.temperatureUnit !== 'string' ||
      !VALID_TEMP_UNITS.has(session.temperatureUnit)
    ) {
      return null;
    }

    return parsed as unknown as WatchCommandPayload;
  } catch {
    return null;
  }
}

/**
 * Parses and validates a raw JSON string into WatchRecipeLibraryPayload, returning null on invalid input.
 */
export function parseWatchRecipeLibraryPayload(raw: string): WatchRecipeLibraryPayload | null {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!isRecord(parsed)) return null;
    if (parsed.schemaVersion !== WATCH_CONTRACT_VERSION) return null;
    if (typeof parsed.updatedAtEpochMs !== 'number' || !Number.isFinite(parsed.updatedAtEpochMs)) {
      return null;
    }
    if (!Array.isArray(parsed.recipes) || !parsed.recipes.every(isValidWatchRecipe)) return null;
    if (typeof parsed.weightUnit !== 'string' || !VALID_WEIGHT_UNITS.has(parsed.weightUnit)) {
      return null;
    }
    if (
      typeof parsed.temperatureUnit !== 'string' ||
      !VALID_TEMP_UNITS.has(parsed.temperatureUnit)
    ) {
      return null;
    }

    return parsed as unknown as WatchRecipeLibraryPayload;
  } catch {
    return null;
  }
}
