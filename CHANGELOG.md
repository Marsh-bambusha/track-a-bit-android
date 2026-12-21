# Changelog

## 1.4.0 — 2026-12-21

### Added

- Scan products offline using 431,404 USDA FoodData Central barcode records and 22,016 PackSense India records.

### Changed

- Online food search now handles products with multiple brand names.
- Drive backup and restore show progress and explain connection failures. Read requests can recover from interrupted connections. Drive remains limited to approved test users.
- Barcode lookup checks your saved foods first, then offline catalogs and worldwide Open Food Facts results. It recognizes equivalent zero-padded barcodes.
- Review incomplete or all-zero nutrition values against the package label before logging a product.

## 1.3.0 — 2026-12-19

### Added

- Save a JSON backup from Profile and restore it on another phone. Backups include goals, settings, diary entries, custom foods and recipes.
- Choose Light, Dark or System default on Welcome and change it later in Profile.
- Start offline with Skip or import a backup before setup. Google sign-in and Drive backups are pending setup. Use local files for now.

### Changed

- Welcome actions are stacked vertically. Existing users still open directly to Day.
- Restore checks the file version and asks before replacing your diary. If a database write fails, the previous diary stays intact.
- Backups preserve the weekly reminder preference. Android notification permission stays specific to each device.

## 1.2.0 — 2026-12-19

### Added

- Paste a recipe or import a photo, PDF or text file. Review ingredient amounts and servings before saving.
- Explore daily and weekly nutrition in one chart. See saturated fat, cholesterol, sodium, fiber and sugars when available.
- Edit scanned foods, create a product for an unknown barcode or scan again.
- Search by voice on supported devices, select several foods at once and reuse recent meals.

### Changed

- Day shows steps and calories burned side by side with one Health Connect control.
- Food search now matches the green app theme and groups results under All, My Foods, Meals and Recipes.
- Saved product edits apply to future logs. Previous diary entries keep their original nutrition.

## 1.1.0

### Added

- Search Indian catalogs and Open Food Facts in one full-screen window.
- Preview portion nutrition, save custom foods for reuse and log fractional servings of ingredient-based recipes.
- Open macro breakdowns on Day, see a seven-day meal streak and connect Health Connect to read steps.
- Search 128 [Katori recipe preparations](https://getkatori.com/data), 636 usable [Indian Packaged Foods records](https://data.mendeley.com/datasets/rhswn9z9xr/1), and 6,580 [PackSense India product records from Open Food Facts](https://huggingface.co/datasets/PackSense/packsense-india).

### Changed

- Catalog matches appear while you type. Online matches join the list after a short pause.
- Updating to 1.1.0 preserves your profile and diary and adds a saved recipe library.

## 1.0.0 — 2026-12-15

### Added

- Track meals, hydration, workouts, steps and weigh-ins in an on-device diary.
- Set a target weight and date, preview a calorie estimate and choose your own calorie limit for today or every day.
- Search products, scan or type barcodes, and use a camera photo as a reference while logging.
- Connect Health Connect for active calories and selected activity records.
- See meal streaks, export the diary to CSV, add a home-screen widget and opt in to weekly summaries.

### Changed

- Updated the dashboard and navigation to make calorie goals and meal logging easier to find.
- Published a signed APK for direct installation from GitHub.
