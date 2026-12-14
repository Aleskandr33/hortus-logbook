# Hortus Logbook

🇫🇷 [Version française](README.fr.md)

An Android app to keep a logbook of your vegetable patch and garden: sowing, planting, harvests, garden plan, growing advice and statistics. Ad-free, available in English, French, German, Spanish, Italian and Portuguese.

## Features

- **Activity calendar**: sowing, planting, repotting, watering, flowering, harvest, soil amendment, treatment, pruning, propagation, purchase
- **Log** of past activities and **To-do** list of planned ones, with notification reminders
- **Plant records** for annuals (seeds) and perennials: growing periods, photos, notes, prices
- **Seed packet scanning** (OCR) and plant identification from a photo (PlantNet)
- **Garden plan**: beds, paths and plant locations
- **Assistant**: crop rotation, companion planting, overdue tasks
- **Harvests, budget and statistics**: trends, rankings, money saved
- **Notes**, global search, PDF export, JSON backup and restore, sync with the Android calendar
- Light and dark themes, 6 languages

## Building the project

Requirements: a recent [Android Studio](https://developer.android.com/studio) (bundles JDK 17) and Android SDK 36.

1. Clone the repository and open it in Android Studio.
2. **Firebase**: the build expects an `app/google-services.json` file, which is not versioned. Create a free Firebase project with an Android app whose package name is `com.hortusapp.hortuslogbook`, then put the downloaded file in `app/`.
3. **PlantNet** (optional): for plant identification from photos, add your [PlantNet](https://my.plantnet.org/) API key to `local.properties`:
   ```properties
   plantnet.api.key=YOUR_KEY
   ```
   Without a key, the app works normally; only PlantNet identification is unavailable.
4. Run the `app` configuration (*debug* build).

From the command line:

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:connectedDebugAndroidTest  # instrumented tests (device or emulator connected)
```

## Tech stack

Kotlin, XML views with ViewBinding, MVVM architecture, Room, Hilt, Coroutines/Flow, WorkManager, DataStore, ML Kit (OCR), MPAndroidChart, iText (PDF), Glide, Firebase (Analytics, Crashlytics).

## Contributing

Bug reports, suggestions and pull requests are welcome. For significant changes, please open an *issue* first to discuss them. Issues can be written in English or French.

## License

Copyright © 2025-2026 Aleskandr33

This program is free software: you can redistribute it and/or modify it under the terms of the **GNU General Public License version 3** as published by the Free Software Foundation. It is distributed in the hope that it will be useful, but **without any warranty**. See the [LICENSE](LICENSE) file for the full text.

Navigation icons come from [Material Symbols](https://fonts.google.com/icons) (Google), distributed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
