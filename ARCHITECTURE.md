# Architecture

Start at MainActivity. Hilt supplies DiaryModel. The activity collects one Day while visible. A null Day means loading. A Day with no profile opens onboarding. Other days show the selected tab.

## Write path

A form holds unfinished text locally. A tap passes a Profile or Entry to DiaryModel. Its coroutine calls Repository. The repository scales food values once. Room inserts both the portion and any reusable definition in one DAO call. A short message reports success or failure.

## Read path

Room observes one profile and the ordered entry list. Repository exposes both streams. DiaryModel combines them with the selected date. Day filters out reusable definitions before adding nutrients and water. Dashboard reads those totals. A date change recalculates the view without a database write. History tabs still see every date.

## Search path

Food sends a product name to DiaryModel. A new request cancels the previous job. Retrofit converts JSON into nullable records. Repository checks them and returns usable items. Search results stay in memory until the user logs a serving. The API receives no profile or diary object.

## Boundaries

Energy.kt has no Android imports. Storage.kt owns the schema. Tracker.kt constructs external dependencies. The Activity owns lifecycle and navigation. Tests can swap the network interface and use a temporary Room database. See [the guide](CODE_GUIDE.md) for individual symbols.

## Android system features

The widget and weekly worker can run without the activity. They use a Hilt entry point to read the same DAO. Neither edits rows. HealthPanel uses the system Health Connect client only after permission for data transfer. It submits a chosen diary record or shows a temporary report. ExportButton writes the current history to a CSV file on the device on a background thread. Barcode lookup uses the same search pipeline as product names.
