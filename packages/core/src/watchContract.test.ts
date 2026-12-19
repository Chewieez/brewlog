import fs from 'node:fs';
import path from 'node:path';
import { describe, it, expect } from 'vitest';
import {
  DEFAULT_FREE_BREW_RECIPE,
  DEFAULT_PRESET_RECIPES,
  WATCH_CONTRACT_VERSION,
  toWatchRecipePayload,
  buildWatchRecipeLibraryPayload,
  buildWatchCommandPayload,
  parseWatchCommandPayload,
  parseWatchRecipeLibraryPayload,
} from './index';

describe('watchContract', () => {
  it('strips heavy optional fields when converting BrewRecipe to WatchRecipePayload', () => {
    const payload = toWatchRecipePayload({
      ...DEFAULT_PRESET_RECIPES[0],
      description: 'Long description',
      notes: 'Long tasting notes',
    });
    expect(payload).not.toHaveProperty('description');
    expect(payload).not.toHaveProperty('notes');
    expect(payload).not.toHaveProperty('createdAt');
    expect(payload.id).toBe(DEFAULT_PRESET_RECIPES[0].id);
    expect(payload.stages).toHaveLength(DEFAULT_PRESET_RECIPES[0].stages.length);
  });

  it('builds and parses WatchRecipeLibraryPayload with WeightUnit and TemperatureUnit', () => {
    const lib = buildWatchRecipeLibraryPayload(
      DEFAULT_PRESET_RECIPES,
      { weightUnit: 'imperial', temperatureUnit: 'fahrenheit' },
      1700000000000
    );
    expect(lib.schemaVersion).toBe(WATCH_CONTRACT_VERSION);
    expect(lib.weightUnit).toBe('imperial');
    expect(lib.temperatureUnit).toBe('fahrenheit');
    expect(parseWatchRecipeLibraryPayload(JSON.stringify(lib))).toEqual(lib);
  });

  it('builds and parses WatchCommandPayload round-trip', () => {
    const recipe = toWatchRecipePayload(DEFAULT_PRESET_RECIPES[0]);
    const command = buildWatchCommandPayload('start', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: 'sess-123',
      origin: 'phone',
      updatedAtEpochMs: 1700000000500,
      mode: 'recipe',
      isRunning: true,
      isFinished: false,
      elapsedMs: 12000,
      recipe,
      splits: [
        {
          id: 'sp1',
          second: 12,
          intervalSeconds: 12,
          label: 'Bloom',
          tag: 'bloom',
          waterWeightGrams: 60,
        },
      ],
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
    });

    expect(command.schemaVersion).toBe(1);
    expect(command.action).toBe('start');
    expect(parseWatchCommandPayload(JSON.stringify(command))).toEqual(command);
  });

  it('returns null for malformed JSON, unsupported schemaVersion, or missing required fields', () => {
    expect(parseWatchCommandPayload('not-json')).toBeNull();
    expect(parseWatchCommandPayload(JSON.stringify({ schemaVersion: 99 }))).toBeNull();
    expect(
      parseWatchCommandPayload(
        JSON.stringify({
          schemaVersion: 1,
          action: 'start',
          session: { schemaVersion: 1, sessionId: 'x' },
        })
      )
    ).toBeNull();
    expect(parseWatchRecipeLibraryPayload(JSON.stringify({ schemaVersion: 2 }))).toBeNull();
    expect(
      parseWatchRecipeLibraryPayload(
        JSON.stringify({ schemaVersion: 1, recipes: 'not-an-array' })
      )
    ).toBeNull();
  });

  it('rejects malformed elements inside recipe stages and session splits', () => {
    const validRecipe = toWatchRecipePayload(DEFAULT_PRESET_RECIPES[0]);
    const validCommand = buildWatchCommandPayload('start', {
      schemaVersion: WATCH_CONTRACT_VERSION,
      sessionId: 'sess-valid-elems',
      origin: 'phone',
      updatedAtEpochMs: 1700000000500,
      mode: 'recipe',
      isRunning: true,
      isFinished: false,
      elapsedMs: 12000,
      recipe: validRecipe,
      splits: [{ id: 'sp1', second: 12, intervalSeconds: 12, label: 'Bloom' }],
      weightUnit: 'metric',
      temperatureUnit: 'celsius',
    });

    const badStageCommand = {
      ...validCommand,
      session: {
        ...validCommand.session,
        recipe: { ...validRecipe, stages: [{ id: 'bad-stage' }] },
      },
    };
    expect(parseWatchCommandPayload(JSON.stringify(badStageCommand))).toBeNull();

    const badSplitCommand = {
      ...validCommand,
      session: {
        ...validCommand.session,
        splits: [{ id: 'bad-split' }],
      },
    };
    expect(parseWatchCommandPayload(JSON.stringify(badSplitCommand))).toBeNull();

    const badLib = buildWatchRecipeLibraryPayload(
      DEFAULT_PRESET_RECIPES,
      { weightUnit: 'metric', temperatureUnit: 'celsius' },
      1700000000000
    );
    (badLib.recipes[0].stages as unknown[]) = [{ invalid: true }];
    expect(parseWatchRecipeLibraryPayload(JSON.stringify(badLib))).toBeNull();
  });

  it('keeps apps/wearos preset_recipes.json in parity with DEFAULT_PRESET_RECIPES', () => {
    const assetPath = path.resolve(
      __dirname,
      '../../../apps/wearos/app/src/main/assets/preset_recipes.json'
    );
    const parsed = JSON.parse(fs.readFileSync(assetPath, 'utf8'));
    expect(parsed.schemaVersion).toBe(WATCH_CONTRACT_VERSION);
    expect(parsed.freeBrewRecipe).toEqual(toWatchRecipePayload(DEFAULT_FREE_BREW_RECIPE));
    expect(parsed.recipes).toEqual(DEFAULT_PRESET_RECIPES.map(toWatchRecipePayload));
  });
});
