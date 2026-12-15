# Design choices

- **Compose and MVVM.** An activity with XML views could update labels by hand. Here a Kotlin value describes the whole day. Compose redraws what changes. A ViewModel keeps the selected date through rotation.
- **Room.** Preferences work for settings. A database also handles ordered history and atomic inserts. Room checks queries during compilation. One table holds diary events with a kind tag. Separate tables would enforce stronger constraints as the app grows.
- **Hilt.** A manual factory would work at this size. Hilt creates the shared DAO and API client and wires the activity. Tests can still construct a repository directly.
- **Open Food Facts.** USDA requires a key. Open Food Facts allows keyless product search. Only an explicit search sends a request. Its [API limits](https://openfoodfacts.github.io/documentation/docs/Product-Opener/api/) discourage searching on each keystroke. Drop incomplete records instead of treating unknown nutrients as zero.
- **Energy.** Use four activity assumptions (1.2, 1.375, 1.55, 1.725). Use the selected change and duration to estimate a daily adjustment, capped at 500 kcal in either direction. A personal limit overrides this for today or every day. Allocate 25%, 50%, 25% to protein, carbs and fat. These are simple product defaults. The form blocks targets below 1200 as an input limit. It cannot assess individual suitability. Workouts stay separate because the activity multiplier already includes movement.
- **Units and dates.** Store kg, cm and ISO calendar dates. Imperial mode converts height and body weight. Keep food in grams and water in ml. Weight history does not silently overwrite profile weight. Vico plots readings in order, with equal spacing.
- **Privacy.** Disable Android cloud backup. No analytics, accounts or health logging. The on-device database relies on Android app isolation. Search is optional and shares the typed text and normal connection metadata.
- **Scope.** Validate the MVP before adding scanning, Health Connect, reminders, widgets, exports and streaks. Do not ask for unused permissions.

## After MVP verification

- Use the Google Code Scanner interface to ML Kit to avoid an in-app camera permission. Typed barcode entry works without Google Play services.
- Keep Health Connect manual. The user chooses the date, time and record. A read-only report avoids duplicating imported exercise in the diary. Health Connect may share submitted records with other authorized apps.
- Use the Downloads folder on Android 10+ to avoid a cloud file picker. Warn about plain text. Calculate streaks directly from meals so deleting a row corrects the streak.
- WorkManager can deliver weekly summaries despite restarts. It may delay delivery. The home widget has its own background because the launcher hosts it outside the activity.

The legacy search page intermittently required an account. Use the [public Search-a-licious API](https://openfoodfacts.github.io/search-a-licious/users/ref-openapi/) for product text. Barcode lookups use the product endpoint. Both requests only include the product identifier or query and fixed API parameters.

## Personal targets

The 7,700 kcal/kg approximation is a planning shortcut. [NIH discussion of energy balance](https://www.ncbi.nlm.nih.gov/sites/books/NBK278991/) explains why simple linear rules cannot predict individual outcomes. The 500 kcal cap and input limits are product constraints. They do not establish medical suitability. The plan applies until the target date. A daily override is either ongoing or for today only. Saving a new override replaces the previous one.
