# Changelog

All notable changes to TrueDay are documented in this file.

## [1.0.0-phase5] - 2026-11-28

### Changed
- **Honest WorkManager Reminders (No Exact-Alarm Permissions):** Kept Android WorkManager for local reminders without adding `USE_EXACT_ALARM` or `SCHEDULE_EXACT_ALARM`, and added an honest **Local Reminders** note in Settings explaining that reminders may arrive a few minutes late when battery saving is on.
- **Automatic Reminder Rescheduling:** Added `ReminderRescheduleReceiver` (`RECEIVE_BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`) plus app-startup, `ON_RESUME`, and live clock/time-zone rescheduling in `MainActivity` and `TrueDayViewModel`, alongside per-item sync/cancel on every create, edit, complete, defer/snooze, restore, template apply, and delete.
- **No Repeated Nagging on Deferred Reflection:** Added `DeferredReflectionPolicy` so the gentle reflection prompt fires **once** when an item reaches 3 postponements (`2 → 3`) and does not nag again on postponements 4, 5, 6, etc.
- **Removed Empty Template Tests:** Deleted placeholder `ExampleUnitTest`, `ExampleRobolectricTest`, and `ExampleInstrumentedTest` files.

### Added
- **Reminders & Rules Unit Tests (`TrueDayRemindersAndRulesTest`):** Added pure JVM tests covering reminder delay math with an injected clock (normal, midnight, DST spring-forward/fall-back, time-zone shifts, edit/snooze/complete/delete/inbox cancellation), deferred counter no-nag behavior, repeating tasks across month ends/leap years and weekdays, and Reality Tax (+15%) at 0%, 50%, 100%, and 150% load.
- **Jetpack Compose Instrumented UI Tests (`TrueDayUiTest`):** Added real Android UI tests (`androidTest`) verifying `TodayScreen`, `RealisticDayBar` (balanced and over-capacity states), and `OnboardingScreen` (3-step flow and Skip).

---

## [1.0.0-phase4] - 2026-11-28

### Changed
- **Strictly On-Device Voice Dictation:** Removed all online and external-activity (`RecognizerIntent`) fallbacks from `VoiceDictationController` and `VoiceDictationButton`. Voice dictation now uses Android 12+ `SpeechRecognizer.createOnDeviceSpeechRecognizer` exclusively, requests `RECORD_AUDIO` only on the first tap of the mic, hides the microphone button cleanly in both Quick Add and the Task Editor whenever on-device recognition is unavailable (including Android 8–11), and shows a clear message if an offline language pack is missing.
- **Manifest Tightening:** Removed the unused `ACTION_RECOGNIZE_SPEECH` query and declared `<uses-feature android:name="android.hardware.microphone" android:required="false" />` so devices without a microphone can still install TrueDay.
- **Explicit Android Auto Backup & Device Transfer Rules:** Configured allowlist rules in `backup_rules.xml` (Android 8–11) and `data_extraction_rules.xml` (Android 12+ cloud backup and device transfer) to back up **only** `trueday_offline.db` and `datastore/trueday_settings.preferences_pb`, excluding caches, temporary files, SQLite journals, and WorkManager's internal database. Set Room to `JournalMode.TRUNCATE` in `AppModule.kt` so restored databases are always single-file consistent and run `MIGRATION_1_2` / `MIGRATION_2_3` cleanly.

### Added
- **Privacy Policy & In-App Privacy Summary:** Added `PRIVACY_POLICY.md` (with plain-language disclosures covering local storage, Android Auto Backup, user-exported JSON/PDF files, and on-device-only voice, plus draft answers for the Google Play Data Safety form) and an in-app **Settings → About & Licenses → Privacy Summary** viewer.
- **Privacy & Permissions Tests (`TrueDayPrivacyAndPermissionsTest`):** Added 4 automated tests verifying on-device-only speech behavior, minimal manifest permissions, explicit Auto Backup allowlist rules + `TRUNCATE` mode, and honest Privacy Policy wording.

---

## [1.0.0-phase3] - 2026-11-28

### Added
- **Single Injectable Clock (`TrueDayClock`):** Centralized all date, time, epoch timestamp, and live system time-zone lookups behind `TrueDayClock` (provided via Hilt `AppModule`) and removed all 39 direct `LocalDate.now()`, `LocalTime.now()`, `System.currentTimeMillis()`, and `ZoneId.systemDefault()` calls across the codebase.
- **"Day Starts At" Setting (Default 4:00 AM):** Added a configurable **Day Starts At** control in **Settings → Capacity & Honesty** (Midnight to 8:00 AM, default `4:00 AM`), persisted via a non-destructive DataStore settings upgrade (`v3 → v4`) and included in JSON backups (legacy backups default cleanly to `4:00 AM`). Uses local wall-clock offset so Daylight Saving Time spring-forward and fall-back nights always roll over at the chosen local hour.
- **Automatic Live "Today" Refresh:** Added a background day-boundary timer in `TrueDayViewModel`, an `ON_RESUME` check, and a system time/date/time-zone broadcast receiver in `MainActivity` so leaving the app open overnight or changing time zones automatically refreshes "Today". Uses `DayBoundaryPolicy` to advance the selected date when viewing Today while preserving your selection if you were browsing another date.
- **Time-Handling Test Suite (`TrueDayTimeHandlingTest`):** Added 10 automated unit tests covering midnight and custom day-start boundaries, DST spring-forward and fall-back transitions (including reminder delay calculation), time-zone switches, leap day, month-end, year-end, repeating tasks across all boundaries, selected-date reconciliation, v3 → v4 settings upgrade, backup round-trip, and a codebase invariant scan preventing direct clock calls.

---

## [1.0.0-phase2] - 2026-11-28

### Changed
- **Non-Destructive Database Upgrades:** Removed `fallbackToDestructiveMigration` completely from `AppModule.kt`. Missing migrations now fail loudly during development instead of silently erasing user data.
- **Room Schema Export:** Enabled `exportSchema = true` on `TrueDayDatabase`, configured `app/schemas/` in Gradle, and committed exported `2.json` and `3.json` schemas.
- **Database Migration 2 → 3:** Added non-destructive `MIGRATION_2_3` preserving every existing planner item and day template while adding `lastModifiedEpochMs` (backfilled from `completedAtEpochMs` or `createdAtEpochMs`), `isDeleted` (default `false`), `actualDurationMinutes` (nullable), `estimateAtCompletionMinutes` (nullable), and `isEstimateUserSet` (default `true` for existing rows), plus `lastModifiedEpochMs` and `isDeleted` on `day_templates`.
- **Soft Delete, Undo & 30-Day Safe Purge:** Deleting tasks, completed items, sample tasks, or templates now marks `isDeleted = true` and updates `lastModifiedEpochMs`, hiding deleted rows from all screens, queries, counts, capacity math, reminders, backups, and PDF exports while keeping Undo working. Expired soft-deleted items older than 30 days are safely purged on app startup.
- **Backup Schema v3:** Upgraded JSON backups to `schemaVersion = 3` (exporting all new fields and excluding deleted rows). Import accepts versions 1, 2, and 3 (upgrading older backups automatically), tolerates missing optional fields, and refuses empty, damaged, or newer-version backup files with a clear message without changing existing data.

### Added
- **Data Protection & Migration Tests:** Added `TrueDayDatabaseMigrationTest` (instrumented Room `MigrationTestHelper` v2 → v3 migration and soft-delete tests) and `TrueDayDataProtectionTest` (JVM tests for v1/v2/v3 backups, error rejection, round-trip parity, soft delete, Undo, 30-day purge, and exported schema checks).

---

## [1.0.0-phase1] - 2026-11-28

### Changed
- **Permanent Application Identity:** Renamed `applicationId`, Android `namespace`, ProGuard rules, and all Kotlin source and test packages from `com.example` / `com.aistudio.trueday.mnbvxz` to `com.elisha.trueday.app`.
- **Template Cleanup:** Removed unused `secrets` and `google.services` Gradle plugins from `build.gradle.kts`, `app/build.gradle.kts`, and `gradle/libs.versions.toml`, and removed the placeholder Gemini API key text from `.env.example`.
- **Honest About Copy:** Updated the Settings About section to display the app version (`1.0.0`) and accurately mention local storage alongside optional Android Auto Backup.

### Added
- **Open-Source Licenses:** Added `LICENSES.md` covering bundled fonts (Inter, JetBrains Mono, Space Grotesk), icons, and runtime/test libraries, plus an in-app **Settings → About & Licenses → Open-Source Licenses** viewer. Flagged the launcher icon foreground asset (`ic_trueday_icon_1795801933148.jpg`) for replacement before Google Play release.

---

## [1.0.0-polish] - 2026-11-28

### Added
- **Available Hours per Weekday (Change C):**
  - Store separate available daily hours for Monday through Sunday (`6h` default on weekdays, `3h` default on weekends).
  - Non-destructive settings upgrade (DataStore v1 → v2) preserves existing users' previous single available-hours value across all seven days.
  - Settings screen now lists all seven weekdays with `−` / `+` 30-minute steppers plus a **"Copy Monday to all weekdays"** shortcut.
  - Realistic Day Bar, 7-Day Horizon Strip, Balance My Day, One-In One-Out, and Printable PDF Day Sheet now read the capacity for the specific date being viewed (including future days), while Rough Day Mode continues overriding any day to `2h`.
  - Backup JSON schema upgraded to v2 with full seven-day export and backward-compatible import for legacy v1 single-value backups and partial files.
- **Plain-Text-First Quick Add (Change D):**
  - Plain text always creates a clean task with no surprise formatting; preview chips appear only when a shortcut is actually recognized.
  - Guarded tricky natural titles (such as `"Call mom at 5"`, `"Wow!"`, `"Email @alice"`, `"Read John 3:16"`) so punctuation, numbers, and everyday words stay intact while all optional Bullet-Journal shortcuts (`[]`, `@`, `-`, `!high`, `1.5h`, `#daily`) continue working.
  - Added a friendly one-line shortcut tip below the Quick Add box that hides permanently after three shortcut uses or manual dismissal.
- **First-Launch Onboarding & Sample Tasks (Change E):**
  - Added a calm, skippable 3-step welcome flow shown once on fresh installs: (1) Realistic Day Bar intro, (2) one-tap starting hours for today, (3) optional choice to load three clearly labeled `SAMPLE` tasks.
  - Room database upgraded from v1 to v2 via non-destructive `MIGRATION_1_2` (`isSample` column defaulting to `0`), keeping all existing user tasks intact.
  - DataStore settings upgraded to v3 so upgrading users who already have settings or saved items never see onboarding automatically.
  - Sample tasks show a `SAMPLE` badge, can be cleared in one tap (with Undo), and are excluded from templates and future statistics.
  - Added **"Show intro again"** in Settings to replay the welcome flow anytime.
- **Accessibility Pass (Change F):**
  - Added `AccessibilityDescriptions` for plain-English TalkBack announcements across the Realistic Day Bar, 7-Day Horizon Strip, Top 3 Priorities, and task metadata (replacing raw symbols like `↻`).
  - Expanded all interactive controls to meet Android's `48dp` minimum touch target size.
  - Added non-swipe alternatives for completing, pinning, and moving tasks to tomorrow via TalkBack custom actions and a visible **"Move to Tomorrow"** button in the task editor.
  - Replaced color/shade-only indicators with distinct monochrome shapes (hollow ring vs. solid bar on the 7-day strip) and a clear `HIGH` badge in Inbox.
  - Made primary screens, dialogs, onboarding presets, and the Lock Screen adapt cleanly to Android's largest font size in both portrait and landscape.
  - Strengthened Light and Dark monochrome secondary/muted text and border contrast to pass WCAG AA (≥ 4.5:1).

### Changed
- Replaced the early slogan across in-app copy, PDF footer, app metadata, and docs with the warmer, modest tagline: *"A calmer way to plan a realistic day."*
- Verified warm, non-judging tone across user-facing copy and spoken TalkBack labels.

### Security & Privacy
- Confirmed zero `INTERNET` permission in `AndroidManifest.xml`, zero analytics, and zero new third-party libraries.

---

## [1.0.0] - Initial Release
- Offline-first monochrome Android daily planner with Realistic Day Bar, +15% Reality Tax, Top 3 Priorities, Rough Day Mode, Brain Dump Inbox, Day Templates, Deferred Reflection, JSON Backup/Restore, Printable PDF Day Sheet, and Biometric/PIN Privacy Lock.
