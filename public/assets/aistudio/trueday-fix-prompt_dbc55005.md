You are working on my existing Android app "TrueDay" (Kotlin, Jetpack Compose, Room, DataStore, Hilt, WorkManager). The repo is github.com/sharjahphc-create/TruedayV1. I have no coding background, so explain everything in simple language, tell me exactly which files changed, and give exact steps for how to run and test things.

An independent code review found the problems below. Fix them in five phases, in the order given. After each phase: list exactly which files you changed, give me complete updated files, run the tests and show the results honestly (say clearly if a test needs a phone or emulator and how I run it), list what I must check by hand, then STOP and wait for me to say "continue". Do not start the next phase early. If something cannot be done safely, say so and propose a simpler option instead of shipping something fragile. Do not claim anything is 100% safe or guaranteed to pass Google review.

CURRENT STATE OF THE CODE (verify this first and tell me if anything is different)
- Room database is already at version 2. Migration 1 to 2 exists and only adds the column isSample. The app has a backup file format at schema version 2 (import accepts 1 and 2).
- AppModule still uses fallbackToDestructiveMigration(dropAllTables = false), and exportSchema = false.
- Planner items have no lastModified time, no deleted flag, and no actual-duration fields. Deleting is permanent.
- applicationId is com.aistudio.trueday.mnbvxz and the namespace is com.example.
- Leftovers from a Google AI Studio template: metadata.json declares MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API, .env.example mentions a Gemini key, and the secrets and google.services Gradle plugins are applied.
- Voice dictation can fall back to a non-on-device recognizer, and RECORD_AUDIO is declared.
- "Today" is taken from LocalDate.now() when state is created, and the code calls the clock directly in about 29 places. There is no "day starts at" setting.
- Available hours per weekday, plain-text quick-add, onboarding with sample tasks, and accessibility work already exist. Do not break them.

MY DECISIONS
- Permanent application ID: com.elisha.trueday.app. Also rename the namespace and Kotlin packages from com.example to com.elisha.trueday.app.
- Voice: on-device speech recognition ONLY. If the phone cannot do it on-device, hide the microphone button. Never fall back to online recognition.
- Android Auto Backup: keep it ON deliberately (it helps restore my data on a new phone), with explicit rules, and tell me exactly what is backed up and what the privacy policy must say.
- Everything stays free. No INTERNET permission. No analytics or tracking.

--------------------------------------------------
PHASE 1: IDENTITY AND CLEANUP (do this first, before touching the database)
--------------------------------------------------
Doing this first avoids renaming files again after the database work.
1. Change applicationId and namespace/package to com.elisha.trueday.app everywhere (manifest, Gradle, Hilt, Room, tests, resources). Confirm it builds.
2. Tell me, in plain steps, that the new ID installs as a DIFFERENT app next to the old one, so my current test data does not carry over automatically. Give me exact steps: export a backup from the old app first, install the new one, import the backup, check everything, then uninstall the old one. Make sure the new app can import the old app's backup file.
3. Remove template leftovers I do not use: the Gemini capability in metadata.json, the Gemini text in .env.example, the secrets Gradle plugin, and the google.services plugin (only if nothing uses them). Confirm nothing else breaks.
4. Release signing: explain in plain steps how to create an upload keystore, where to store it safely (never in GitHub), how to build a signed release bundle, and recommend Play App Signing. Keep passwords out of the repo.
5. Licenses: list the license of every font (Inter, JetBrains Mono, Space Grotesk), icon, and library. Add a LICENSES or open source notices file and an in-app "About / Licenses" entry. Flag any asset whose license you cannot confirm. Check whether the .jpg icon in the drawable folder is used; if not, tell me and propose removing it.
6. Update README.md (permissions, voice, backup, build steps) and CHANGELOG.md.
7. Remind me to make the GitHub repository private in repo Settings.

--------------------------------------------------
PHASE 2: PROTECT USER DATA
--------------------------------------------------
8. Remove fallbackToDestructiveMigration completely. A missing migration must fail loudly in testing, never silently erase data.
9. Turn on schema export (exportSchema = true), configure the schema folder in Gradle, and keep the schema files in the repo.
10. Write Migration 2 to 3 (NOT 1 to 2) that keeps every existing row and adds:
    - lastModifiedEpochMs (backfill with the completed time if present, otherwise the created time)
    - isDeleted (default false)
    - actualDurationMinutes (nullable, never invent a value)
    - estimateAtCompletionMinutes (nullable)
    - isEstimateUserSet (existing rows are set to true so old data is not relabeled wrongly). Add this field now so a later change does not need another migration, but do not change any screen to use it yet.
    Apply lastModified and isDeleted to day templates too.
11. Soft delete: deleting marks isDeleted = true and updates lastModified. Hide deleted items from every screen, query, count, reminder, PDF, and widget-like summary. Undo must still work. Add a safe purge for items deleted more than 30 days ago. Sample tasks follow the same rule.
12. Update lastModified whenever an item is created, edited, completed, snoozed, moved, or restored.
13. Backup file: bump the backup schema version to 3. Import must accept versions 1, 2, and 3 (upgrading older data automatically) and refuse only files NEWER than the app understands, with a clear friendly message. Export the new fields and tolerate missing fields.
14. Tests (must exist and pass; if they need an emulator or phone, tell me the exact steps):
    - A REAL migration test: build an actual version 2 database with sample rows, run Migration 2 to 3, and verify every row and field survived (use Room's migration test tools).
    - Importing old v1, v2 and new v3 backups works; empty, damaged, and too-new files show a message and change nothing.
    - Soft-deleted items disappear from lists but remain in the database; Undo works.
    - Export then import gives identical data.

--------------------------------------------------
PHASE 3: TIME HANDLING
--------------------------------------------------
15. Introduce one injectable clock (and time zone) used everywhere instead of calling LocalDate.now() and similar directly. Show me the list of places you replaced.
16. Add a "Day starts at" setting (default 4:00 AM). "Today" means the day containing now minus that offset.
17. Make "Today" refresh while the app is open and when it comes back to the foreground, so leaving the app open past the day boundary never shows yesterday as today. Keep the selected date sensible if I was looking at another day.
18. Tests: day boundary at midnight and at the custom start hour, daylight saving start and end, a time zone change, leap day, month end, and a repeating task across those boundaries.

--------------------------------------------------
PHASE 4: PRIVACY AND PERMISSIONS HONESTY
--------------------------------------------------
19. Voice: implement on-device-only recognition as described above. Request the microphone permission only at my first tap on the microphone. Hide the button when on-device recognition is unavailable. Remove the fallback to the regular recognizer and explain any limits (for example, language packs).
20. Auto Backup: add explicit backup and data extraction rules. Back up the planner database and settings, exclude anything temporary, and explain in plain language what goes to my Google account. Make sure a restored database from Auto Backup opens correctly with the migrations.
21. Give me a final permissions table: each permission, when it is requested, why, and what happens if denied.
22. Draft a plain-language privacy policy that matches EXACTLY what the app does (local storage, files I save myself such as backup and PDF, Android Auto Backup, microphone only for voice, no analytics, no ads, no servers). Do not say "data never leaves the device" if Auto Backup is on. Include draft answers for the Google Play Data safety form.

--------------------------------------------------
PHASE 5: REMINDERS AND TEST QUALITY
--------------------------------------------------
23. Reminders: keep WorkManager only if slightly late reminders are acceptable. Tell me honestly how battery saving can delay them. Search the web for the CURRENT Google Play and Android rules for exact alarms and tell me whether this app may use them. Do not add an exact-alarm permission unless it is clearly allowed. Add an honest line in Settings such as "Reminders may arrive a few minutes late when battery saving is on."
24. Reschedule reminders after a phone restart, a time zone or clock change (use whatever Android currently allows, and reschedule when the app opens or resumes), and when an item is edited, completed, snoozed, or deleted.
25. Tests: reminder scheduling math with the injected clock, the deferred counter (3 postponements, no repeated nagging), repeating tasks across month ends and weekdays, and Reality Tax at 0, 50, 100, and 150 percent load.
26. Replace the empty template example tests with real ones or remove them. For the tests that scan source code with text patterns (like the icon check), say which ones are only text scans, and add at least a few real UI tests for the Today screen, the Realistic Day Bar, and onboarding if they can run reliably.
27. Run the full test suite, show me the results, and list any test you could not run and why.

AFTER ALL PHASES
- Give me a hand-test checklist for a real phone: reminders with the screen off, backup restore after reinstall, upgrade from my old app with my existing data, leaving the app open past the day boundary, changing the time zone, and turning voice on and off.
- Give me exact GitHub steps to commit with a clear message and a tag like "v1.0-fixes".
- Tell me which items still need my decision or a real-phone test. Do not call the app finished.
