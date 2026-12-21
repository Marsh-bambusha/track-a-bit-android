# Track a Bit

> Energy estimates are approximate and are not medical advice.

**[Download Track-a-Bit.apk v1.3.0](https://github.com/Marsh-bambusha/track-a-bit-android/releases/download/v1.3.0/Track-a-Bit.apk)** · Latest release

On Android 8.0 or newer, open this page on your phone, tap the download link, open **Track-a-Bit.apk** and choose **Install**. No GitHub account or development tools are required.

Install over the previous GitHub release to keep your diary. If you use a debug build, save a JSON backup before uninstalling. Removing the app erases its diary.

**First launch** — Choose **Skip** to start offline or **Import a backup file** to restore a diary. Google sign-in and Drive backups are pending setup in v1.3.0. Use local files for now.

An offline-first Android app for tracking meals, daily calorie targets, hydration, workouts and weight trends. Built with Kotlin, Jetpack Compose, Material 3 and Room.

## Features

*Health Connect step sync, wearable data, camera capture, and physical barcode scanning are being tested on real devices.*

- **Day (dashboard)** — See steps and calories burned side by side. Tap any macro to compare daily and weekly nutrient totals. Track calories remaining, water intake and your seven-day meal streak.
- **Goal planner** — Set a target weight and date, review an estimate or choose a personal limit for today or every day.
- **Food diary** — Search Indian catalogs and Open Food Facts in one window, preview the macros for a weighed portion, and save custom foods for reuse. Use voice search where available, select multiple foods or repeat a recent meal. Scan or type a barcode to edit a match or create a missing product. Camera remains available for manual entry.
- **Recipes** — Start from scratch, paste a recipe or import a photo, PDF or text file. Review ingredient matches and amounts, set batch servings and log the fraction you ate.
- **Move** — Log workouts and steps, read or send selected data with Health Connect, and chart weigh-ins in the **Weight** tab.
- **Backup and restore** — In Profile, choose **Back up to a file** to save your profile, goals, settings, diary, saved foods and recipes. Review the confirmation before replacing your current data.
- **Appearance** — Preview Light, Dark or System default on Welcome. Change your choice later in Profile.
- **Extras** — Add a home-screen widget, enable weekly summaries or export diary entries to CSV.

## Build from source

Open the project in Android Studio. Install Android SDK Platform 37, Build Tools 36.0.0 and Platform Tools using SDK Manager. Select JDK 21 for Gradle and sync the project. Start an emulator or connect an Android 8.0 or newer device, then choose **Run**.

The included Gradle wrapper also supports command-line builds from the project root.

| Task | macOS and Linux | Windows PowerShell |
|---|---|---|
| Build debug APK | `./gradlew assembleDebug` | `.\gradlew.bat assembleDebug` |
| Install on a device | `./gradlew installDebug` | `.\gradlew.bat installDebug` |
| Unit tests and coverage | `./gradlew test coverage` | `.\gradlew.bat test coverage` |
| Android tests | `./gradlew connectedAndroidTest` | `.\gradlew.bat connectedAndroidTest` |
| Android lint | `./gradlew lint` | `.\gradlew.bat lint` |

The debug APK is generated in `app/build/outputs/apk/debug/`. Android tests require a running device or emulator.

## Privacy and integrations

The diary is stored on your phone. JSON backups are unencrypted and limited to 8 MiB. Keep them private. CSV exports cannot restore a diary. The optional Drive integration requests access only to the app data folder and has no automatic sync. Online product lookup sends the search text or barcode to [Open Food Facts](https://world.openfoodfacts.org/) (ODbL). No API key is required. Barcode scanning uses Google Play services. Camera previews stay in memory and do not estimate nutrition. Recipe text recognition runs on the device. Voice search uses your Android speech provider.

On Day, tap **Connect** in Health Connect to request read-only access to steps and active calories. On Move, **Connect health data** requires read and write access for steps, workouts and weight before enabling Health Connect actions.

- **Reads** — Day shows active calories burned for the selected date when a compatible fitness app has written that data to Health Connect. Day refreshes while visible and offers a manual sync. Without a reading it shows a workout estimate. The food allowance stays unchanged. Day also shows the Health Connect step total for that date when access and records are available. On Move, **Read selected day** shows total steps, workout sessions and weight readings for the selected date.
- **Writes** — On Move, tap **Send** on a selected diary entry to write a step count, workout session or weight reading to Health Connect.

Other authorized apps may read submitted records.

CSV exports are unencrypted and should be handled as private data. Energy estimates are approximate and are not medical advice.

## Data sources

- [Katori recipe preparations (128 items)](https://getkatori.com/data) — License: CC BY 4.0
- [Indian Packaged Foods (636 usable records)](https://data.mendeley.com/datasets/rhswn9z9xr/1) — License: CC BY 4.0
- [PackSense India product records (6,580 rows from Open Food Facts)](https://huggingface.co/datasets/PackSense/packsense-india) — License: Open Database License (ODbL 1.0)

### Barcode lookup on main

The scanner checks saved foods, then the offline indexes below. When needed it tries the worldwide Open Food Facts product and search APIs. Only an exact barcode match or its zero-padded equivalent is accepted from search. Check the package label before logging. These additions are not in the v1.3.0 APK.

- [USDA FoodData Central, Branded Foods](https://fdc.nal.usda.gov/download-datasets) — 431,404 codes, mostly US products. Public domain. Build the index with Python 3.11+ using `python tools/build_usda.py FoodData_Central_branded_food_csv_2026-10-29.zip`.
- [PackSense India](https://huggingface.co/datasets/PackSense/packsense-india) — 22,016 barcode rows, separate from the name search catalog. Adapted from [Open Food Facts](https://world.openfoodfacts.org/) under [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/). The adapted index is available in `app/src/main/assets/india-barcodes.tsv` under the same license.

## Architecture

```mermaid
flowchart LR
  UI[Compose] -->|events| VM[DiaryModel]
  VM --> R[Repository]
  R --> DB[(Room)]
  R -->|optional search| OFF[Open Food Facts]
  DB -->|Flow| VM
  VM -->|daily state| UI
  VM --> E[Energy]
```

## Documentation

[Code guide](CODE_GUIDE.md) · [Architecture](ARCHITECTURE.md) · [Design decisions](DECISIONS.md) · [Feature research](FEATURES.md) · [Changelog](CHANGELOG.md)
