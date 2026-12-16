# Verification log

## 1.1.0

### Added

- Full-screen food search with a pinned input, a scrollable result list and combined catalog and Open Food Facts results.
- Serving weight presets, selected-portion macros, reusable custom foods and ingredient-based recipes with fractional serving logging.
- Tappable macro breakdowns, a seven-day meal streak above Edit goal and read-only Health Connect steps on Day.
- Three bundled Indian food datasets: 128 [Katori recipe preparations](https://getkatori.com/data), 636 usable [Indian Packaged Foods records](https://data.mendeley.com/datasets/rhswn9z9xr/1), and 6,580 [PackSense India product records from Open Food Facts](https://huggingface.co/datasets/PackSense/packsense-india).

### Changed

- Room database version 3 adds a recipe table and preserves existing profiles and diary entries during upgrades.
- Food search shows catalog matches first and adds online results after a pause. Barcode lookup stays separate.
- The APK uses Android version code 2. In-app version displays as 1.1.0.

## 2026-12-15

1. Empty checkout. Compared eight products before implementation. Android Studio was installed but the configured SDK was missing. Configured an Android 15 test device. Fixed a duplicated SDK path in the generated device config. The first assembleDebug passed.
2. Four JVM tests and the Room history test passed. The Compose test timed out on the dashboard after logging food. Lint flagged the drive separator. JaCoCo read too many build directories. Escaped the SDK path, isolated the debug Kotlin class directory and execution file, moved feedback out of the form overlay and added a separate state assertion before navigating. Kept the expected 2,001 kcal.
3. Unit and device tests passed. JaCoCo reported domain 11/11 and data 30/33 lines. Lint had no errors. Added backup exclusions, an icon and expanded UI coverage.
4. Windows locked a generated JAR during clean. Three of four device tests passed. Settings timed out after saving. Added intermediate selection checks and stopped Gradle daemons before clean. The live oats query returned HTTP 200 and 20 products on the host.
5. Moving just the output folder across drives broke KSP relative paths. Keeping source and generated code on one volume fixed the build.
6. The staged build passed compilation, unit tests and lint. The emulator showed the Dark theme chip at y=744 on a 640 px screen. Nested horizontal scrolling prevented the test from bringing the control into view. Changed option rows to wrap on narrow displays and kept the selection checks.
7. All four JVM tests and four Android 15 device tests passed. Lint reported only 20 dependency update notices. Coverage passed both package thresholds.
8. Added Google Code Scanner and manual numeric lookup. Five JVM and four emulator tests passed with lint. Real camera scanning remains unverified on the AOSP emulator.
9. On-device CSV export and meal streaks passed seven unit tests and four device tests. No lint errors.
10. Added opt-in WorkManager summaries and an AppWidget. Nine unit tests and four device tests passed. Real weekly delivery and launcher placement are manual checks.
11. Health Connect conversion tests brought the unit suite to ten. All ten and four device tests passed. Lint flagged the launcher's background as potential activity overdraw. The widget is hosted outside the activity, so the layout documents why its background stays.
12. Added a production launch test, optional public product query and on-device step assertion. The first live command split the dotted Gradle property in PowerShell. Quoted it in CODE_GUIDE.md and reran from clean.
13. The clean build, unit tests, lint and four Android tests passed. The new production launch test opened the app, then the old search endpoint returned HTTP 503 on Android and on the host. It served an account-only page. Verified that the public search API returned HTTP 200 and a hits array. Switched Retrofit to that endpoint with q and an explicit JSON mapping. Kept the same live assertion.
14. Clean build succeeded with all 94 tasks executed. Ten JVM tests and five Android 15 tests passed with live lookup enabled. JaCoCo measured 11/11 domain lines (100%) and 34/37 data lines (91.9%). Android lint reported zero errors and 21 version-update warnings.
15. Changed the onboarding label to Gender and replaced the original fixed adjustment with a dated goal planner. Added a custom daily or today-only limit, Edit goal shortcut, dashboard progress ring, new navigation artwork and macro bars. Version 2 adds nullable profile columns to preserve existing records. Updated the gain test because Gain now needs an amount and duration. Four pounds over 56 days rounds to 249 kcal/day. All 11 unit tests passed. JaCoCo measured 13/13 domain and 39/47 data lines. Lint reported 0 errors and 21 dependency updates.
16. Installed the update in place on the visible Android 15 emulator. All six instrumented tests passed, including the new personal plan flow. Verified the saved profile and redesigned dashboard after relaunch.
17. Replaced change amount with target weight. The form derives the signed difference and rejects the wrong direction. Updated tests to enter final weights in kg and lb, verify rejection and confirm that 78 kg persists after reopening. All 11 unit and 6 device tests passed. Lint passed. Refreshed the visible emulator.
18. Added separate Search, Camera and Barcode controls, with an in-memory photo preview and typed barcode fallback. All 11 unit and 6 device tests passed, including the action visibility check. Camera capture and physical barcode scanning still require device verification.
19. Standardized build instructions across operating systems and excluded workstation scripts, credentials, signing material, generated packages and diary exports from version control.
20. Added optional read-only Health Connect active energy on Day, with a workout estimate fallback. The food budget stays unchanged. All 12 unit tests and 6 emulator tests passed. The synced reading was tested with a simulated provider. Live wearable data still needs verification.
21. Published the signed Android APK on GitHub Releases as v1.0.0. The build used assembleRelease and the standard test task after Gradle reported that testReleaseUnitTest was unavailable. Twelve unit tests and release lint passed. Verified APK alignment, v2 and v3 signatures, Android 8.0 minimum, and the SHA-256 hash of an anonymous download. Added a direct download link and installation instructions.
22. Added offline search for 128 Indian recipe preparations and 645 packaged-food records. Preserved Open Food Facts text search and barcode lookup. The debug build, 13 unit tests, 6 emulator tests and Android lint passed. Lint reported 0 errors and 21 warnings.
23. Made Indian foods the default search with catalog suggestions as you type and optional online lookup scoped to products sold in India. Added the PackSense snapshot with 6,580 eligible product rows. Removed nine malformed rows from the earlier packaged-food table. The debug build, 14 unit tests, 6 emulator tests and lint passed. Lint reported no errors and 21 warnings. The public Maggi endpoint check returned 12 complete records.
24. Moved food search into a full-screen window with a pinned field and scrollable combined results. Catalog matches appear before paced online requests. The first device run tried to scroll the fixed input; corrected the test to assert visibility and type directly. All 14 unit tests and 6 emulator tests passed. Debug build and lint passed.
25. Added detailed portion previews, reusable custom food creation, persisted ingredient recipes, macro breakdowns, a seven-day meal strip and read-only Health Connect steps. Built and installed on the emulator without clearing the diary. The debug build, 16 unit tests, 7 Android tests and lint passed. Live step syncing still needs a device with Health Connect step records.
26. The 1.1.0 release build and 16 unit tests passed from the public checkout. Verified version code 2, Android 8.0 minimum, alignment and the same signing certificate as v1.0.0.
