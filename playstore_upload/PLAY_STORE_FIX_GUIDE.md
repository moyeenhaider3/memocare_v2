# Google Play Rejection Fix & Upload Guide — MemoCare (`io.github.moyeenhaider3.memocare`)

## Summary of Both Rejections & How They Are Fixed

1. **Inaccurate Health Apps Declaration**
   - **Cause:** MemoCare includes medication reminders (`Medication / Routine Name (e.g., Paracetamol)`, `Category: Medical`), so Google Play requires **Medication and Treatment Management** to be declared in the Health Apps Declaration form.
   - **Fix:** Update the Health Apps Declaration in Google Play Console (see Step 1 below).

2. **Misleading Claims — App Store Listing Mismatch (Hi-res Icon & Launch Icon)**
   - **Cause:** Your Play Store listing (`en-GB` / default) had the old chain-link + heart icon, while the rebranded app uses the teal heart + clock icon (`MemoCare`, `app/src/main/res/drawable/memocare_app_icon.png`).
   - **Fix:** Upload `playstore_upload/icons/hi_res_icon_512x512.png` as your Play Store Hi-res icon and replace your store screenshots with `playstore_upload/screenshots/*.png` so the store listing matches the installed app 100%.

---

## Step-by-Step Procedure in Google Play Console

### Step 1: Fix Health Apps Declaration
1. Open **Google Play Console** → select **MemoCare: Meds & Reminders**.
2. Go to **Policy & programs** → **App content** → **Health apps** (or click the **Health apps declaration** link from the rejection email).
3. Select that your app provides health features, and check:
   - **`Medication and Treatment Management`** ✅
4. Review any other categories and ensure **only** applicable categories are selected (do not leave it undeclared).
5. Save your changes.

### Step 2: Fix Store Listing Mismatch (Icon, Name & Screenshots)
1. Go to **Grow users** → **Store presence** → **Main store listing** (and check **Custom store listings** / **en-GB** or any other translated listings!).
2. **App name:** Keep `MemoCare: Meds & Reminders` (or `MemoCare` — the installed `app_name` in `strings.xml` is `MemoCare`). Make sure `en-GB` and `en-US` match.
3. **App icon (512 × 512 PNG):**
   - Upload `playstore_upload/icons/hi_res_icon_512x512.png`.
   - This is the exact 512×512 source of the installed launcher icon (`app/src/main/res/drawable/memocare_app_icon.png`).
4. **Phone screenshots:**
   - Remove the old screenshots and upload the 6 new screenshots from `playstore_upload/screenshots/`:
     1. `01_onboarding.png` — Onboarding ("Smart Reminders Made Simple")
     2. `02_dashboard.png` — Daily Care Progress Dashboard
     3. `03_connected_chains.png` — My Connected Chains Flow
     4. `04_add_reminder.png` — Add Connected Reminder (Medical / Routine linking)
     5. `05_compliance_log.png` — Compliance Log & History
     6. `06_premium.png` — MemoCare Gold Premium
5. Save the store listing (and repeat for any **en-GB** or other localized store listings if they override the icon/screenshots).

### Step 3: Build & Upload the Signed Release App Bundle (`.aab`)
- Signing is already configured in `key.properties` + `memocare.jks` + `app/build.gradle.kts`.
- **One remaining item:** Place your Firebase `google-services.json` file at `app/google-services.json`, then run:
  ```bash
  JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew bundleRelease
  ```
- Upload the generated `app/build/outputs/bundle/release/app-release.aab` to **Release** → **Production** (or your active track) in Play Console.
- Note: Make sure `versionCode` in `app/build.gradle.kts` (currently `2`) is higher than the last uploaded build on Play Console.

### Step 4: Submit for Review
1. Go to **Publishing overview** in Google Play Console.
2. Confirm all changes (Health apps declaration, Store listing icon/screenshots, and new `.aab` release if applicable) are listed under **Changes ready to send for review**.
3. Click **Send changes for review**.

---

## Suggested Store Listing Text (Optional Reference)

- **App name:** `MemoCare: Meds & Reminders`
- **Short description (max 80 chars):**
  `Chain daily medication & care reminders to meals and routines—never miss a dose.`
- **Full description highlights:**
  - **Connected Care Chains:** Link medications, hydration, and daily care tasks to routine anchors like breakfast, lunch, or bedtime.
  - **Step-by-Step Task Ordering:** Schedule sequential reminders so one task follows another automatically.
  - **Direct Full-Screen Alerts:** Optional visual takeover alerts so important medication reminders aren't missed.
  - **Compliance Log:** Track completed, skipped, and snoozed tasks in one place.
  - **Caregiver Support:** Share updates and keep daily routines organized.
