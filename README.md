# BrewLog

> A specialty coffee brewing companion built to learn React, React Native, Expo, Wear OS, watchOS, and agentic AI-driven development.

Multi-platform specialty coffee tracking, custom recipe manager, interactive brew timer, and SCA tasting journal. Built with **React 19**, **Tailwind CSS v4**, **React Native 0.88 (Expo SDK 58)**, **TypeScript 5/6**, and **Supabase (PostgreSQL)**.

---

## Architecture & Monorepo Structure

```
brewlog/
├── apps/
│   ├── web/               # React 19 + Tailwind CSS v4 + Vite + Playwright E2E
│   ├── mobile/            # React Native 0.88 (Expo SDK 58) + Expo Router + TypeScript
│   ├── wearos/            # Native Kotlin + Jetpack Compose Wear OS Companion App
│   └── watchos/           # (Planned) Apple watchOS Companion App & Complications (SwiftUI)
├── packages/
│   ├── core/              # Pure domain types, brew math, resting curves, unit conversions & SCA flavor wheel
│   ├── ui/                # Shared cross-platform design system primitives (.web / .native) & dynamic themes
│   └── supabase/          # Shared database schema, SQL migrations, typed client, mappers & RLS policies
└── docs/
    ├── ROADMAP.md         # Active milestones, technical debt & completed history
    ├── architecture.html  # Interactive Vis.js architecture node graph
    ├── adr/               # Architecture Decision Records
    └── devlogs/           # Milestone learning & development logs
```

---

## Key Features

* **Bean Stash & Cellar Inventory**: Track origins, processing methods (Washed, Natural, Honey, Anaerobic), roast dates, resting/freshness windows, and remaining weight. Includes a pure mathematical resting engine (`@brewlog/core`) with adaptive roaster curves, freezer vault preservation pause math, presentation-layer freshness resolvers (`@brewlog/ui`), offline-first local caching (`@brewlog/mobile:stash_cache` / `brewlog_beans_cache`), cross-platform shelf partitioning (`Active Cellar`, `Freezer Vault`, `Archived`) with summary cellar metrics (`Active Bags`, `At Peak`, `Total Stash`), cross-platform dynamic process filter pills (`FilterPills` on web and mobile), web modal archiving, and a 1-tap post-brew dose deduction bridge directly from the live brew timer.
* **Equipment Tracking & Multi-Grinder Calibration**: Log grinders (burr type, dial setting format: stepped numbers, clicks, stepless, microns), brewers (V60, AeroPress, Kalita Wave, Flair 58), precision scales, kettles, and accessories/other gear. Includes unified dynamic `FilterPills` category filtering across web (`EquipmentView`) and mobile (`EquipmentCatalogScreen`), favorite gear pinning, full add/edit/delete CRUD modals, offline-first local caching (`@brewlog/mobile:equipment_cache` / `brewlog_equipment_cache`), and automated Supabase cloud sync.
* **Recipes, Interactive Scaling & Multi-Grinder Settings**: Build and scale multi-stage recipes (bloom, pours, agitation, drawdown target) with real-time auto-scaling, cross-platform keyword search (`matchesRecipeSearch` across name, author, description, and brew method with `CLEAR SEARCH` recovery), unified dynamic brew-method `FilterPills` filtering across web (`RecipeCatalogList`) and mobile (`MethodFilterBar`), unified selected card borders (`border-accent`, `aria-current="page"`) with matching tactile press feedback, configuring multiple grinders with specific dial settings per recipe (`grinderSettings`), inline grinder creation inside the Recipe Builder when no grinders exist, automatic filtering of deleted equipment, and primary grinder pre-fill into the Brew Timer and Reviews workflows.
* **Interactive Brew Timer & Ratio Translator**: Live visual stage timer with target weight indicators, synthesized bell chimes (Web Audio on web, `expo-audio` on mobile), tactile haptics (`expo-haptics`), dynamic method selector pills, inline tap-to-edit faceplate metrics (Coffee Dose, Water Target, and `1:X` Ratio), dual-mode operation via `SegmentedControl` (`GUIDED RECIPE` + `FREE BREW` manual stopwatch with milestone split tags), and a nested bidirectional proportional Ratio Translator.
* **Reviews & SCA Tasting Journal**: Offline-first tasting logbook across mobile (`ReviewsContext`, `ReviewsCatalogScreen` with shared dynamic `FilterPills` brew-method and rating filtering, unified `ReviewDetailScreen` sheet with title-first header, `BREW AGAIN` timer handoff, Hero SCA Score & Tier banner, read-only `Descriptors`/`Wheel` toggle, and 10-attribute matrix) and web (`/reviews` Master-Detail Tasting Journal with unified `ReviewCard` notes snippets and `aria-pressed` selection parity, dynamic `FilterPills` method & rating filters, clear-search / `CLEAR FILTERS` recovery, unified `ReviewDetailPane` sheet with title-first header, and in-place Review Editor with top `Would brew again` rating banner). Powered by shared `@brewlog/core` review helpers (`getScaTierInfo`, `matchesReviewSearch`, dynamic method/rating filter derivation) alongside an interactive 3-tier SVG SCA flavor wheel and equipment snapshot telemetry.
* **Centralized Cross-Platform Design System (`@brewlog/ui`) & Dynamic Theming**: Shared monorepo component package with platform-split rendering layers (`.web.tsx` with Tailwind v4, `.native.tsx` with React Native StyleSheet), unified TypeScript contracts (`Button`, `Card`, `Badge`, `Input`, `MetricTile`, `SegmentedControl`, `FilterPills`), shared web `ModalShell` (`apps/web`) pinning modal headers/footers around independently scrollable form bodies across Stash, Recipes, Equipment, Auth, and Confirmation dialogs, clean navigation and account menu typography (`Header.tsx`, `UserMenu.tsx`, and mobile `ProfileHeaderButton` using `Outfit`), dynamic multi-theme architecture (**Tactile Dark Craft** and **Crisp Studio Light** via `ThemeProvider`, `useTheme`, and memoized `makeStyles`), semantic foreground tokens (`text-foreground`, `text-foreground-secondary`, `text-foreground-muted`), standardized 3-tier rem-based control sizing (`sm`: 32px, `md`: 40px, `lg`: 48px), and a 4-tier corner radius hierarchy (`rounded-xl` containers, `rounded-lg` nested sub-panels/controls/interactive tags, `rounded-md` segmented thumbs & static badges) verified by automated Playwright E2E gates.
* **Cloud Sync, Multi-User & Secure Storage**: Supabase PostgreSQL backend with hardened Row Level Security (RLS preventing user mutations to global `is_preset` recipes/stages, `TO authenticated` policy scoping with `(SELECT auth.uid())` initplan caching, split `recipe_stages` write policies, and `SET search_path = ''` on trigger functions via migration `007_harden_rls_and_functions.sql`), platform-adaptive cross-platform authentication (iOS native `formSheet` modal at `app/auth/sheet.tsx` with system grabber and swipe-to-dismiss; Android in-tree `AuthSheet` modal overlay per ADR 006 with `PanResponder` grabber drag-to-dismiss, backdrop/back dismissal, autofill support, sign-in/up/reset, and `ProfileHeaderButton` avatar indicator), and hardware-secured session storage (`LargeSecureStore` AES-256 CTR hybrid encryption backed by `expo-secure-store` with `WHEN_UNLOCKED_THIS_DEVICE_ONLY` keychain accessibility).
* **User Preferences & Instrument Calibration**: Pure domain conversion engines (`gramsToOz`, `celsiusToFahrenheit`) and presentation formatters (`formatWeight`, `formatTemperature`, `formatDisplayDate`) supporting dynamic unit localization (grams / ounces, Celsius / Fahrenheit), customizable date formats, default brew timer mode selection (`free_brew` stopwatch vs `recipe` stage engine), and dynamic theme selection (`system`, `tactile_dark`, `studio_light`). Delivers offline-first local hydration with live Supabase Realtime cross-device preference sync (`public.user_settings` `postgres_changes` via `subscribeToUserSettings` with optimistic echo suppression and device-local theme preservation), dedicated mobile settings modal (`app/settings/modal.tsx`), and web settings chassis route (`/settings`).
* **Observability, Crash Reporting & Performance Tracing (Sentry)**: Cross-platform Sentry telemetry architecture across web (`@sentry/react` v11) and mobile (`@sentry/react-native` v8). Features shared pure utilities in `@brewlog/core` (`scrubPii` with recursive sensitive key stripping, circular reference handling, and URL query parameter masking; `classifySyncError` routing network dropouts to low-noise info breadcrumbs while capturing true database exceptions), themed React error boundary with user feedback fallback (`SentryFeedbackFallback.tsx`), error-only Session Replay with text/media masking, Vite production source map generation, `Sentry.expoRouterIntegration()` with wrapped root layouts on mobile, authenticated user scope tracking, and telemetry instrumentation across all 5 offline-first domain contexts.
* **Platform-Adaptive Mobile Navigation**: Pinned static `TopAppHeader` (`BrewLog` brand mark + `ProfileHeaderButton`, handling `insets.top` once across both platforms), shared scrollable `TabScreenHeader` with wrap-safe inline primary CTAs across catalog screens, iOS `NativeTabs` (`_layout.ios.tsx`) with translucent blur materials, and a custom spring-animated `FloatingPillTabBar` (`_layout.tsx`) with haptic feedback, keyboard auto-hide, and unified dynamic theme tokens (`colors.accent` active, `colors.foregroundSecondary` unselected).
* **Wear OS Companion (`apps/wearos`) & Watch Sync Contract**: Native Kotlin + Jetpack Compose Wear OS app (`com.brewlog.app`, `minSdk = 30`, `targetSdk = 35`) using Outfit Regular tabular numerals (`tnum`), standalone Guided Recipe & Free Brew timers (`BrewTimerEngine`, `BrewTimerForegroundService` + `OngoingActivity`, `#000000` OLED `AmbientLifecycleObserver`) with Guided Recipe `{weight} by {MM:SS}` dial/ambient step target readouts and below-the-fold `Reset` -> `Current Step` -> `Stages` details (`Done` / `Now` / upcoming), a dedicated `SettingsScreen` reachable from `HomeScreen` for persisted `BrewHapticEngine` haptics (`brewlog_wear_prefs`), distinct pour/settle/countdown vibration cues, bundled `preset_recipes.json` fallback generated from `@brewlog/core`, passive saved-recipe and unit replication via `apps/mobile/modules/wear-datalayer` (`watchSync`), and two-way phone-started brew sync with conflict protection.
* **Upcoming Roadmap & Wearables**:
  - **Design System Surface Adoption**: Expanding `@brewlog/ui` primitive adoption across remaining bespoke cards and inputs.
  - **Responsive & Adaptive Layouts**: Landscape brew station dual-column timer, foldable/tablet two-pane master-detail grids, and Android Material Design 3 chrome.
  - **Wearables v2 & watchOS**: Wear OS Tile/Complications, watch-to-phone brew mirroring, watch stash deduction, and the `apps/watchos` SwiftUI companion built on the shared `@brewlog/core` `watchContract`.

> See [`docs/ROADMAP.md`](docs/ROADMAP.md) for the active roadmap, technical debt backlog, and completed milestone history.

---

## Getting Started

### Prerequisites

* **Node.js**: `v20.x` or later (LTS recommended)
* **npm**: `v10.x` or later (supports npm workspaces)
* **Mobile Tooling** (Optional, for mobile testing):
  * **Physical Device**: [Expo Go](https://expo.dev/go) installed from the iOS App Store or Google Play Store (device must be on the same local Wi-Fi network).
  * **iOS Simulator** (macOS only): Xcode with Command Line Tools (`xcode-select --install`).
  * **Android Emulator**: Android Studio with an Android Virtual Device (AVD) configured and running.

---

### 1. Installation & Environment Setup

```bash
# Clone repository
git clone https://github.com/Chewieez/brewlog.git
cd brewlog

# Install monorepo dependencies across all workspaces
npm install
```

#### Environment Variables (Optional for Offline / Demo Mode)

Both the web and mobile applications run out-of-the-box in local offline mode with mock fallbacks. To connect to a live Supabase backend for user authentication, cloud sync, and custom recipe persistence:

```bash
# Web application environment
cp apps/web/.env.example apps/web/.env

# Mobile application environment
cp apps/mobile/.env.example apps/mobile/.env
```

Open each `.env` file and provide your project URL and public anon key (and optional Sentry DSN for telemetry):
* `apps/web/.env`: `VITE_SUPABASE_URL`, `VITE_SUPABASE_ANON_KEY`, and optional `VITE_SENTRY_DSN`
* `apps/mobile/.env`: `EXPO_PUBLIC_SUPABASE_URL`, `EXPO_PUBLIC_SUPABASE_ANON_KEY`, and optional `EXPO_PUBLIC_SENTRY_DSN`

---

### 2. Running the Web Application

```bash
# Start Vite development server
npm run dev:web
```

Open [http://localhost:3000](http://localhost:3000) in your browser to view the application.

---

### 3. Running the Mobile Application (Expo SDK 58)

```bash
# Start interactive Metro bundler on port 8081
npm run dev:mobile
```

Once Metro is running in your terminal, choose your testing target:

* **Physical Device (Expo Go)**:
  * **iOS**: Open the native Camera app and scan the QR code displayed in the terminal.
  * **Android**: Open the Expo Go app and tap "Scan QR code".
* **iOS Simulator**: Press <kbd>i</kbd> in the terminal (or run `npm run ios --workspace=@brewlog/mobile`).
* **Android Emulator**: Press <kbd>a</kbd> in the terminal (or run `npm run android --workspace=@brewlog/mobile`).
* **Mobile Web Preview**: Press <kbd>w</kbd> in the terminal (or run `npm run web --workspace=@brewlog/mobile`).

> [!TIP]
> **Metro Cache Reset**: When switching branches or after making changes to shared monorepo packages (`@brewlog/core`, `@brewlog/ui`, `@brewlog/supabase`), start Metro with a clean cache:
> ```bash
> npm run dev:mobile -- -c
> ```

---

### 4. Running the Wear OS Companion (`apps/wearos`)

The Wear OS companion shares `applicationId "com.brewlog.app"` and debug signing (`apps/mobile/android/app/debug.keystore`, generated by `npx expo prebuild --platform android`) so Google Play Services Wearable DataLayer delivers messages between `apps/mobile` and `apps/wearos`:

```bash
# Regenerate bundled preset_recipes.json from @brewlog/core
npm run export:watch-presets

# Run Wear OS JVM + Robolectric Compose UI tests and build debug APK
cd apps/wearos && ./gradlew :app:testDebugUnitTest :app:assembleDebug

# Forward Wearable DataLayer between paired Android phone & Wear OS emulators
adb -s <phone-serial> forward tcp:5601 tcp:5601
```

---

### 5. Quality Checks & Verification

Run project-wide validation across all workspaces from the monorepo root:

```bash
# Run TypeScript strict typechecking across all workspaces
npm run typecheck

# Run Vitest unit & integration test suites across core, supabase, ui, web, and mobile
npm test

# Run Playwright E2E verification suites (web)
npm run test:e2e --workspace=@brewlog/web

# Build production artifacts
npm run build
```

---

## Documentation & Architecture Decision Records
- **Interactive Architecture Graph**: [`docs/architecture.html`](docs/architecture.html) — Vis.js interactive node graph of web and mobile application trees, state stores, design system tokens, and cloud backends.
- **Architecture Decision Records (ADRs)**:
  - [`ADR 001: Monorepo Architecture & Shared Domain`](docs/adr/001-monorepo-and-shared-domain.md)
  - [`ADR 002: Database Choice & Supabase RLS`](docs/adr/002-database-choice-and-supabase-rls.md)
  - [`ADR 003: Multi-Platform Supabase TypeScript Patterns`](docs/adr/003-supabase-typescript-multiplatform-best-practices.md)
  - [`ADR 004: Declarative Client Routing via React Router v8`](docs/adr/004-client-side-declarative-routing.md)
  - [`ADR 005: Offline-First Coffee Stash Management & Biochemical Resting Engine`](docs/adr/005-offline-stash-management-and-resting-engine.md)
  - [`ADR 006: Android Autofill & In-Tree Modal Overlays`](docs/adr/006-android-autofill-and-in-tree-modal-overlays.md)
- **Milestone Devlogs**: Comprehensive milestone deep-dives and verification logs in [`docs/devlogs/`](docs/devlogs/).

---

## License
MIT © [Greg Lawrence](https://github.com/Chewieez)
