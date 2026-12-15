import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const repoRoot = path.resolve(__dirname, '../../..');
const coreEntry = path.resolve(repoRoot, 'packages/core/src/index.ts');
const outFile = path.resolve(repoRoot, 'apps/wearos/app/src/main/assets/preset_recipes.json');

const require = createRequire(import.meta.url);
const esbuild = require(require.resolve('esbuild', { paths: [repoRoot] }));

const result = await esbuild.build({
  entryPoints: [coreEntry],
  bundle: true,
  write: false,
  format: 'cjs',
  platform: 'node',
  target: 'node20',
});

const moduleObj = { exports: {} };
const fn = new Function('exports', 'require', 'module', result.outputFiles[0].text);
fn(moduleObj.exports, require, moduleObj);

const {
  DEFAULT_FREE_BREW_RECIPE,
  DEFAULT_PRESET_RECIPES,
  WATCH_CONTRACT_VERSION,
  toWatchRecipePayload,
} = moduleObj.exports;

const bundle = {
  schemaVersion: WATCH_CONTRACT_VERSION,
  freeBrewRecipe: toWatchRecipePayload(DEFAULT_FREE_BREW_RECIPE),
  recipes: DEFAULT_PRESET_RECIPES.map(toWatchRecipePayload),
};

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, `${JSON.stringify(bundle, null, 2)}\n`, 'utf8');
console.log(`Exported ${bundle.recipes.length} preset recipes to ${path.relative(repoRoot, outFile)}`);
