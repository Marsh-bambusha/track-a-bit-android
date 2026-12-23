# Track a Bit · interview guide

**My 20-second explanation.** I built an Android diary that works offline. I save each serving in Room. When a row changes, the dashboard recalculates from the saved rows. Product searches and barcode lookups use Open Food Facts. The user can type a food manually instead.

Start with the banana example. Then open the files in the order shown. The glossary explains the Android terms.

## Data flow walkthrough

1. On Profile, choose male, 30 years, 180 cm, 80 kg, low activity and maintain. Tap Save profile. The estimate is 1,780 × 1.2 = 2,136 kcal.
2. On Food, select Breakfast and Manual. Enter Banana and 150 g. Use sample values per 100 g of 90 kcal, 1 g protein, 22 g carbs and 0.3 g fat. These are test inputs.
3. Tap **Log and save food**. The log helper in Logging.kt sets the selected day and meal. It leaves the nutrient values per 100 g.
4. DiaryModel.add starts a coroutine. Repository.record multiplies each value by 150 ÷ 100. The portion has 135 kcal, 1.5 g protein, 33 g carbs and 0.45 g fat.
5. DiaryDao.add inserts two rows together. Food stores the portion. Recipe stores the reusable 100 g definition. Room assigns separate IDs.
6. Room runs the history query again. The repository exposes the updated list. DiaryModel combines it with the profile and date. Day ignores Recipe rows, so the banana counts once.
7. Tap Day. Compose reads the latest state. Dashboard shows **2,001 kcal left** on an otherwise empty day. Removing the serving restores 2,136. The saved definition remains available.

## Package and file map

All production Kotlin paths below start at `app/src/main/java/dev/track/`. Each heading gives the remaining path. A package groups related Kotlin files. Read “uses” as a direct dependency and “used by” in the opposite direction. A function that draws a screen returns Unit unless stated otherwise. Pure calculations return values without changing storage.

| Package and path | Layer | Responsibility |
|---|---|---|
| dev.track · `.` | UI, ViewModel, DI | Render tabs, hold state and construct dependencies |
| dev.track.domain · `domain/` | Domain | Calculate energy and nutrients with plain Kotlin |
| dev.track.data · `data/` | Data | Read and write Room rows and query products |
| dev.track under test and androidTest | Utility | Verify rules on the computer and interactions on Android |

### MainActivity.kt · UI · Start the app and show the selected day

Uses DiaryModel.kt, Logging.kt, Storage.kt and Energy.kt. Android opens it through AndroidManifest.xml. Logging.kt reuses its controls. DeviceTest.kt renders Diary directly.

- **MainActivity.onCreate** receives saved Android state. It installs Compose, obtains the Hilt ViewModel and observes Day while visible. It waits for the first value.
- **Diary** takes Day, DiaryModel and an optional BackupModel. It chooses the theme and shows first-run choices, onboarding or five tabs. Previous and Next change the date. Tapping the date selects today. It also displays temporary save messages.
- **field** takes a label and initial text. It draws a text box and returns editable state limited to 100 characters. **Choices** takes options, index and callback. It draws a row that wraps on narrow screens and sends the tapped index back.
- **Title** draws heading text. **pretty** turns a Double into text with at most one decimal. It leaves the stored number alone.
- **ProfileForm** takes an optional Profile and save callback. It lives in Plan.kt and edits form fields and converts units. It accepts ages 18–100, heights 100–250 cm, weights 30–400 kg and water goals 1–10,000 ml. It previews the estimate and only submits supported values.
- **Dashboard** takes Day, Profile and model. It draws energy, macros, water and daily rows. Water buttons add 250 or 500 ml. Remove deletes one row.

### Logging.kt · UI · Enter food, movement and weight

Uses MainActivity.kt controls, DiaryModel.kt, Energy.kt, Storage.kt and Vico. Called by Diary in MainActivity.kt and exercised through DeviceTest.kt.

- **Food** takes Day and model. It shows manual, search and saved modes. Search sends the product query or barcode. Its **log** helper takes an Entry and a custom flag. It resets the ID and submits the selected date, meal and grams. Manual entries also create a reusable food.
- **Exercise** takes Day, Profile and model. It accepts a name, 1–1,440 minutes and a choice of 3, 5 or 8 MET. Saving adds an estimated burn to history. It never increases the food budget.
- **Weights** takes the same inputs. It saves a reading in kg. At two readings it plots oldest to newest. The list below gives exact dates. **weightLabel** takes kg and profile and returns formatted kg or lb text.

### DiaryModel.kt · ViewModel · Turn streams into screen state

Uses Repository.kt, Storage.kt and Energy.kt. Used by MainActivity.kt, Logging.kt and both test files.

- **Day** takes a nullable profile, all rows and one date. It returns filtered rows, nutrients eaten, water and remaining kcal. A missing profile means the user is choosing a login option or completing onboarding. **Results** carries product rows and a message.
- **DiaryModel** takes a Repository. Its **day** StateFlow starts at null. While observed it combines profile, history and date. It stops collecting five seconds after the last observer leaves.
- **select** sets a date in memory. **search** takes text, cancels an older job, then publishes loading, matches, empty or error through searchState.
- **save**, **add** and **remove** take a profile, entry with optional custom flag, or entry respectively. They return Unit. **write** runs the supplied operation and emits feedback. Cancellation propagates so closing a screen does not look like a failed save.

### domain/Energy.kt · Domain · Calculate estimates

Uses Kotlin math. Used by Storage.kt, Repository.kt, both UI files, DiaryModel.kt and DiaryTest.kt.

- **Nutrition** holds kcal and three gram values. **times** takes a multiplier and **plus** takes another Nutrition. Both return new values. **valid** returns whether 100 g has 0–1,000 kcal and 0–100 g of each macro.
- **kg** and **cm** take a number and imperial flag. Pounds multiply by 0.45359237. Inches multiply by 2.54. Metric inputs pass through.
- **bmr** takes kg, cm, age and a male flag. Mifflin–St Jeor gives 10 × kg + 6.25 × cm − 5 × years. Add 5 for male or subtract 161 for female. Unsupported inputs throw IllegalArgumentException.
- **targets** takes BMR, activity factor and calorie adjustment. Multiply by 1.2, 1.375, 1.55 or 1.725. Add the signed adjustment from the plan. Round once. Return Nutrition with 25% protein, 50% carbs and 25% fat by energy. Divide the first two shares by 4 and fat by 9 to get grams.
- **burned** returns estimated kcal from MET × 3.5 × kg × minutes ÷ 200.

### data/Storage.kt · Data · Define the Room database

Uses Room, Flow and Energy.kt. Used by Tracker.kt, Repository.kt, DiaryModel.kt, both UI files and both test files.

- **Profile** holds the form inputs in metric units and settings at ID 1. **goal** returns Nutrition from bmr and targets.
- **Entry** holds day, kind, name, amount, nutrients, meal, energy and ID. Amount means g for Food or Recipe, ml for Water, minutes for Workout and kg for Weight and a count for Steps. Embedded nutrients become columns in the same row.
- **DiaryDao.profile** and **history** take no arguments. They return streams of the optional profile and all entries ordered by date then ID, newest first.
- **save** inserts or updates a Profile. **add** inserts one or more entries. **remove** deletes by entry ID. These suspend functions return Unit and change the database.
- **DiaryDb.diary** returns a DAO for schema version 6. Room generates the database and DAO implementations.

### data/Repository.kt · Data · Coordinate storage and product lookup

Uses Storage.kt, Energy.kt, Retrofit and Gson. Used by Tracker.kt, DiaryModel.kt and both test files.

- **FoodApi.search** takes text and requests up to 20 products from search.openfoodfacts.org/search. It sends q and maps the JSON hits array to products. Numeric lookups use world.openfoodfacts.org instead. **Response** holds the optional list. **Product** holds a name and optional **Facts**, which maps four per-100-g JSON numbers. These classes only hold values.
- **Repository** takes a DAO and API. It exposes profile and history unchanged. **save** and **remove** forward writes to Room and return Unit.
- **record** takes an Entry and optional custom flag. It writes non-food rows directly. It checks grams and nutrition before scaling food. A custom food saves the original definition alongside the portion.
- **search** trims text and returns a Result containing usable entries or a failure. It skips incomplete products. It rethrows cancellation and never writes search results to Room.

### Tracker.kt · DI · Build shared services

Uses Storage.kt and Repository.kt. AndroidManifest.xml names Tracker. Hilt supplies the objects to Repository and ultimately MainActivity.

- **Tracker** is the Application that starts Hilt. **Wiring** is its module. **diary** takes Application and opens diary.db to return a shared DAO. **api** takes no arguments and creates one FoodApi with an identifying HTTP header. Construction sends no request.


## Build, resources and tests

| Path | Layer and purpose | Inputs, output and dependencies |
|---|---|---|
| `settings.gradle` | Utility · declare app and repositories | Gradle reads it to find app/build.gradle and libraries |
| `gradle.properties` | Utility · configure Gradle | Sets AndroidX, worker count and JVM memory for builds |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties` | Utility · run a fixed Gradle version | Scripts pass tasks to the JAR. It reads the distribution URL, caches Gradle and runs the build |
| `app/build.gradle` | Utility · build the APK and tests | Reads plugin versions, SDK levels and dependencies. KSP generates Room and Hilt code. coverage reads debug test execution data and compiled classes to write HTML and XML |
| `app/src/main/AndroidManifest.xml` | Utility · register Android components | Android reads internet, notification and Health Connect permissions, Tracker, MainActivity, icon and backup rules |
| `app/src/main/res/xml/backup.xml` | Utility · exclude database and private preference transfers | Android reads these exclusions through the manifest on Android 12+ |
| `app/src/main/res/drawable/diary.xml` | UI · launcher artwork | Android renders vector paths from the manifest icon |
| `app/src/test/java/dev/track/DiaryTest.kt` | Utility · unit tests | JUnit 5 runs estimates, search, saves and dashboard. repository builds a mock DAO and API. Tests call Energy, Repository and DiaryModel and check results, writes and state changes |
| `app/src/androidTest/java/dev/track/DeviceTest.kt` | Utility · Android tests | ComposeTestRule drives Diary with a real model and temporary Room database. input, tap, tab and waitFor operate controls. startDiary seeds a profile. close cancels work and closes Room. Tests return Unit or fail an assertion |

README links the project overview, FEATURES compares products, DECISIONS explains defaults, ARCHITECTURE maps the layers and CHANGELOG records tests. AGENTS.md asks future contributors to update this guide alongside code. The guide is maintained manually.

## How to run and test

**On a phone** — [Download the signed APK](https://github.com/Marsh-bambusha/track-a-bit-android/releases/latest/download/Track-a-Bit.apk) from GitHub Releases. Open the file on Android 8.0 or newer and tap Install. The APK is the app installer. The source archives are for developers.

**Release signing** — The release certificate identifies the signer. Android requires compatible signing keys for updates. A debug install uses another key. Uninstalling it deletes saved data. Export any records you want to keep first. The app does not import CSV files. Keep release keys outside version control and use the same release key and a higher version code for each update.

Follow the README setup, start a device in Android Studio and run these commands in PowerShell from the project root. On macOS or Linux replace .\gradlew.bat with ./gradlew.

```powershell
.\gradlew.bat clean assembleDebug
.\gradlew.bat test
.\gradlew.bat coverage
.\gradlew.bat connectedAndroidTest
.\gradlew.bat lint
.\gradlew.bat installDebug
```

- **assembleDebug** produces app/build/outputs/apk/debug/app-debug.apk. **installDebug** copies it to a device. Open Track a Bit from the launcher.
- **test** runs DiaryTest. estimates checks both formula offsets, low weight rejection, unit conversion, MET energy and macro totals. search checks incomplete data, missing results, a good result and network failure. saves checks portion scaling and DAO calls. dashboard watches the initial, updated and previous day states.
- **coverage** measures executable lines of domain and data Kotlin classes with debug unit tests. Open app/build/reports/jacoco/coverage/html/index.html. Divide covered lines by covered plus missed. Check each package against 70%. Device tests are separate.
- **connectedAndroidTest** needs a running device. history checks ordering and deletion. onboardingAndFood exercises the banana example. movementAndWater checks water, workout, date navigation and chart creation. lookupAndSettings checks a simulated product response, removal, theme, units and goal changes.
- **lint** checks Android code, resources and configuration. Open app/build/reports/lint-results-debug.html. Other reports are under app/build/reports/tests and app/build/reports/androidTests.

## Glossary

- **kcal** means a food calorie. **kJ** means kilojoules, another energy unit.
- **BMR** means basal metabolic rate. It estimates daily energy at rest.
- **Mifflin–St Jeor** is the equation that estimates BMR from weight, height, age and sex.
- **TDEE** means total daily energy expenditure. Here it is BMR times the activity factor.
- **Activity factor** estimates typical movement. **Goal adjustment** changes that estimate for loss, maintenance or gain.
- **Macros** are macronutrients. Protein and carbohydrates (carbs) contribute about 4 kcal per gram. Fat contributes about 9.
- **MET** means metabolic equivalent of task. It compares an activity's energy use with rest.
- **Serving** is the amount eaten. The app scales a 100 g reference to that amount.
- **Metric** uses kilograms (kg), grams (g), centimetres (cm) and millilitres (ml). **Imperial** here uses pounds (lb) and inches (in) for body measurements.
- **ISO date** means year-month-day, such as 2026-12-15. This format sorts in calendar order.
- **UI** means user interface. **Activity** is the Android window host.
- **Compose** is Android's Kotlin UI toolkit. A **composable** describes part of a screen. **Recomposition** reruns affected UI code when state changes.
- **Material 3** supplies components and theme colors. **Vico** draws the weight chart.
- **MVVM** means Model, View, ViewModel. The model supplies data and rules, the view draws them and the ViewModel prepares state.
- **Unidirectional flow** means taps go to the model and updated state comes back to the UI.
- **Coroutine** is work that can pause. A **suspend function** can wait without blocking a thread. **viewModelScope** cancels its work when the ViewModel is cleared.
- **Flow** delivers values over time. **StateFlow** keeps the latest value. **SharedFlow** broadcasts messages to listeners. **combine** builds a value from the latest inputs.
- **Repository** is the single place the model asks for stored or remote data.
- **Room** generates database access code over SQLite, an on-device database. An **entity** describes a table. A **primary key** identifies one row.
- **DAO** means data access object. It defines database operations. **Upsert** inserts a new row or updates one with the same key.
- **DI** means dependency injection. Objects receive their helpers from outside. **Hilt** automates that wiring. A **Hilt module** tells it how to create dependencies. **Singleton** means one shared instance per component.
- **API** means an interface another program can call. **HTTP** carries web requests. **JSON** represents structured text. **Retrofit** maps Kotlin calls to requests, **OkHttp** sends them and **Gson** reads the JSON.
- **Open Food Facts** is a community product catalogue. **ODbL** is its open database license.
- **SDK** is a set of development tools. **API level** identifies Android platform features. **APK** is the installable package. **AVD** is a virtual Android device.
- **JDK** supplies Java build tools. The **JVM** runs compiled Java and Kotlin on a computer. **Gradle** builds the app. **KSP** lets libraries generate Kotlin code at build time.
- **JUnit** runs tests. **MockK** imitates collaborators. **Turbine** checks Flow emissions. **ComposeTestRule** launches a UI and lets tests interact with it.
- **JaCoCo** counts code reached by tests. **Lint** finds potential problems without running the app.

## Common interview questions

1. **What did you build?** I built a daily diary that tracks meals, water, workouts and weight. I can use it offline.
2. **Why Room?** I wanted saved rows to drive the screen. Room also checks my database queries during the build.
3. **Why use a ViewModel?** I keep the date and daily totals outside the activity. I can test them without drawing a screen.
4. **How do you avoid counting a banana twice?** I store the reusable food separately and sum only Food rows.
5. **How do you calculate the goal?** I estimate resting energy, multiply by usual activity, then adjust for the chosen goal.
6. **Why keep workout calories separate?** My activity factor already accounts for movement. Adding workouts again could count some activity twice.
7. **What if search fails?** I show a message and leave manual entry available. Existing meals stay in Room.
8. **Why inject dependencies?** I can give the same repository a real API on the phone and a fake one during tests.
9. **How do you test the dashboard?** I feed it a new list, check the remaining calories, then change the date and check that the old meal disappears.
10. **What would you improve first?** I would query one day at a time. Right now a single new glass of water makes Room return the full history.

## Known limitations and next steps

- Search depends on external data. The main UI test uses a predictable response. LaunchTest also supports a live query. Check real products separately.
- The app reads all rows. Large histories need date queries, indexes and scrolling lists that render visible items only.
- The chart spaces readings equally. A week-long gap looks like a day. Weight logs do not change profile weight.
- The app uses simplified estimates and adult input limits. It cannot personalize clinical nutrition goals. Food and water remain metric.
- Saved definitions have no edit screen. Remove and re-enter an incorrect diary row. Navigation away from a form can discard unsaved fields.
- Keep testing upgrades from the previous Room schema. A migration updates existing tables without losing the diary.




## Barcode lookup

In Logging.kt, Food opens Google Code Scanner, a Google Play services interface to ML Kit (a machine learning library). The scanner returns a code or cancels. The app accepts only 8–14 digits from the scanner. Camera frames stay out of the repository. Google Play services may need a component download.

DiaryModel.search accepts digits typed into Barcode number too. In data/Repository.kt, Repository.search routes numeric codes to FoodApi.lookup. It sends the digits to Open Food Facts and gets a Lookup object with one optional Product. The same nutrient checks apply. DiaryTest.barcode uses a fake product and checks that text search was never called. Physical scanning needs a compatible camera and Google Play services.

### Export.kt · Utility and UI · Save a CSV copy

MainActivity.kt calls **ExportButton** with Room history from Storage.kt. It starts a coroutine on tap and displays the resulting path or error. **exportDiary** takes Context and entries and writes a file on the device on an IO thread. On Android 10+ the file appears in Downloads. Older devices use app-specific external storage. Anyone with file access may read this unencrypted copy.

**csv** maps entries to comma-separated values (CSV), one row per event with units. It skips reusable definitions. **quote** escapes quotation marks and prefixes formula-like names to prevent spreadsheet execution. DiaryTest.export verifies escaping, units and filtering.

### Streaks

Dashboard calls **streak** in DiaryModel.kt with history and the selected day. It returns the number of consecutive days ending on that date with at least one Food row. It stops at the first gap. DiaryTest.mealStreak checks duplicates, missing dates and saved recipes. No separate counter is stored.

### Updates.kt · UI and utility · Home screen and weekly reports

Uses DiaryModel.kt, Storage.kt, MainActivity.kt and Tracker.kt. MainActivity and AndroidManifest.xml call into it. DiaryTest.widget and week test the text and date boundaries.

- **Services.diary** exposes the shared DAO through Hilt. The **dao** helper takes Android Context and retrieves it. **openDiary** builds a PendingIntent, an action Android can launch later.
- **TodayWidget.onUpdate** receives widget IDs and reads Room in the background. **render** takes Context and today's Day and updates installed widgets. **todayText** returns calories eaten and left. MainActivity refreshes it when state changes. Adding a widget makes these figures visible on the home screen.
- **weekly** takes history and today's date. It counts distinct meal dates and sums food calories for the previous seven full days. **SummaryWorker.doWork** reads Room, checks permission and posts a private notification. It returns a WorkManager result.
- **WeeklyOptions** takes the profile and a save callback. It asks for notification permission when needed and saves the preference. MainActivity observes the committed value. **scheduleWeekly** asks WorkManager to keep one recurring summary job or cancel it. WorkManager is Android's scheduler for persistent background tasks. Delivery time depends on the OS.
- `app/src/main/res/xml/widget.xml` is UI configuration referenced by the manifest. It asks Android for updates every 30 minutes. `app/src/main/res/layout/today.xml` is the UI template. The widget fills its text and tap action.

### Health.kt · UI and data · Exchange records with Health Connect

Health Connect is Android's on-device health data service. Other apps can access shared records if the user grants them permission. MainActivity calls HealthPanel on Move. AndroidManifest.xml registers the permission explanation. This code uses Entry from Storage.kt and Day and DiaryModel from DiaryModel.kt.

- **PrivacyActivity.onCreate** takes saved state and displays the data policy. **permissions** collects the read and write permissions for steps, exercise and weight.
- **HealthPanel** takes Day and model. It records steps in Room even without Health Connect. With permission it can read the chosen day or submit one selected row. Its **runAction** starts a coroutine and displays a message or error.
- **healthReport** takes a client and date. It returns text with aggregate steps, weights and workouts. The report stays in memory. It does not add imported records to Room or automatically send them back.
- **toHealth** takes an Entry and a calendar date and time with a time zone. It returns a manual Health Connect record. A weight is a point in time. A workout starts the recorded duration before the end time. Steps cover midnight to the chosen time. A stable client record ID identifies repeat submissions. DiaryTest.healthRecords checks all three conversions.
- Step rows use count as the amount. The diary shows them on Day. CSV uses count as the unit. Only send one step total per day. Different rows can overlap. A deletion in Room leaves the shared copy intact.

## Additional checks before release

Use a device with Play services to scan a real barcode. Try permission denial and approval with Health Connect. Check a write in the system app, then read that day. Health reports currently read one page of weights and sessions. Confirm a widget refresh after midnight and weekly delivery after seven days. Test export on Android 8 and Android 10+. Unit tests cover the transformations, not those platform integrations.

### app/src/androidTest/java/dev/track/LaunchTest.kt · Utility · Verify the real app starts

**LaunchTest.opensRealDiary** takes no arguments. The Android test runner opens MainActivity with Tracker, Hilt and the on-device database. It waits for the diary heading. With the optional live flag it calls Wiring.api and Repository.search with the fixed word oats. It fails if no complete matches arrive. It never uploads diary data or saves search results. DeviceTest.movementAndWater also checks on-device step logging.

Run the optional network check with an internet-connected emulator.

```powershell
.\gradlew.bat clean assembleDebug test coverage connectedAndroidTest lint --continue '-Pandroid.testInstrumentationRunnerArguments.live=true'
```

The normal command leaves live search off so it works without an external service. Run the APK in Android Studio for a visible session.

## Goal planning and dashboard files

### Plan.kt · UI · Build a personal goal

MainActivity calls **ProfileForm**. On Day tap Edit goal, or open Profile. Choose Lose or Gain and enter the weight you want to reach in kg or lb. The planner subtracts current weight from target weight. It rejects a gain target below or equal to current weight and a loss target above or equal to current weight. Reopening the form adds the stored signed change to the saved starting weight. Choose a duration or calendar deadline. The form shows the calculated weight difference, maintenance and an estimated daily limit. Maintain skips the weight and deadline inputs. **NumberBox** renders a labelled numeric field and passes edits to its callback. **Panel** wraps related controls in a rounded surface. Overview.kt uses Panel too.

Set my own replaces the estimate with a recurring or today-only amount. Save profile sends the new Profile to DiaryModel. Saving a new plan replaces the previous settings. A today-only limit reverts to the estimated plan tomorrow. A recurring custom limit remains until edited. The app keeps one current plan and has no archive of past limits.

### Overview.kt · UI · Display progress

MainActivity calls **Brand** for the logo and **NavGlyph** with a tab index to draw the navigation icons. Dashboard calls **EnergyOverview** with Day, Profile and an edit callback. It draws the calorie ring, consumed amount, remaining or excess and an Edit goal shortcut. **Macro** draws one nutrient bar using its label, grams eaten, target and color. These functions do not change storage.

### Plan calculations and persistence

Energy.kt adds **dailyChange**. Multiply signed kg by 7,700 and divide by days to the deadline. Round and limit the adjustment to ±500 kcal/day. This is a rough planning rule. Actual weight change varies and the app cannot promise a deadline. For example, 2 kg lost over 56 days gives −275 kcal/day. The estimate stays at the saved adjustment until the deadline. The app does not automatically recalculate using weigh-ins.

Storage.kt adds **DiaryDb.planMigration**. Tracker.kt registers it. It adds five optional columns without deleting version 1 diaries. Old adjustments remain active until a new plan is saved. **Profile.goal** now accepts a date and chooses the applicable custom limit, estimated plan or maintenance. Day passes its selected date, as does the dashboard. Nutrition targets follow the same budget.

DiaryTest.goalTimeline covers signed changes, caps, invalid durations and overrides. DeviceTest.personalPlan checks the shortcut, an invalid direction, a target of 78 kg from 80 kg over eight weeks, a one-day limit and reopening the form. lookupAndSettings now enters a target weight in pounds and a duration. onboardingAndFood checks the Gender label.

### Food actions

Logging.kt renders **FoodActions** above the meal choices. It receives the selected mode, preview status and a tap callback. Search opens product search. Camera launches Android's preview contract. The returned thumbnail stays in memory for manual entry and is discarded when the screen closes. It does not estimate calories or send the photo to a server. Barcode opens the Play services scanner and offers a numeric field for manual lookup. Plan.kt's **NumberBox** accepts a maximum length so up to 14 digits fit. **DiaryModel.clearResults** cancels pending requests and clears old matches when switching lookup modes. DeviceTest.lookupAndSettings checks that all three actions are visible.

### BurnTracker.kt · UI and data · Read active calories

Overview.kt calls **HealthConnectSummary** with the selected Day. It shows steps and calories burned side by side. Connect asks Android for the missing read permissions for both metrics. Move's six permissions stay separate. Health.kt explains the extra read in PrivacyActivity. AndroidManifest.xml declares READ_ACTIVE_CALORIES_BURNED.

**readBurned** takes a Health Connect client and date. It checks permission, then requests the active energy total from midnight to the next midnight in the device time zone. It converts the result to kcal. **BurnStatus** distinguishes access, empty results, successful reads, errors, startup and unavailable devices. **BurnReading.displayed** returns the rounded reading or Day.workoutKcal from DiaryModel.kt. A real zero stays zero. Missing data uses the sum of recorded workouts for that day only.

**Active calories** are energy spent on activity above resting needs. Workout estimates only cover entered sessions. The two figures can overlap, so the app uses one source at a time. The food allowance stays unchanged. The reading stays in memory. Sync rereads the selected day. Returning to the dashboard refreshes it. Today also refreshes once a minute while visible. No background access or calorie writes are requested.

DiaryTest.burnedCalories uses a simulated Health Connect client to check permission denial, missing data, a reading, zero and the unchanged food budget. DeviceTest.movementAndWater checks the workout fallback on an emulator without a connected source.

## Latest verification

The active calorie update passed 12 unit tests and 6 Android 15 emulator tests. Android lint passed. JaCoCo measured 13 of 13 domain lines (100%) and 39 of 47 data lines (83%). The earlier database upgrade preserved the saved profile. The live food query passed in an earlier run and was not repeated for this update.

To check the remaining integration, use a device with active energy records. Tap Connect on Day, allow read access and compare the total with Health Connect for the same date. Check that Sync refreshes the value without changing calories left. A physical wearable was not part of the automated tests.

## Combined food search

Food → Search opens a full-screen picker. Enter at least two characters. Try “dal makhani” for recipe variants or “Parle Hide Seek” for packaged foods. The keyboard stays below the pinned field and the results scroll underneath it. Catalog and Open Food Facts matches share one list. Tap a result, pick a meal and serving weight, then tap **Log serving**. The repository scales nutrients from 100 g to the amount eaten before inserting the diary row. Barcode lookup remains a separate action.

- `app/src/main/java/dev/track/data/IndianFoodCatalog.kt` is the on-device search layer. **fromAssets** creates a loader for the three bundled tables. **search** builds its index on the first use, normalizes accents, punctuation and case, and matches all query words in any order. It puts phrase prefixes first and returns up to 30 results. Invalid rows are skipped.
- `app/src/main/assets/katori-recipes.tsv` contains 128 home, restaurant and dhaba recipe preparations. The app uses the published per-100-g values and adds the preparation to the result name. Data from Shivam Verma’s [Katori Indian food nutrition dataset, version 2026.11.17](https://getkatori.com/data), licensed [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
- `app/src/main/assets/india-packaged-foods.tsv` contains 636 usable records from Bhandary, Devadiga, R Kamath, Saathwik and Duddela’s [Indian Packaged Foods Nutritional Composition Dataset (2026), version 1](https://data.mendeley.com/datasets/rhswn9z9xr/1), licensed [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The app uses entries marked as 100 g, excludes the juice category and drops missing or out-of-range values and identical rows. It combines brand and product names.
- `app/src/main/assets/off-india-products.tsv` contains 6,580 packaged-food rows adapted from the [PackSense India snapshot of Open Food Facts](https://huggingface.co/datasets/PackSense/packsense-india). It keeps complete, plausible per-100-g values for products as sold, excludes error-flagged or unverified records and removes identical rows. The separate table is licensed under the [Open Database License 1.0](https://opendatacommons.org/licenses/odbl/1-0/), with individual contents under the [Database Contents License](https://opendatacommons.org/licenses/dbcl/1-0/).
- The tables keep only the display name, energy, protein, carbohydrates and fat, separated by tabs. Recipe figures are estimates. Packaged-food values may differ from current labels.
- `app/src/main/java/dev/track/FoodSearchWindow.kt` is the search UI. **FoodSearchWindow** takes the model, available meals, initial meal and grams, and close and log callbacks. It pins the input above a lazy result list and applies system and keyboard insets. **FoodServing** lets the user choose a meal and amount. **FoodNutrition** formats nutrients per 100 g. **Sources** opens the attribution and the online search disclosure without taking space above the results.
- **Wiring.indianFoods** supplies the bundled catalogs to **Repository**. **DiaryModel.searchFoodPicker** cancels the previous query, shows catalog matches after 150 ms and requests Open Food Facts after a further pause. Global product results join the local list and identical name-and-nutrient entries are collapsed. **Repository.searchOnlineForPicker** spaces requests at least seven seconds apart. An outage leaves the catalog usable. Online requests contain the search text. Open Food Facts [publishes search rate guidance](https://openfoodfacts.github.io/documentation/docs/Product-Opener/api/#rate-limits).
- **DiaryTest.indianSearchUsesOfflineCatalog** checks normalization, nutrient values, invalid rows and the absence of network calls. **DiaryTest.foodPickerOnlineSearchUsesGlobalProductNames** checks that the picker sends the entered product name to global text search. **DeviceTest.lookupAndSettings** opens the picker, checks both bundled catalogs, selects a simulated online result and logs it.

The Indian food update passed 13 unit tests and 6 Android 15 emulator tests. The debug build and lint passed. JaCoCo measured 13 of 13 domain lines and 79 of 95 data lines.

The type-ahead and India-filtered search update passed 14 unit tests and 6 emulator tests. JaCoCo measured 13 of 13 domain lines and 83 of 99 data lines. A direct live Maggi query returned 12 India-tagged products with complete calorie and macro fields. The emulator used a simulated network provider.

The combined search window passed 14 unit tests and 6 Android 15 emulator tests. The emulator verified the field remained visible, found both bundled and simulated online results, and logged a selected serving. The debug build and lint passed.

## Portions, reusable foods and recipes

- **FoodServing** in FoodSearchWindow.kt previews the selected portion and the per-100-g reference. **PortionGrams** offers 25, 50 and 100 g presets or an exact weight. **NutritionDetails** shows calories, protein, carbs and fat. Multiply the values per 100 g by grams divided by 100.
- **Food** in Logging.kt offers **Create custom food** from search. Enter nutrition per 100 g. **Save custom food** adds it to **Saved** without creating a diary entry. **Log and save food** does both. DiaryModel and Repository save the definition using the existing Entry kind, preserving earlier saved foods.
- **RecipeScreen** in RecipeScreen.kt observes saved recipes and opens **RecipeEditor** or **RecipePortion**. The editor takes a name, total servings and individual ingredients. Use **Search ingredient** or **ManualIngredient** to enter a food and gram weight. The serving screen shows whole-batch, per-serving and selected-portion nutrition. It takes servings eaten and a meal.
- **Ingredient**, **Recipe** and **RecipeConverters** in data/Recipe.kt represent ingredients, compute recipe totals and serialize the ingredient list in Room. **Recipe.portion** multiplies batch nutrition and grams by servings eaten divided by total servings. The weight shown is the sum of ingredient weights and does not account for cooking loss.
- **DiaryDao.recipes**, **DiaryDao.addRecipe** and **DiaryDb.recipeMigration** in Storage.kt add the Recipe table in version 3. **Wiring.diary** registers the migration from version 2 and preserves profiles and entries. **DiaryModel.recipes** reads the library. **saveRecipe** stores a batch. **logRecipe** stores the scaled portion as a normal Food entry.

## Day streak, macro details and steps

- **mealWeek** and **MealWeek** in DayDetails.kt check seven dates ending on the selected day and draw the matching meal-history strip above Edit goal. A date counts if it has a Food entry. Saved definitions and unlogged recipes do not count.
- **Macro** in Overview.kt opens the shared **NutrientSummary** window for any macro.
- **HealthConnectSummary** requests missing read permissions for steps and calories from one control. **readDailySteps** returns a **StepReading** with the Health Connect aggregate for the selected calendar day or a status. Day checks while visible and offers **Sync**. A synced count takes precedence over the manually logged total. Step writes remain available through the explicit Send action on Move.
- **DiaryTest.recipePortionAndMealWeek** tests recipe math, ingredient serialization and the week window. **DiaryTest.dailyStepsReadsOnlyAfterPermission** checks permission denial, a synced count and empty data. **DeviceTest.mealDetailsAndRecipe** creates a recipe, logs a fractional serving and opens its macro breakdown.

The portion and Day update passed 16 unit tests and 7 Android emulator tests. A version 2 emulator install opened with the version 3 database. Step permission, synced totals and empty data were tested with a simulated Health Connect client. A physical step source was not part of this run.

The 1.4.0 release uses Android version code 5, up from 4 in 1.3.0. The build configuration stores both values in app/build.gradle. Version code is the number Android compares when installing an update. The release APK uses the same signing certificate as v1.3.0.

## Food search, barcode editing and nutrients

- **HealthConnectSummary** in BurnTracker.kt uses readBurned and **readDailySteps** to display two cards and a shared Connect or Sync button. It requests only missing read access. Existing workout estimates and manually logged steps remain fallbacks. Neither dashboard card writes to Health Connect.
- **NutrientSummary** in NutrientSummary.kt accepts Day and a close callback. Daily and Weekly select a date or a trailing seven-day range. Its donut converts fat to energy at 9 kcal/g and carbs and protein at 4 kcal/g, then shows each share. **NutrientRow** formats nutrient amounts and units. **View All Nutrients** includes the logged foods and available nutrient breakdowns.
- **Nutrition** now carries optional saturated fat, cholesterol, sodium, fiber and sugars. Portion scaling retains unknown values. Aggregating a nutrient across foods reports an unknown total when any contributing food lacks that field. The recipe batch and diary totals use the same rules.
- **DiaryDb.foodMigration** in Storage.kt adds nullable nutrient, barcode, brand and gram-serving columns to Entry in version 4. Tracker.kt registers the migration. **Repository.lookupBarcode** checks for a saved local copy, then requests the product from Open Food Facts. A missing product is distinct from a connection failure. **saveBarcodeFood** updates a reusable record for that barcode. Existing logged entries remain historical snapshots.
- **BarcodeFoodDialogs** in BarcodeFoodDialogs.kt handles scanning, numeric fallback, lookup status, the found-food dialog and the missing-food actions. **FoodEditor** accepts editable name, brand, serving weight, and nutrients per 100 g. Unknown optional values remain blank. It saves only the device copy. The barcode identifies that record.
- **FoodSearchWindow** now provides All, My Foods, Meals and Recipes. The search border, selected tab, Show More, add and confirm controls use the green theme colors from MainActivity.kt. **SearchFoodCard** uses an icon, actual brand when supplied, and a calorie line for the shown serving. Voice search uses Android's speech activity when present. The meal dropdown sets the destination, Barcode opens the scan dialogs, and the confirm button passes the queue to **DiaryModel.logFoods**. **Repository.recordFoods** validates and scales all entries, then performs one Room insert. Recent Meals are grouped from the diary. The app has no trustworthy verification flag for its current food data.
- **RecipeImportScreen** accepts pasted text or Android document selection for text, images and PDFs. **readRecipeDocument** in RecipeDocumentReader.kt reads text directly and uses bundled ML Kit Latin OCR on images or rendered PDF pages. It limits PDF size and pages, uses a temporary cache file and discards the file after reading.
- **parseRecipeDraft** in data/RecipeImport.kt extracts a recipe title when present, recognizable servings and ingredient lines. It interprets grams and kilograms and preserves uncertain quantities for review. **RecipeEditor** carries the draft into the existing recipe workflow. Each unresolved line needs a matched food or manual nutrition and a confirmed weight. The user can explicitly discard lines or edit the extracted text before saving. OCR quality and device speech support vary.

For v1.2.0, run `./gradlew assembleRelease testDebugUnitTest connectedDebugAndroidTest lintDebug` with an emulator or test phone connected. The release build produces an unsigned APK for signing outside the repository. This update passed 19 unit tests and 8 Android emulator tests. The device suite exercised the unified picker, parsed and reviewed a pasted recipe, read a text file, recognized a generated PDF on-device and opened the nutrient summary. The existing emulator opened with the version 4 schema. Physical barcode scanning, speech input and live Health Connect readings were not part of this run.

## Manual backup and first launch

**v1.4.0 availability** — Google Drive access is limited to approved test users. Choose **Skip** and use **Profile → Back up to a file**. Keep the JSON private. A successful upload does not prove that a backup can be restored. Check the timestamp in the restore dialog before confirming replacement.

A new installation offers Light, Dark and System default above the welcome actions. System default follows Android and is selected initially. The screen shows **Create account**, **Import a backup file** and **Skip** in a vertical list. Skip opens offline profile setup. Back returns to Welcome before saving. Once saved, the diary opens without Google. Approved testers can connect later in Profile. An existing profile opens Day, even after sign-out. An empty profile means onboarding has no saved row yet. Plan.kt only saves a Profile after the user supplies valid measurements. A returning Drive user can restore before filling in that form.

All Kotlin paths below are relative to `app/src/main/java/dev/track/`.

- `MainActivity.kt` (UI) obtains BackupModel from Hilt. **Diary** shows BackupScreen at first launch and in Profile. A successful restore refreshes the forms, clears old search results and returns to today.
- `BackupScreen.kt` (UI) receives BackupModel and flags for welcome and onboarding. The themePicker slot displays the theme choices from Diary. **WelcomeChoice** draws one full-width card. Skip calls **onSkip** in Diary, which remembers the choice across rotation. **OpenLocalBackup** and **SaveLocalBackup** use Android's Storage Access Framework. This system picker grants access to one document. It requests local files only. The UI passes the selected document address to BackupModel. It also handles the account chooser, consent result and confirmation dialogs.
- `BackupModel.kt` (ViewModel) takes Application and DiaryDao. **export** writes a snapshot to the chosen file. **importFile** reads and validates a draft. **discard** forgets it. **restore** replaces Room data only after confirmation. **runAction** manages progress and safe messages. **authorize**, **consentResult** and **finishAuthorization** handle the three DriveAction values. Connect remembers the chosen Google account name in private preferences. Upload and download use a temporary access token. **signOut** cancels active Drive work, drops the account selection and leaves the diary in place. Sign-out does not revoke the Google grant.
- `data/DiaryBackup.kt` (data) describes JSON format 1. **DiaryBackup** contains schemaVersion, exportedAt in UTC, Profile, Entry rows and Recipe rows. **BackupJson.encode** returns UTF-8 bytes. **decode** reads a stream and returns a validated draft or throws BackupProblem. **validate** checks dates, identifiers, profile ranges, nutrients and ingredient amounts. Backup version and database version are independent.
- `data/Storage.kt` (data) provides **DiaryDao.snapshot** to BackupModel. It reads currentProfile, allEntries and allRecipes in one transaction. The profile carries goals and settings. Entries include meals, reusable foods, weight, exercise, water and steps. **replaceDiary** clears all three tables, saves the profile and inserts entries and recipes with their original IDs. Room rolls back every write if one insert fails.
- `Tracker.kt` (DI) registers **weeklyMigration** from Storage.kt. Room 4 to 5 adds the optional weeklySummary setting. A null value preserves the existing WorkManager schedule. The snapshot uses that schedule for older profiles. `Plan.kt` (UI) retains the value on profile edits. `Updates.kt` (utility and UI) applies the saved setting after commit. Device permissions do not transfer.
- `data/DriveBackup.kt` (data) uses OkHttp, the existing HTTP client. **find** looks in appDataFolder for track-a-bit.json. **upload** creates that file or replaces its contents by ID. **download** returns a validated draft. **request** sends the token only to Google over HTTPS and cancels the network call when its coroutine stops. There is no scheduled backup.
- `app/build.gradle` adds Google Play services Auth 22.0.0. OAuth is Google's consent process. A scope limits what an app may access. The only requested scope is `https://www.googleapis.com/auth/drive.appdata`. The app data folder is hidden from normal Drive browsing. Configure the Google Drive API, consent audience and an Android OAuth client for dev.track and each signing certificate's SHA-1 fingerprint. No server or client secret is needed.

### Restore walkthrough and tests

Choose a file or restore from Drive. The model checks the format before showing the replacement dialog. Cancel leaves everything untouched. Confirm runs one Room transaction. The database streams then refresh Day. CSV export stays separate and cannot restore the diary.

- `app/src/test/java/dev/track/BackupTest.kt` (test utility) round-trips synthetic entities and rejects unsupported versions and corrupt documents. Run `./gradlew testDebugUnitTest --tests dev.track.BackupTest`.
- `app/src/androidTest/java/dev/track/DeviceTest.kt` (test utility) uses a temporary file and in-memory Room database. **welcomeAndFileConfirmation** checks the three choices, cancellation and replacement. **skipOpensOfflineSetup** selects each theme and checks that Skip opens the profile form with System default selected without writing a profile or asking for Google access. **restoreIsAtomic** forces a duplicate recipe ID after earlier writes and checks rollback. Run `./gradlew connectedDebugAndroidTest` on a test device. Use `gradlew.bat` on Windows.
- Local JSON is unencrypted. Files are limited to 8 MiB. Drive holds one copy per account. An upload already accepted by Google may finish even if the phone signs out. Test real account selection, offline errors, missing backups and a second-device restore with synthetic data after Google Cloud setup.

### Theme selection

- `MainActivity.kt` (UI) defines ThemeMode. Diary previews the chosen colors and remembers the welcome choice in private preferences. System default reads Android's current dark mode. A saved or restored profile takes precedence.
- `Plan.kt` (UI) passes the selected mode from ProfileForm into Profile on save. In `data/Storage.kt` (data), followSystem selects Android's palette preference and dark records an explicit dark choice. Tracker.kt registers themeMigration from Room 5 to 6. Existing profiles keep their explicit choice.
- `data/DiaryBackup.kt` (data) treats a missing followSystem flag in older backups as false. BackupTest.roundTrip checks both formats.
In BackupScreen.kt, DriveBackupButton takes the busy state, result message and upload callback. It shows progress on the button and keeps the result in a dialog until dismissed. DeviceTest.driveUploadFeedback exercises simulated success and failure responses without accessing a Google account.
DriveBackupButton also handles restore. A ready draft opens the existing replacement confirmation. A failed lookup shows a dismissible error. BackupModel distinguishes address lookup, secure connection, timeout and connection errors. DriveBackup allows connection recovery for reads only. DeviceTest.driveRestoreFeedback checks simulated failed and ready states.
In data/Repository.kt, BrandReader converts Open Food Facts brand lists or plain labels into the optional brand string on Product. Unknown brand formats leave the label empty so other results still load. DiaryTest.mixedBrandFormats checks a mixed search page. LaunchTest.opensRealDiary accepts an optional query argument with live=true to check the real service using a public food name.

## Worldwide barcode lookup

- `app/src/main/java/dev/track/data/BarcodeCatalog.kt` (data) reads exact matches from the India and USDA assets on an I/O thread. **barcodeKey** pads codes to 14 digits so UPC and equivalent EAN codes match. **find** returns a food per 100 g, a partial label or null. **reviewNutrition** marks all-zero calorie and macro panels for manual review. **IndianFoodCatalog.barcode** in IndianFoodCatalog.kt connects the assets to Repository.
- `tools/build_usda.py` (utility) reads USDA branded CSV tables from a ZIP. **build** filters discontinued and invalid codes, keeps the latest record per code and joins food names and nutrients by USDA ID. It writes 1,000 compressed groups plus a length table to `app/src/main/assets/usda-barcodes.bin`. The final three barcode digits select one group. `app/src/main/assets/india-barcodes.tsv` contains PackSense product codes, names and brands with optional per-100-g values. See README for sources and licenses.
- `app/src/main/java/dev/track/data/Repository.kt` (data) receives digits from DiaryModel. **lookupBarcode** prefers personal edits. **resolveProduct** tries offline matches, then FoodApi.lookup and FoodApi.search. Product.code prevents unrelated text hits from matching. Missing nutrition requires Edit food. Logging.kt (UI) links the sources. A known name does not guarantee complete nutrition or an identical local formulation.
- `app/src/test/java/dev/track/DiaryTest.kt` checks saved edits, mismatched codes and placeholder panels. `app/src/androidTest/java/dev/track/DeviceTest.kt` checks packaged mustard and pasta lookups in **offlineBarcodeCatalogs**. Run `gradlew.bat testDebugUnitTest connectedDebugAndroidTest` with an emulator attached.

## Public website

GitHub Pages serves the docs folder from main. These static files belong to the web UI layer. They have no Kotlin entry points, scripts or database access.

- `docs/index.html` displays sample diary numbers. The download link requests the latest Track-a-Bit.apk from GitHub Releases. Keep that asset name stable.
- `docs/privacy.html` explains data flows and deletion. Review it whenever permissions, backup or online services change.
- `docs/terms.html` links to the privacy policy and food credits. All three pages link to each other through the header.
- `docs/style.css` styles all three pages and stacks the layout on narrow screens. `docs/.nojekyll` tells Pages to serve the files directly.

Open docs/index.html in a browser to preview. Check both policy links and the download after deployment. The website does not change Google OAuth publishing status.
