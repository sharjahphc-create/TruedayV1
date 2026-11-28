# TrueDay — Open-Source Licenses & Asset Notices

TrueDay (`com.elisha.trueday.app`) uses the following open-source fonts, icons, and libraries.
Every third-party library and font listed below is free and open-source.

---

## 1. Bundled Fonts (`app/src/main/res/font/`)

All three fonts are distributed under the **SIL Open Font License, Version 1.1 (OFL-1.1)**:

1. **Inter** (`inter.ttf`)
   - Copyright: The Inter Project Authors (Rasmus Andersson)
   - License: SIL Open Font License 1.1 (OFL-1.1)
   - Source: https://github.com/rsms/inter / Google Fonts

2. **JetBrains Mono** (`jetbrains_mono.ttf`)
   - Copyright: JetBrains s.r.o.
   - License: SIL Open Font License 1.1 (OFL-1.1)
   - Source: https://github.com/JetBrains/JetBrainsMono / Google Fonts

3. **Space Grotesk** (`space_grotesk.ttf`)
   - Copyright: The Space Grotesk Project Authors (Florian Karsten)
   - License: SIL Open Font License 1.1 (OFL-1.1)
   - Source: https://github.com/floriankarsten/space-grotesk / Google Fonts

> **Verification note:** The `.ttf` font files in `app/src/main/res/font/` were bundled without individual `OFL.txt` sidecar files in the repository. Their upstream licenses are SIL OFL 1.1. Before publishing to Google Play, you may optionally re-download the official release archives from the links above to keep exact checksums and original copyright files alongside the fonts.

### SIL Open Font License 1.1 Summary
The fonts may be bundled, embedded, redistributed, and used freely in personal and commercial apps, provided the fonts themselves are not sold by themselves and this copyright/license notice is included.

---

## 2. Icons & Visual Assets

1. **Material Symbols / Material Icons** (`androidx.compose.material:material-icons-core`, `material-icons-extended`)
   - Copyright: Google LLC
   - License: **Apache License, Version 2.0**

2. **App Launcher Icon (`app/src/main/res/drawable/ic_trueday_icon_1795801933148.jpg` and `mipmap-*/ic_launcher*.png`) — LICENSE FLAGGED FOR REVIEW**
   - Status: **Used** by `app/src/main/res/drawable/ic_launcher_foreground.xml` as the adaptive launcher icon foreground and monochrome layer.
   - Provenance / License Warning: This raster `.jpg` image was generated inside Google AI Studio during initial app creation and has **no separate third-party open-source license file**. Additionally, because it is a `.jpg` (no transparency), Android 13+ themed monochrome icons may render it as a solid square.
   - Recommendation before Google Play release: Replace `ic_trueday_icon_1795801933148.jpg` with a clean custom Android VectorDrawable XML icon you create or commission, and then delete the `.jpg` file.

---

## 3. Runtime Libraries (Packaged in the App)

All runtime libraries below are licensed under the **Apache License, Version 2.0** (https://www.apache.org/licenses/LICENSE-2.0):

| Library | Artifact / Group | Author / Maintainer | License |
|---|---|---|---|
| Kotlin Standard Library | `org.jetbrains.kotlin` | JetBrains s.r.o. | Apache 2.0 |
| Kotlinx Coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-*` | JetBrains s.r.o. | Apache 2.0 |
| Kotlinx Serialization JSON | `org.jetbrains.kotlinx:kotlinx-serialization-json` | JetBrains s.r.o. | Apache 2.0 |
| Jetpack Compose (UI, Graphics, Material 3, Tooling) | `androidx.compose.*` | Google / AOSP | Apache 2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | Google / AOSP | Apache 2.0 |
| AndroidX AppCompat | `androidx.appcompat:appcompat` | Google / AOSP | Apache 2.0 |
| AndroidX Biometric | `androidx.biometric:biometric` | Google / AOSP | Apache 2.0 |
| AndroidX Core KTX | `androidx.core:core-ktx` | Google / AOSP | Apache 2.0 |
| AndroidX DataStore Preferences | `androidx.datastore:datastore-preferences` | Google / AOSP | Apache 2.0 |
| AndroidX Lifecycle (Runtime, ViewModel, Compose) | `androidx.lifecycle:lifecycle-*` | Google / AOSP | Apache 2.0 |
| AndroidX Navigation Compose | `androidx.navigation:navigation-compose` | Google / AOSP | Apache 2.0 |
| AndroidX Room (Runtime, KTX) | `androidx.room:room-*` | Google / AOSP | Apache 2.0 |
| AndroidX WorkManager | `androidx.work:work-runtime-ktx` | Google / AOSP | Apache 2.0 |
| AndroidX Hilt Navigation Compose | `androidx.hilt:hilt-navigation-compose` | Google / AOSP | Apache 2.0 |
| Dagger Hilt | `com.google.dagger:hilt-android` | Google LLC | Apache 2.0 |

---

## 4. Build & Test Libraries (Not Packaged in Release APK/AAB)

| Library | License |
|---|---|
| JUnit 4 (`junit:junit`) | Eclipse Public License 1.0 (EPL-1.0) |
| Robolectric (`org.robolectric:robolectric`) | MIT License |
| AndroidX Test / JUnit / Runner / Espresso / Compose UI Test | Apache License 2.0 |
| AndroidX Room Testing (`androidx.room:room-testing`) | Apache License 2.0 |
| Kotlinx Coroutines Test | Apache License 2.0 |
| Android Gradle Plugin & KSP | Apache License 2.0 |

---

## Apache License 2.0 Notice
Licensed under the Apache License, Version 2.0 (the "License"); you may not use the Apache-licensed components listed above except in compliance with the License. You may obtain a copy of the License at:

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language governing permissions and limitations under the License.
