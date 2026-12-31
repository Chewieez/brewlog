# Wear OS Ongoing Status Icon & Accent Color

- **Date:** 2026-12-31
- **Branch:** `style/wearos-ongoing-status-accent`
- **Status:** Completed & Verified on physical watch (`SM_L705U`, Android 16 / One UI 8 Watch)

## Summary

The BrewLog Wear OS ongoing timer indicator in the Galaxy Watch Now Bar rendered as a muted grey mug inside a grey circle because `BrewTimerForegroundService.buildOngoingNotification()` supplied no notification accent color and used a monochrome white `setStaticIcon`.

On One UI 8 Watch (`SM_L705U`, `ro.build.version.release=16`, `ro.build.version.oneui=80000`), third-party ongoing activities cannot override Samsung's outer Now Bar pill/circle chrome. Setting `ic_brewlog_ongoing.xml` (`#0E0D0C` full-bleed circle with the `#D97736` BrewLog mug centered inside) via `OngoingActivity.Builder.setStaticIcon(...)` alongside `NotificationCompat.Builder.setColor(BrewLogWearColors.Accent.toArgb())` gives the ongoing indicator recognizable BrewLog branding and strong contrast inside the system-provided grey bezel ring.

## Changes

- **`apps/wearos/app/src/main/res/drawable/ic_brewlog_ongoing.xml`**: Added a `24dp` vector icon matching the BrewLog app icon (`#0E0D0C` circle fill, `#D97736` mug strokes scaled to `0.66`). Kept `ic_brewlog_status.xml` monochrome white for `setSmallIcon(...)`.
- **`apps/wearos/app/src/main/java/com/brewlog/app/service/BrewTimerForegroundService.kt`**:
  - Added `.setColor(BrewLogWearColors.Accent.toArgb())` to `buildOngoingNotification()` only (left `postPhoneSyncNotification` and `postSwitchConflictNotification` untouched).
  - Switched `OngoingActivity.Builder.setStaticIcon(...)` to `R.drawable.ic_brewlog_ongoing`.
- **`apps/wearos/app/src/test/java/com/brewlog/app/service/BrewTimerForegroundServiceTest.kt`**: Added `ongoingNotificationUsesBrewLogAccentColorAndOngoingIcon()` asserting the notification color, monochrome `smallIcon` preservation, and presence of the `OngoingActivity` extension bundle.

## On-Watch Findings (`SM_L705U`, One UI 8 Watch)

1. **`.setColor(0xFFD97736)` only:** Verified active via `dumpsys notification` (`color=0xffd97736`, `mColorized=false`), but One UI 8 Watch kept the Now Bar pill and icon grey.
2. **`.setColor(0xFFD97736)` + `.setColorized(true)`:** Verified active via `dumpsys notification` (`android.colorized=Boolean (true)`, `mColorized=true`), but One UI 8 Watch still kept the expanded Now Bar pill grey. Removed `.setColorized(true)` to follow Android guidance for `CATEGORY_STOPWATCH`.
3. **Colored transparent `ic_brewlog_ongoing.xml`:** Confirmed One UI 8 Watch preserves vector colors inside `setStaticIcon(...)` (orange mug strokes on the system's light-grey disc, lower contrast).
4. **Black circle + orange mug `ic_brewlog_ongoing.xml` (shipped):** Renders as a crisp dark-dial BrewLog badge with orange mug strokes framed by Samsung's thin grey ring.

*Note: First-party Samsung Health's green Now Bar pill uses Samsung's internal `SamsungExtension` / `customDisplayBundle` integration, not public `OngoingActivity` APIs. Also, One UI 8 Watch routes `IMPORTANCE_LOW` ongoing activities exclusively to the Now Bar rather than the swipe-right Notifications feed.*

## Verification

- Physical watch (`SM_L705U`) debug APK install & visual screenshot inspection of the Now Bar indicator.
- Wear OS unit test suite (`./gradlew -p apps/wearos :app:testDebugUnitTest`).
