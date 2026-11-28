# TrueDay

**A calmer way to plan a realistic day.**

TrueDay is a 100% free, private, offline-first Android daily planner built with Kotlin and Jetpack Compose in a strict high-contrast monochrome aesthetic.

## Core Features
- **Realistic Day Bar & Per-Weekday Hours:** Set separate available hours for each day of the week (`1h–16h` in `30m` steps; defaults to `6h` on weekdays and `3h` on weekends), copy Monday to all weekdays in one tap, see Available vs. Planned time, and toggle the **+15% Reality Tax** transition buffer.
- **7-Day Horizon Strip & Future-Day Planning:** View the next seven days at a glance using each weekday's own capacity, with distinct monochrome shapes (hollow ring for balanced days, solid bar for over-capacity days) and quick date jump.
- **Calm Capacity Guardrails:** Never blocks adding tasks; offers **Balance My Day** suggestions to gently move lower-priority tasks to tomorrow, plus a **One-In, One-Out** prompt when adding work past 100% of a day's capacity.
- **Rough Day Mode:** Instant 2-hour cap on any day, focusing Today strictly on your **Top 3 Priorities**.
- **Plain-Text-First Quick-Add Bar:** Type any plain task title and save it immediately without needing special syntax—natural titles like `"Call mom at 5"` or `"Wow!"` stay intact. Optional shortcuts (`[]`, `@`, `-`, `tomorrow`, `5pm`, `30m`, `1.5h`, `!high`, `#daily`) remain available anytime with preview chips shown only when a shortcut is recognized, plus an optional voice dictation button and a short tip that hides permanently once dismissed or after three shortcut uses.
- **Skippable First-Launch Intro & Optional Sample Tasks:** A brief 3-step welcome flow shown once on fresh installs (skipped automatically for upgrading users with existing data) to explain the Realistic Day Bar, set today's starting hours, and optionally load three clearly labeled `SAMPLE` tasks that can be cleared in one tap and stay excluded from templates and future statistics. Replayable anytime from **Settings → Show intro again**.
- **Brain Dump Inbox & Reusable Day Templates:** Keep unscheduled thoughts grouped by effort (*Quick Wins*, *Focus Blocks*, *Unestimated*) out of Today's time math, and save or apply routines in one tap.
- **Deferred Reflection:** Tracks how many times an item is moved to tomorrow and gently offers to break it down, keep it, or let it go after three moves.
- **Accessibility First:** Plain-English TalkBack announcements (including full spoken summaries for the Realistic Day Bar and 7-day strip), minimum `48dp` touch targets across all controls, non-swipe alternatives for completing and moving tasks to tomorrow, WCAG AA monochrome contrast in Light and Dark modes, and layouts that adapt to Android's largest font size in portrait and landscape.
- **Zero-Permission Backups & Printable Day Sheet:** Export and import schema-validated JSON backups (v2 per-weekday format with full backward compatibility for v1 single-value backups and missing fields) and generate a 1-page printable monochrome PDF Day Sheet via Android's Storage Access Framework.
- **Optional Privacy Lock:** Protect your planner locally with system biometrics/device PIN or an offline TrueDay PIN.

## Privacy & Offline Guarantee
- **Zero `INTERNET` permission** in `AndroidManifest.xml`.
- Only minimal local permissions: `POST_NOTIFICATIONS` (requested at runtime only when setting a reminder), `USE_BIOMETRIC` (for optional lock), and `RECORD_AUDIO` (requested at runtime only if you tap voice dictation).
- Zero servers, zero accounts, zero analytics, and zero ads. Everything stays strictly on your device.

## Tech Stack
- Kotlin, Jetpack Compose (Material 3), Edge-to-Edge `WindowInsets`
- MVVM + Unidirectional Data Flow (`StateFlow`)
- Room Database (v2 with non-destructive `MIGRATION_1_2`) + Jetpack DataStore Preferences (v3 with automatic settings upgrade)
- Dagger Hilt (KSP)
- WorkManager + Kotlinx Serialization + AndroidX Biometric + Native `PdfDocument`

## Building & Testing
1. Open the project in Android Studio (Ladybug or newer, JDK 17).
2. Let Gradle sync automatically.
3. Run the `app` configuration on an Android device or emulator running Android 8.0 (API 26) or higher.
4. Run the core unit test suite:
   ```bash
   ./gradlew :app:testDebugUnitTest --tests "*.TrueDayCoreLogicTest"
   ```
