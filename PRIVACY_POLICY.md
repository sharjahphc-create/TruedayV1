# TrueDay Privacy Policy

**Last updated:** November 28, 2026  
**App Name:** TrueDay  
**Package ID:** `com.elisha.trueday.app`

TrueDay is a free, offline-first daily planner. This policy describes, in plain language, exactly how TrueDay handles your information.

---

## 1. No Developer Servers, Accounts, Ads, or Tracking

- TrueDay does **not** declare Android's `INTERNET` permission. The app cannot connect to the internet on its own.
- TrueDay has **no** developer servers, **no** user accounts, **no** analytics, **no** crash-reporting SDKs, **no** advertisements, and **no** third-party data sharing.
- The developer does not collect, receive, view, or sell your tasks, notes, templates, schedule, or voice audio.

---

## 2. Where Your Data Is Stored

1. **On your device (Local Storage):**
   - Your tasks, subtasks, notes, repeating rules, day templates, and planner settings are stored locally on your phone inside Android's private app storage (a local Room SQLite database named `trueday_offline.db` and a Jetpack DataStore preferences file named `trueday_settings.preferences_pb`).
2. **Android Auto Backup & Device Transfer (Controlled by Android & Your Phone Settings):**
   - TrueDay keeps Android's built-in **Auto Backup** and **Device-to-Device Transfer** enabled so your planner can restore automatically when you switch phones or reinstall the app.
   - TrueDay uses explicit allowlist rules (`backup_rules.xml` and `data_extraction_rules.xml`) so **only** your planner database (`trueday_offline.db`) and your TrueDay settings (`trueday_settings.preferences_pb`, which includes your salted-and-hashed Privacy Lock PIN if you set one) are eligible for backup. Temporary files, caches, and background reminder queues are excluded.
   - If Android Backup is turned on in your phone's system settings, Android backs up those two files to your personal **Google account** (encrypted and governed by Google's Android Backup service and your Google account settings). Because Android Auto Backup can copy those files to your Google account, TrueDay does **not** claim that your data can never leave your device.
   - You can turn Android Auto Backup off at any time in your phone's **Settings → Google → Backup** (or **Settings → System → Backup**).
3. **Files You Save Yourself (JSON Backups & Printable PDFs):**
   - When you tap **Export JSON Backup** or **Export Printable Day Sheet (PDF)** in TrueDay's Settings, Android's system file picker (Storage Access Framework) lets you choose where to save the file (for example, local Downloads, SD card, or a cloud drive folder you pick).
   - TrueDay only writes to the specific file you select and does not request broad storage permissions. Any file you save outside TrueDay is under your control.

---

## 3. Permissions TrueDay Requests

- **Microphone (`RECORD_AUDIO`) — Optional, requested only on first tap of the microphone button:**
  - Used solely for optional **on-device** voice dictation in Quick Add and task notes.
  - TrueDay uses Android's **on-device speech recognizer only** (`SpeechRecognizer.createOnDeviceSpeechRecognizer`, available on Android 12+ when an on-device engine is present) and **never falls back to online speech recognition**. If your phone does not support on-device recognition, the microphone button is hidden and this permission is never requested.
  - TrueDay never records, saves, or uploads audio files. Spoken words are converted to text on your device and placed in the text field so you can edit or save them.
- **Notifications (`POST_NOTIFICATIONS`) — Optional, requested only when you schedule a reminder (Android 13+):**
  - Used solely to show local reminder notifications on your phone for tasks and events that you gave a clock time. Reminders use Android's WorkManager (not exact alarm permissions) and may arrive a few minutes late when battery saving is enabled.
- **Run at Startup (`RECEIVE_BOOT_COMPLETED`) — Normal install-time permission (no popup):**
  - Used solely to re-schedule your existing local offline reminders automatically after your phone restarts. It does not connect to the internet or collect any data.
- **Biometrics / Device Credentials (`USE_BIOMETRIC`) — Optional, used only if you enable Privacy Lock:**
  - Used to unlock TrueDay with Android's system fingerprint, face unlock, or screen lock prompt. TrueDay only receives a yes/no unlock result from Android and never accesses raw biometric data.

---

## 4. Deleting Your Data

- You can delete individual tasks or templates inside TrueDay (deleted items are hidden immediately, remain restorable via Undo, and are permanently purged from local storage after 30 days).
- You can erase all local TrueDay data at any time by clearing the app's storage in Android **Settings → Apps → TrueDay → Storage → Clear storage** or by uninstalling the app.
- If Android Auto Backup is enabled on your phone, you can also delete cloud app backups from your Google Drive / Android Backup settings.

---

## 5. Children's Privacy

TrueDay is a general-audience daily planner and does not knowingly collect personal information from anyone, including children.

---

## 6. Changes & Contact

If TrueDay's data practices ever change (for example, if an optional sync feature is added in a future release), this Privacy Policy will be updated before that version is released.

For privacy questions, contact the developer at the support email listed on TrueDay's Google Play store listing.

---

# Draft Answers for the Google Play Data Safety Form

> **Important honest note:** Google Play reviews the Data Safety form alongside your APK/AAB manifest, code, and privacy policy URL. Review every question inside Play Console carefully before submitting, as Google occasionally updates form wording.

1. **Does your app collect or share any of the required user data types?**
   - **Recommended answer:** **No**
   - **Why:** In Google Play's Data Safety definitions, "collect" means transmitting data off the user's device **to the developer or a third party via the app**, and "share" means transferring data to third parties. TrueDay declares **no `INTERNET` permission**, runs **no** analytics/ads/crash SDKs, uses **on-device-only** speech recognition (with no online fallback), and only writes user-initiated exports via Android's Storage Access Framework. Android OS Auto Backup is a system-level backup feature managed by the user's Android settings and personal Google account, not developer data collection—and it is disclosed openly in the Privacy Policy above.
2. **Is all of the user data collected by your app encrypted in transit?**
   - *(Not applicable when "No" is selected above.)*
3. **Do you provide a way for users to request that their data is deleted?**
   - *(Not applicable when "No" is selected above; users can still clear/uninstall local data and manage Android Backup in device settings.)*
4. **Permissions declaration notes (if Play Console asks about manifest permissions):**
   - `RECORD_AUDIO`: Used strictly for optional on-device voice dictation when the user taps the microphone button; hidden on unsupported devices; zero online fallback; no audio stored.
   - `POST_NOTIFICATIONS`: Used only for local task/event reminders set by the user.
   - `RECEIVE_BOOT_COMPLETED`: Normal install-time permission used only to reschedule existing local offline reminders after a device restart.
   - `USE_BIOMETRIC`: Used only if the user enables the optional in-app Privacy Lock.
   - `INTERNET`, `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM`: Not declared.
