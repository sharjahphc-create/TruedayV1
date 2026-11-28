# TrueDay

**A calmer way to plan a realistic day.**

TrueDay is a free, private, offline-first Android daily planner built with Kotlin and Jetpack Compose in a strict high-contrast monochrome aesthetic.

- **Application ID / Package:** `com.elisha.trueday.app`
- **Minimum Android Version:** Android 8.0 (API 26)

## Core Features
- **Realistic Day Bar, Per-Weekday Hours & Day Start Time:** Set separate available hours for each day of the week (`1h–16h` in `30m` steps; defaults to `6h` on weekdays and `3h` on weekends), copy Monday to all weekdays in one tap, choose when your day rolls over (**Day Starts At**, default `4:00 AM`, configurable from Midnight to `8:00 AM`), see Available vs. Planned time, and toggle the **+15% Reality Tax** transition buffer.
- **7-Day Horizon Strip & Future-Day Planning:** View the next seven days at a glance using each weekday's own capacity, with distinct monochrome shapes (hollow ring for balanced days, solid bar for over-capacity days) and quick date jump. Leaving the app open past your day-start hour or traveling across time zones automatically refreshes "Today".
- **Calm Capacity Guardrails:** Never blocks adding tasks; offers **Balance My Day** suggestions to gently move lower-priority tasks to tomorrow, plus a **One-In, One-Out** prompt when adding work past 100% of a day's capacity.
- **Rough Day Mode:** Instant 2-hour cap on any day, focusing Today strictly on your **Top 3 Priorities**.
- **Plain-Text-First Quick-Add Bar:** Type any plain task title and save it immediately without needing special syntax—natural titles like `"Call mom at 5"` or `"Wow!"` stay intact. Optional shortcuts (`[]`, `@`, `-`, `tomorrow`, `5pm`, `30m`, `1.5h`, `!high`, `#daily`) remain available anytime with preview chips shown only when a shortcut is recognized, plus an optional voice dictation button and a short tip that hides permanently once dismissed or after three shortcut uses.
- **Skippable First-Launch Intro & Optional Sample Tasks:** A brief 3-step welcome flow shown once on fresh installs (skipped automatically for upgrading users with existing data) to explain the Realistic Day Bar, set today's starting hours, and optionally load three clearly labeled `SAMPLE` tasks that can be cleared in one tap and stay excluded from templates and future statistics. Replayable anytime from **Settings → Show intro again**.
- **Brain Dump Inbox & Reusable Day Templates:** Keep unscheduled thoughts grouped by effort (*Quick Wins*, *Focus Blocks*, *Unestimated*) out of Today's time math, and save or apply routines in one tap.
- **Deferred Reflection:** Tracks how many times an item is moved to tomorrow and gently offers to break it down, keep it, or let it go after three moves.
- **Accessibility First:** Plain-English TalkBack announcements (including full spoken summaries for the Realistic Day Bar and 7-day strip), minimum `48dp` touch targets across all controls, non-swipe alternatives for completing and moving tasks to tomorrow, WCAG AA monochrome contrast in Light and Dark modes, and layouts that adapt to Android's largest font size in portrait and landscape.
- **Manual Backups, Android Auto Backup & Printable Day Sheet:** Export and import schema-validated JSON backups (v3 format with automatic upgrade for v1 and v2 backups and friendly rejection of newer/damaged files) and generate a 1-page printable monochrome PDF Day Sheet via Android's Storage Access Framework. Android Auto Backup is enabled so your planner can restore to a new phone via your Google account (if enabled in Android system settings).
- **Optional Privacy Lock:** Protect your planner locally with system biometrics/device PIN or an offline TrueDay PIN.

## Permissions & Privacy
- **Zero `INTERNET` permission** in `AndroidManifest.xml`.
- **Zero developer servers, zero accounts, zero analytics, and zero ads.** Your planner data is stored locally in Room (`trueday_offline.db`) and DataStore (`trueday_settings.preferences_pb`).
- **Explicit Android Auto Backup & Device Transfer:** Enabled deliberately using allowlist rules (`backup_rules.xml` and `data_extraction_rules.xml`) so **only** your planner database and settings file are eligible to back up to your personal Google account when Android Backup is turned on in your phone settings (temporary files, caches, and WorkManager's internal queue are excluded). Room uses `TRUNCATE` journal mode so backups always capture a single consistent database file.
- **Permissions declared (and `android.hardware.microphone` marked `required="false"`):**
  - `POST_NOTIFICATIONS` — requested at runtime only when you schedule a reminder (Android 13+).
  - `RECEIVE_BOOT_COMPLETED` — normal install-time permission (no popup) used solely to reschedule local reminders after a phone restart.
  - `USE_BIOMETRIC` — used only if you enable the optional Privacy Lock.
  - `RECORD_AUDIO` — requested at runtime only on your first tap of the optional voice button.
- **Local Reminders without Exact-Alarm Permissions:** TrueDay uses Android WorkManager (declaring neither `USE_EXACT_ALARM` nor `SCHEDULE_EXACT_ALARM`), reschedules active reminders automatically after phone restarts, app updates, clock/time-zone changes, or app reopen, and notes honestly in Settings that reminders may arrive a few minutes late when battery saving is on.
- **On-device-only voice dictation:** Uses Android 12+ `SpeechRecognizer.createOnDeviceSpeechRecognizer` **only** (zero online or external Intent fallback). If your phone does not support on-device speech recognition (or runs Android 8–11), the microphone button is hidden completely.
- See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) (and **Settings → About & Licenses → Privacy Summary**) for the full plain-language privacy policy and Google Play Data Safety draft answers.

## Migrating Data From an Earlier Test Build
Because the permanent Application ID is now `com.elisha.trueday.app`, Android installs it alongside any older build that used the temporary ID (`com.aistudio.trueday.mnbvxz`). To move existing data:
1. Open the old app → **Settings** → **Export Backup (.json)** and save the file.
2. Install the new `com.elisha.trueday.app` build.
3. Open the new app → **Settings** → **Import Backup** and choose that `.json` file (it imports cleanly across IDs because backups are matched by `appIdentifier = "TrueDay"`).
4. Verify your tasks, templates, and weekday hours, then uninstall the old build.

## Tech Stack
- Kotlin, Jetpack Compose (Material 3), Edge-to-Edge `WindowInsets`
- MVVM + Unidirectional Data Flow (`StateFlow`)
- Room Database (v3 with non-destructive `MIGRATION_1_2` and `MIGRATION_2_3`, exported schemas in `app/schemas/`, soft delete + 30-day purge, zero destructive fallback) + Jetpack DataStore Preferences (v4 with automatic settings upgrade)
- Dagger Hilt (KSP) + Single Injectable `TrueDayClock`
- WorkManager + Kotlinx Serialization + AndroidX Biometric + Native `PdfDocument`

## Building & Testing
1. Open the project in Android Studio (Ladybug or newer, JDK 17).
2. Let Gradle sync automatically.
3. Run the `app` configuration on an Android device or emulator running Android 8.0 (API 26) or higher.
4. Run the full JVM unit test suite (logic, data protection, time handling, privacy/permissions, and reminders/rules):
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
5. Run the real Android instrumented tests (Room v2 → v3 database migration + Jetpack Compose UI tests for Today, Realistic Day Bar, and Onboarding) on a connected Android phone or emulator:
   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```
6. To build a signed Android App Bundle (`.aab`) for Google Play, supply your local upload keystore via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`)—never commit keystores or passwords to Git—and run:
   ```bash
   ./gradlew :app:bundleRelease
   ```

## Licenses
See [LICENSES.md](LICENSES.md) (also accessible inside the app under **Settings → About & Licenses → Open-Source Licenses**) for font, icon, and library license attributions.
