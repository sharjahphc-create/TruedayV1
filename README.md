# TrueDay

**A planner that tells you the truth about your day.**

TrueDay is a 100% free, private, offline-first Android planner built with Kotlin and Jetpack Compose in a strict high-contrast monochrome aesthetic.

## Core Features
- **Realistic Day Bar:** Set available daily hours (`1h–16h` in `30m` increments), see tabular Available vs. Planned time, and toggle the **+15% Reality Tax** transition buffer.
- **Overload Honesty & Balance My Day:** Never blocks adding tasks; displays a calm high-contrast overload status card and one-tap suggestions to move lower-priority tasks to tomorrow.
- **One-In, One-Out Guardrail:** Prompts you to swap an existing task to tomorrow (or keep both anyway) when adding work past 100% capacity.
- **Rough Day Mode:** Instant 2-hour cap filtering Today down to only your **Top 3 Priorities**.
- **Rapid-Logging Quick-Add Bar:** 100% offline Bullet-Journal parser supporting `[]` Tasks, `@` / `o` Fixed Events, `-` Quick Notes (`0 min`), dates (`tomorrow`, weekdays), times (`5pm`), durations (`30m`, `1.5h`), and priorities (`!high`, `!low`) with live editable preview chips.
- **Brain Dump Inbox & Reusable Day Templates:** Keep unscheduled thoughts out of Today's time math and apply saved routines in one tap.
- **Deferred Counter (`↻`):** Tracks postponements and offers a calm reflection prompt at `3+` deferrals to break down, keep, or delete the task.
- **Zero-Permission Backups & Printable Day Sheet:** Export/import schema-validated JSON backups and generate a high-contrast 1-page printable monochrome PDF Day Sheet via Android's Storage Access Framework.
- **Optional Biometric / PIN Privacy Lock:** Protects your day locally using AndroidX `BiometricPrompt`.

## Privacy & Offline Guarantee
- **Zero `INTERNET` permission** in `AndroidManifest.xml`.
- Only `POST_NOTIFICATIONS` (requested at runtime solely when setting a reminder) and `USE_BIOMETRIC`.
- Zero servers, zero accounts, zero analytics, zero ads.

## Tech Stack
- Kotlin, Jetpack Compose (Material 3), Edge-to-Edge WindowInsets
- MVVM + Unidirectional Data Flow (`StateFlow`)
- Room Database + Jetpack DataStore (Preferences)
- Dagger Hilt (KSP)
- WorkManager + Kotlinx Serialization + AndroidX Biometric + Native `PdfDocument`

## Building
1. Open the project in Android Studio (Ladybug or newer, JDK 17).
2. Let Gradle sync automatically.
3. Run the `app` configuration on an Android emulator or device running Android 8.0 (API 26) or higher.
