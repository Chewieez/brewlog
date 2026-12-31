# Wear OS Ongoing Status Icon & Accent Color

- **Date:** 2026-12-31
- **Branch:** `style/wearos-ongoing-status-accent`
- **Pull Request:** [#102](https://github.com/Chewieez/brewlog/pull/102)
- **Status:** Completed & Verified on physical watch (`SM_L705U`, One UI 8 Watch) and stock Wear OS emulator (`Wear_OS_XL_Round`, Android 17 / API 37)

## Summary

The BrewLog Wear OS ongoing timer indicator in the Galaxy Watch Now Bar rendered as a muted grey mug inside a grey circle because `BrewTimerForegroundService.buildOngoingNotification()` supplied no notification accent color and used a monochrome white `setStaticIcon`.

Testing empirically across both platforms revealed incompatible `setStaticIcon` rendering:
- **Samsung One UI 8 Watch (`SM_L705U`, Android 16 / One UI 8.0):** Preserves RGB vector colors inside `OngoingActivity.Builder.setStaticIcon(...)` in both active and dimmed icon-only modes, while ignoring `.setColor(...)` and `.setColorized(true)` for the outer Now Bar pill/circle chrome.
- **Stock Wear OS (`Wear_OS_XL_Round`, Android 17 / API 37):** Applies `SRC_IN` alpha-mask tinting to `setStaticIcon(...)`. Passing the opaque full-bleed black circle `ic_brewlog_ongoing.xml` rendered a **solid blank white circle** on the watch face and a **solid blank dark circle** in the notification card.

To deliver high-contrast BrewLog branding on Galaxy Watch without breaking stock Wear OS / Pixel Watch rendering, `BrewTimerForegroundService.ongoingStaticIconResId()` selects `R.drawable.ic_brewlog_ongoing` on Samsung (`Build.MANUFACTURER.equals("samsung", ignoreCase = true)`) and the transparent monochrome `R.drawable.ic_brewlog_status` everywhere else.

## Changes

- **`apps/wearos/app/src/main/res/drawable/ic_brewlog_ongoing.xml`**: Added a `24dp` vector icon matching the BrewLog app icon (`#0E0D0C` full-bleed circle, `#D97736` mug strokes scaled to `0.66`, 6.14:1 contrast). Kept `ic_brewlog_status.xml` monochrome white for `setSmallIcon(...)` and non-Samsung `setStaticIcon(...)`.
- **`apps/wearos/app/src/main/java/com/brewlog/app/service/BrewTimerForegroundService.kt`**:
  - Added `.setColor(BrewLogWearColors.Accent.toArgb())` to `buildOngoingNotification()` only (left `postPhoneSyncNotification` and `postSwitchConflictNotification` untouched).
  - Added `internal fun ongoingStaticIconResId(manufacturer: String = Build.MANUFACTURER): Int` to gate `R.drawable.ic_brewlog_ongoing` to Samsung devices and keep `R.drawable.ic_brewlog_status` on stock Wear OS / non-Samsung devices.
- **`apps/wearos/app/src/test/java/com/brewlog/app/service/BrewTimerForegroundServiceTest.kt`**:
  - Updated `ongoingNotificationUsesBrewLogAccentColorAndPlatformStaticIcon()` to verify `ongoingStaticIconResId` for Samsung and non-Samsung manufacturers, verify `notification.color`, preserve monochrome `smallIcon`, recover the `OngoingActivity` via `OngoingActivity.recoverOngoingActivity(...)`, assert `staticIcon.resId`, and wrap cleanup (`pause()`, `startCommand(0, 0)`, `controller.destroy()`, `clearWatchSessionLocal()`) in `try/finally`.
  - Added `syncNotificationsRemainUntinted()` confirming `postPhoneSyncNotification` and `postSwitchConflictNotification` keep `Notification.COLOR_DEFAULT`.

## On-Watch & Emulator Findings

### Galaxy Watch (`SM_L705U`, Android 16 / `ro.build.version.oneui=80000`)
1. **`.setColor(0xFFD97736)` only:** Verified active via `dumpsys notification` (`color=0xffd97736`, `mColorized=false`), but One UI 8 Watch kept the Now Bar pill and icon grey.
2. **`.setColor(0xFFD97736)` + `.setColorized(true)`:** Verified active via `dumpsys notification` (`android.colorized=Boolean (true)`, `mColorized=true`), but One UI 8 Watch still kept the active expanded Now Bar pill grey. Removed `.setColorized(true)` to follow Android guidance for `CATEGORY_STOPWATCH`.
3. **Colored transparent `ic_brewlog_ongoing.xml`:** Confirmed One UI 8 Watch preserves vector colors inside `setStaticIcon(...)` (orange mug strokes on the system's light-grey disc, lower contrast at 2.39:1 on `#E0E0E0`).
4. **Black circle + orange mug `ic_brewlog_ongoing.xml` (shipped on Samsung):** Verified in dimmed/ambient icon-only mode on `SM_L705U` — renders as a crisp dark-dial BrewLog badge with orange mug strokes framed by Samsung's thin grey ring.

### Stock Wear OS Emulator (`Wear_OS_XL_Round`, Android 17 / API 37)
1. **Before OEM guard (`ic_brewlog_ongoing.xml` unconditionally):** Watch-face ongoing indicator rendered as a solid blank white circle and the notification card rendered as a solid blank dark circle inside a purple ring (proving `SRC_IN` alpha-mask tinting).
2. **After OEM guard (`ic_brewlog_status.xml` on non-Samsung):** Watch-face ongoing indicator and notification card render the crisp BrewLog mug silhouette cleanly.

## Caveats & Follow-Ups

- **Play Store review caveat:** Before any public Play Store release, re-evaluate the Samsung OEM branch in `ongoingStaticIconResId()`, as Google Play Wear OS quality review may flag non-monochrome `setStaticIcon` assets on Samsung hardware.
- **First-party comparison:** Samsung Health's green Now Bar pill uses Samsung's internal `SamsungExtension` / `customDisplayBundle` integration, not public `OngoingActivity` APIs. One UI 8 Watch also routes `IMPORTANCE_LOW` ongoing activities exclusively to the Now Bar rather than the swipe-right Notifications feed.
- **Future UX polish:** Stock Wear OS showed `Free Brew` / `Free Brew 00:35` in the ongoing notification card (duplicate title from `#title# #time#`), and One UI 8 Watch scrolls `Free Brew` before showing the clock. Consider switching the `Status` template to `#time#` (or `Status.StopwatchPart`) in a follow-up PR.

## Verification

- Physical watch (`SM_L705U`) debug APK install and screenshot verification (One UI 8 Watch dimmed/ambient icon-only mode and expanded active Now Bar pill).
- Stock Wear OS emulator (`Wear_OS_XL_Round`, Android 17 / API 37) install and screenshot verification before and after the OEM guard.
- Wear OS unit test suite (`./gradlew -p apps/wearos :app:testDebugUnitTest`).
