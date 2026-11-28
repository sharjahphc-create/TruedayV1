# Changelog

All notable changes to TrueDay are documented in this file.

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
