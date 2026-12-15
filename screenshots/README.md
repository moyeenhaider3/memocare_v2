# MemoCare Visual Reference & Screenshot Capture Guide

> **Audience:** AI agents (including Antigravity), product designers, and marketing/content creators capturing, auditing, and reusing MemoCare app screenshots for **Google Play Store listings, landing pages, social campaigns, and QA visual regression**.

---

## 1. Quick-Start Playbook for Autonomous Agents (Antigravity)

MemoCare ships with a **zero-emulator, deterministic screenshot pipeline** backed by prefilled non-PHI test data (`ScreenshotTestFixtures.kt`) and a 55-shot Roborazzi Compose test suite (`MemoCareScreenshotsTest.kt`), plus a companion live-device **ADB helper** for optional framed or real-hardware captures.

### Path A (Recommended): One-Command Automated Capture (Zero Emulator)

Run from the repository root:

```bash
./screenshots/capture_screenshots.sh --mode roborazzi
```

What this command does automatically:
1. Seeds deterministic, prescription-safe demo data in an in-memory Room database + ViewModel cloud state (no live Firebase account, Play Billing session, or emulator required).
2. Renders all **55 documented screens, dialogs, UI states, and accessibility/theme showcases** at `412dp × 915dp @ 420dpi` (`1080 × 2400px`, standard Play Store portrait phone resolution).
3. Saves every PNG directly to `screenshots/<feature_domain>/<deterministic_filename>.png`.
4. Generates and verifies **`screenshots/manifest.json`** (machine-readable index of all 55 assets with file paths, personas, marketing placements, caption hooks, file existence, and byte sizes). Exits non-zero if any expected PNG is missing or empty.

### Path B: Live Android Emulator / Device Capture (ADB Helper)

Use this path only if you need live Android status bars, OS permission dialogs, or real-device framing:

```bash
# 1. Enable clean 09:41 Demo Mode (full Wi-Fi/battery, no notifications, 0x animations)
./screenshots/capture_screenshots.sh --mode adb demo-on

# 2. Navigate to the target screen using the Navigation / testTag hints in Section 4, then capture:
./screenshots/capture_screenshots.sh --mode adb capture 03_patient_today/01_today__active_spotlight_and_chain__light_md.png

# 3. Verify all 55 paths & refresh screenshots/manifest.json
./screenshots/capture_screenshots.sh --mode adb verify

# 4. Restore normal status bar and animations when finished
./screenshots/capture_screenshots.sh --mode adb demo-off
```

### Machine-Readable Index for Downstream Content Agents

After capture, read **`screenshots/manifest.json`** to programmatically select screenshots by `domain`, `persona` (`Patient` / `Caregiver` / `Both`), `theme` (`light` / `dark` / `hc`), `text_size` (`md` / `xl`), `play_store_slot` (`1`–`8`), or `marketing_use`.

---

## 2. Folder Taxonomy & Deterministic Naming Convention

### Directory Structure

```text
screenshots/
├── README.md                          # This guide
├── capture_screenshots.sh             # Roborazzi + ADB capture & manifest CLI
├── manifest.json                      # Auto-generated JSON catalog of all 55 assets
├── 01_onboarding_and_auth/            # Sign-in, Role Chooser, First Reminder, Family Code, Permissions (6)
├── 02_family_pairing/                 # Caregiver Wizard, HTTPS Invite Link, Consent Approval (6)
├── 03_patient_today/                  # Active Today, Empty, All-Done, Just Happened?, Paused, Chains, Bottom Nav (10)
├── 04_patient_routines_and_alert/     # Linked Chains, Safe Templates, Manual Builder Steps 1–3, Spoken Alarm (8)
├── 05_patient_history_and_settings/   # Adherence & Free Doctor PDF, Care Circle, Visual Comfort/Voice, Guide (5)
├── 06_caregiver_mode/                 # Overview states, Multi-Parent & Bottom Nav, Alerts, Routines, Logs, Modals (11)
└── 07_pricing_system_and_themes/      # Transparent Paywall (Trial/Free/Pro), Upgrade Modals, Dark & HC-XL Showcases (9)
```

### Filename Pattern

```text
<seq>_<screen_slug>__<state_slug>__<theme>_<textsize>.png
```

| Token | Allowed Values | Meaning |
| :--- | :--- | :--- |
| `<seq>` | `01`–`10` | Canonical sort order within each feature folder |
| `<screen_slug>` | `snake_case` | Composable or modal name (e.g., `today`, `caregiver_overview`, `alert_takeover`) |
| `<state_slug>` | `snake_case` | Exact UI state rendered (e.g., `active_spotlight_and_chain`, `offline_6h_warning`) |
| `<theme>` | `light`, `dark`, `hc` | `MemoCareThemeMode`: `WARM_LIGHT` (`light`), `WARM_NIGHT` (`dark`), `HIGH_CONTRAST` (`hc`) |
| `<textsize>` | `md`, `lg`, `xl` | Typography scale: `Medium` (`md`), `Large` (`lg`), `Extra Large` (`xl`) |

### Visual Matrix Policy
- **Baseline Coverage:** All functional screens, empty states, alerts, and dialogs are captured in **Warm Light + Medium Text (`light_md`)** (except full-screen `AlertTakeoverScreen`, which uses its signature deep contrast dark canvas `dark_md`).
- **Showcase Variations (`07_pricing_system_and_themes/`):** Dedicated captures highlight **Warm Night (`dark_md`)**, **High Contrast + Extra Large (`hc_xl`)**, and **Extra Large Spoken Alarm (`dark_xl`)** for accessibility and dark-mode marketing sections.

---

## 3. Safe Non-PHI Demo Data Specification

All prefilled test fixtures in `app/src/test/java/com/example/ScreenshotTestFixtures.kt` strictly adhere to medical-safety and privacy rules. **Content and marketing agents MUST preserve these conventions when writing captions, device-frame callouts, or alt-text:**

- **Zero real prescription drug names or clinical dosages:** Never display or mention real medication names (e.g., insulin brands, beta blockers, dosages in mg). Fixtures use neutral, human-friendly routine names:
  - *"Morning Routine Tablet"* (`08:00 AM` — with note *"Take with a full glass of water before breakfast."*)
  - *"After-Breakfast Supplement"* (linked `+30 min` after Morning Routine Tablet)
  - *"Midday Hydration Check-In"* (`01:00 PM` — Water)
  - *"Evening Routine Check-In"* (`08:30 PM` — Medical)
- **Fictional family personas:**
  - **Older Adult / Patient:** **Margaret** (paired Care Circle *"Margaret's Care Circle"*, fictional demo phone `+1 555-0148`)
  - **Adult Child / Caregiver:** **Sara** (with gentle family note: *"Good morning Mom! Calling you around 5 PM today — love, Sara."*)
  - **Demo Join Code & Invite Link:** `MC4K9P` and `https://moyeenhaider3.github.io/memocare/join?code=MC4K9P`
- **Deterministic clock:** Alert takeover screens lock the visual clock to `8:05 AM` (active alarm) and `9:41 AM` (5-second test alert) so regenerated screenshots remain diff-clean.

---

## 4. Complete Screen & State Catalog (55 Screenshots)

### Domain `01_onboarding_and_auth/` — Sign-In, Role Selection & Reliability Setup (6)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_auth__google_signin__light_md.png` | `AuthScreen` — Idle Google Sign-In | `light_md` | Both | Landing Page Trust, Onboarding | Warm cream welcome card, MemoCare identity, single high-contrast **Continue with Google** CTA (`auth_google_signin_button`). |
| `02_role_selection__default__light_md.png` | `RoleSelectionScreen` — Default Role Chooser | `light_md` | Both | Landing Page How It Works | Side-by-side/stacked large cards distinguishing **"For Myself (Patient)"** (`role_select_patient_card`) vs **"For a Loved One (Caregiver)"** (`role_select_caregiver_card`). |
| `03_role_selection__pending_invite_banner__light_md.png` | `RoleSelectionScreen` — Pending Invite Link Banner | `light_md` | Patient | Family Setup Deep-Link Proof | Top accent banner confirming invite code `MC4K9P` was detected from a shared HTTPS link before role confirmation. |
| `04_patient_onboarding__first_reminder__light_md.png` | `OnboardingScreen` — First Reminder Quick-Start | `light_md` | Patient | Onboarding Flow, Feature Spotlight | Guided first-routine card with quick meal-time presets and accessible primary CTA (`onboarding_save_button`). |
| `05_guided_permissions__checklist_and_test_alert__light_md.png` | `GuidedPermissionsScreen` — Alarm Reliability & Test Alert | `light_md` | Both | Reliability & Trust Proof | Step-by-step checklist for Exact Alarms, Notifications, Battery Unrestricted, Full-Screen Intent, plus the **5-Second Test Alert** trigger. |
| `06_patient_onboarding__enter_family_code__light_md.png` | `OnboardingScreen` — Enter 6-Character Family Code | `light_md` | Patient | Landing Page Family Setup, Onboarding | Patient taps *"My family sent me a 6-character code"* (`onboarding_have_family_code_button`) to type `MC4K9P` directly during onboarding. |

---

### Domain `02_family_pairing/` — Caregiver Setup Wizard & Consent-First Pairing (6)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_caregiver_wizard__step1_draft_reminders__light_md.png` | `CaregiverSetupWizardScreen` — Step 1 Draft Reminders | `light_md` | Caregiver | **Play Store Slot 4**, Landing Page | Caregiver enters Margaret's name, reviews pre-built draft reminders, and checks the **doctor prescription confirmation** checkbox (`wizard_prescription_checkbox`). |
| `02_caregiver_wizard__add_draft_dialog__light_md.png` | `AddDraftReminderDialog` — Add Draft Modal | `light_md` | Caregiver | Feature Detail, QA Reference | Clean modal dialog for adding a custom routine name, time, category, and instruction note to the draft invite bundle. |
| `03_caregiver_wizard__step2_share_https_link__light_md.png` | `CaregiverSetupWizardScreen` — Step 2 Share Link & Code | `light_md` | Caregiver | Landing Page Family Setup, Social | Displays generated 6-character invite code (`MC4K9P`), HTTPS App Link (`moyeenhaider3.github.io/memocare/join?code=MC4K9P`), and **Share via WhatsApp / SMS** button. |
| `04_join_circle__code_entry__light_md.png` | `JoinCareCircleScreen` — Code Entry & Active Drafts | `light_md` | Caregiver | Onboarding Flow, Feature Detail | Shows "Set Up for a Loved One" wizard entry, 6-character code input (`join_code_input`), and list of previously created pending invites. |
| `05_join_circle__pending_approval__light_md.png` | `JoinCareCircleScreen` — Waiting for Patient Consent | `light_md` | Caregiver | Privacy & Consent Proof | Calm confirmation card explaining the request was sent to Margaret and awaits her explicit tap on **Approve**. |
| `06_patient_invite_approval__consent_and_drafts__light_md.png` | `PatientInviteApprovalScreen` — Patient Consent & Preview | `light_md` | Patient | Privacy & Dignity Spotlight | Shows Sara's invite, full preview of the 2 drafted routines before importing, and big **Approve & Connect** / **Decline** buttons. |

---

### Domain `03_patient_today/` — Patient Daily Experience & Chain Safety (10)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_today__active_spotlight_and_chain__light_md.png` | `TodayScreen` — Active Routine Spotlight + Family Note | `light_md` | Patient | **Play Store Slot 1 (Hero)**, Landing Page Hero | Warm greeting, Sara's gentle family note banner, hero **Up Next** card (*After-Breakfast Supplement*) with large **Mark Done** CTA, and completed linked parent (*Morning Routine Tablet*). |
| `02_today__empty_zero_state__light_md.png` | `TodayScreen` — Empty Zero State | `light_md` | Patient | QA Reference, Onboarding | Clutter-free empty screen inviting the user to add their first daily routine (`empty_add_reminder_button`). |
| `03_today__all_done_celebration__light_md.png` | `TodayScreen` — All Done Today Celebration | `light_md` | Patient | Positive Social Proof, Landing Page | Reassuring completion banner confirming all 4 daily steps are complete with completed checklist summary below. |
| `04_today__consent_request_and_trial_notice__light_md.png` | `TodayScreen` — Consent Request & Trial Notice Banners | `light_md` | Patient | Trust & Transparency Proof | Displays incoming Caregiver join request card (**Approve** / **Decline**) plus transparent caregiver trial status notice on the patient's Today feed. |
| `05_skip_reason__dialog__light_md.png` | `SkipReasonDialog` — Skip Reason Picker | `light_md` | Patient | Caregiver Communication Detail | Large radio choices (*Already took it earlier*, *Feeling unwell*, *Ran out of supply*, *Doctor advised to skip*) with clear note that Care Circle will be informed. |
| `06_run_anyway__safety_warning_dialog__light_md.png` | `RunAnywaySafetyDialog` — Linked-Step Safety Warning | `light_md` | Patient | Medical Safety Proof, Feature Spotlight | Amber warning modal explaining *Morning Routine Tablet* was skipped, pausing *After-Breakfast Supplement* until the user explicitly confirms **Run Anyway**. |
| `07_today__just_happened_expanded__light_md.png` | `TodayScreen` — Expanded "Just Happened?" Meal Shifter | `light_md` | Patient | Landing Page Smart Routines, Feature Spotlight | Expanded live meal-shift panel (`just_happened_toggle`) letting seniors tap *Wake Up / Breakfast / Lunch / Dinner* when a meal runs late to auto-shift today's linked reminders. |
| `08_today__paused_today_banner__light_md.png` | `TodayScreen` — Alerts Paused for Today Banner | `light_md` | Patient | Comfort & Control Proof, QA Reference | Calm banner confirming today's alerts are paused with one-tap **Resume** button (`resume_today_button`). |
| `09_today__paused_chain_after_skip__light_md.png` | `TodayScreen` — Inline Paused Follow-Up Chain Card | `light_md` | Patient | Safety Proof, Landing Page Linked Routines | Shows the inline amber paused follow-up card (*After-Breakfast Supplement*) after *Morning Routine Tablet* was skipped, featuring the safe **Run Anyway** action (`run_anyway_2`). |
| `10_today__with_bottom_nav_shell__light_md.png` | `TodayScreen` + Patient Bottom Navigation Bar & FAB | `light_md` | Patient | Play Store Hero Alt, Full App Mockup | Full patient app chrome showing Today content alongside the **+ Add** FAB and 4 bottom tabs (*Today / Routines / Log / Settings*). |

---

### Domain `04_patient_routines_and_alert/` — Linked Chains, Templates & Full-Screen Spoken Alarm (8)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_routines__my_chains__light_md.png` | `RoutinesScreen` — My Routines Tab (Linked Chains) | `light_md` | Patient | **Play Store Slot 5**, Landing Page | Visual tree cards showing anchored root routines and indented `+30 min` linked follow-up chains (`routines_tab_my_routines`). |
| `02_routines__safe_templates__light_md.png` | `RoutinesScreen` — Safe Routine Templates Tab | `light_md` | Both | Feature Spotlight, Safety Proof | Non-prescriptive starter templates (Morning Follow-Up Chain, Twice-Daily Routine, Meal-Anchored Slot, Hydration) (`routines_tab_templates`). |
| `03_template__prescription_confirm_dialog__light_md.png` | `PrescriptionTemplateDialog` — Prescription Confirmation | `light_md` | Both | Medical Safety & Trust Proof | Requires users to review editable placeholders and check confirmation that timing matches their doctor's prescription before saving. |
| `04_manual_setup__step1_what__light_md.png` | `ManualSetupScreen` — Step 1 of 3 ("What?") | `light_md` | Patient | Feature Detail, Accessibility | Calm step-progress bar, large title field, and visual category selector chips (Medical, Meal, Water, Activity). |
| `05_alert_takeover__active_spoken_alarm__dark_md.png` | `AlertTakeoverScreen` — Active Spoken Full-Screen Alarm | `dark_md` | Patient | **Play Store Slot 2 (Hero)**, Landing Page Hero | High-visibility lock-screen takeover (`8:05 AM`), spoken voice replay & mute controls, routine title + note, next-step preview (`+30 min`), and giant **I DID IT**, **Snooze 10m**, and **Skip** controls. |
| `06_alert_takeover__test_alert_preview__dark_md.png` | `AlertTakeoverScreen` — 5-Second Test Alert Preview | `dark_md` | Both | Reliability Proof, Onboarding | Reassuring test-mode badge confirming the phone woke from lock screen and spoke aloud (`9:41 AM`). |
| `07_manual_setup__step2_when_and_chain__light_md.png` | `ManualSetupScreen` — Step 2 of 3 ("When & Chain") | `light_md` | Patient | Feature Detail, Landing Page Linked Routines | Trigger mode switcher (*Fixed Time*, *Around Meal*, *After Another Step*) with linked parent-step selector and delay offset picker (`trigger_mode_chained`). |
| `08_manual_setup__step3_notes_and_review__light_md.png` | `ManualSetupScreen` — Step 3 of 3 ("Repeat & Review") | `light_md` | Patient | Feature Detail, QA Reference | Weekly repeat day chips (`repeat_day_*`), plain-English summary card, and primary **Save Reminder** CTA. |

---

### Domain `05_patient_history_and_settings/` — Adherence Log, Doctor PDF & Visual Comfort (5)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_history__adherence_and_doctor_pdf__light_md.png` | `HistoryScreen` — 7-Day Adherence & Free Doctor PDF | `light_md` | Both | **Play Store Slot 6**, Landing Page | 7-day adherence summary ring/stats, prominent **Export Doctor Visit PDF (Always Free)** CTA, and chronological Done/Skipped entries with skip reasons. |
| `02_history__empty_state__light_md.png` | `HistoryScreen` — Empty Care Log | `light_md` | Patient | QA Reference | Calm empty log card shown before any routines have been completed or skipped. |
| `03_settings__comfort_and_care_circle__light_md.png` | `SettingsScreen` — Care Circle Code & Connected Family | `light_md` | Patient | Family Pairing & Privacy Proof | Patient-initiated Care Circle code (`MC4K9P`), WhatsApp/SMS share actions, incoming caregiver consent requests, and connected family list. |
| `04_guide__family_how_it_works__light_md.png` | `MemoCareGuideScreen` — In-App Family Guide | `light_md` | Both | Onboarding & Help Proof | Plain-English illustrated walkthrough cards explaining full-screen alarms, linked chains, Care Circle pairing, and alarm reliability checks. |
| `05_settings__visual_comfort_and_voice__light_md.png` | `SettingsScreen` — Visual Comfort, Voice & Pause Controls | `light_md` | Patient | Accessibility & Customization Proof | Scrolled Settings view showcasing Theme mode (*Warm Light / Warm Night / High Contrast*), Text Size (*Medium / Large / XL*), Spoken Voice speed, and Pause Today toggle. |

---

### Domain `06_caregiver_mode/` — Remote Caregiver Dashboard, Alerts & Controls (11)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_caregiver_overview__synced_healthy__light_md.png` | `CaregiverOverviewTab` — Synced & Healthy | `light_md` | Caregiver | **Play Store Slot 3 (Hero)**, Landing Page Hero | Live green **Last synced 10m ago** heartbeat pill, unread alert summary, today's completion ring, **Call** & **Send Note** quick actions, and live schedule. |
| `02_caregiver_overview__offline_6h_warning__light_md.png` | `CaregiverOverviewTab` — Phone Offline >6h Warning | `light_md` | Caregiver | Safety & Reliability Proof | Amber heartbeat alert banner warning that Margaret's phone hasn't synced in 7 hours, with one-tap **Call** recovery CTA. |
| `03_caregiver_overview__trial_ending_7d__light_md.png` | `CaregiverOverviewTab` — 30-Day Trial Ending Soon | `light_md` | Caregiver | Transparent Pricing Proof | Non-intrusive reminder banner noting 5 days remain in the free Caregiver Alerts trial, reassuring that live viewing remains free afterward. |
| `04_caregiver_overview__free_view_only__light_md.png` | `CaregiverOverviewTab` — Free View-Only Mode | `light_md` | Caregiver | Ethical Pricing Proof, Landing Page | Calm banner confirming Caregiver Alerts are paused after trial while live status viewing and Doctor Visit PDFs remain completely free. |
| `05_caregiver_alerts__unread_skipped_and_missed__light_md.png` | `CaregiverAlertsTab` — Unread Skipped & Missed Alerts | `light_md` | Caregiver | **Play Store Slot 7**, Landing Page | Prioritized unread cards showing a skipped step (*"Not feeling well today"*) and a missed morning reminder, with **Acknowledge** and **Call** buttons. |
| `06_caregiver_alerts__all_caught_up__light_md.png` | `CaregiverAlertsTab` — All Caught Up | `light_md` | Caregiver | Peace-of-Mind Social Post, QA | Warm empty alert state confirming all of Margaret's routines are on track. |
| `07_caregiver_routines__remote_chains_and_meals__light_md.png` | `CaregiverRoutinesTab` — Remote Routines & Meal Anchors | `light_md` | Caregiver | Landing Page Remote Management | Shows Margaret's active linked routine chains, toggle switches, **+ Add Reminder**, and editable Breakfast / Lunch / Dinner meal-time anchors. |
| `08_caregiver_log_settings__free_pdf_and_more__light_md.png` | `CaregiverLogAndSettingsTab` — Caregiver Log, PDF & More | `light_md` | Caregiver | Landing Page Doctor Report, Feature Detail | Full synced completion log, **Export Doctor Visit PDF (Free)** button, caregiver theme/text comfort controls, and Care Circle management. |
| `09_caregiver_send_note__dialog__light_md.png` | `SendFamilyNoteDialog` — Send Gentle Family Note | `light_md` | Caregiver | Emotional Hook Social Post, Landing Page | Modal with quick warm presets and custom note input that appears prominently on Margaret's Today screen. |
| `10_caregiver_remote_editor__dialog__light_md.png` | `RemoteReminderEditorDialog` — Remote Reminder Editor | `light_md` | Caregiver | Feature Detail, QA Reference | Caregiver modal for editing reminder title, time or parent-chain link (`+30 min`), category, and patient-facing notes. |
| `11_caregiver_overview__multi_parent_and_paused__light_md.png` | `CaregiverOverviewTab` + Caregiver Bottom Navigation Bar | `light_md` | Caregiver | Multi-Parent Care, Play Store Hero Alt | Shows multi-parent Care Circle chips (*Margaret* & *Arthur*), active **Paused Today** switch state, and the 4-tab Caregiver bottom bar (*Overview / Alerts [2] / Routines / Log & More*). |

---

### Domain `07_pricing_system_and_themes/` — Transparent Pricing, System Modals & Accessibility Showcases (9)

| File | Composable / State | Theme / Size | Persona | Marketing Use | Key Visual Focal Points & Trigger |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `01_paywall__active_30d_trial__light_md.png` | `PremiumPaywallScreen` — Active 30-Day Free Trial | `light_md` | Caregiver | Landing Page Pricing, Ethical Trust | Clearly highlights **"Patient phone is 100% Free Forever"**, active trial countdown (`24 days left`), and transparent Free vs. Caregiver Alerts comparison. |
| `02_paywall__post_trial_free_view_only__light_md.png` | `PremiumPaywallScreen` — Post-Trial Upgrade Plans | `light_md` | Caregiver | Pricing Comparison, QA Reference | Monthly vs. Yearly Caregiver Alerts plan cards while explicitly reiterating that live viewing and Doctor PDFs stay free. |
| `03_app_upgrade__optional_update_dialog__light_md.png` | `AppUpgradeDialog` — Optional Update Prompt | `light_md` | Both | QA Reference | Clean Material 3 dialog with release note summary, **Update Now**, and **Later** buttons. |
| `04_app_upgrade__force_update_dialog__light_md.png` | `AppUpgradeDialog` — Required Safety Update Prompt | `light_md` | Both | QA Reference | Non-dismissible safety update prompt without a cancel button, routing directly to Google Play. |
| `05_today__active_spotlight__dark_md.png` | `TodayScreen` — Warm Night (Dark) Showcase | `dark_md` | Patient | Landing Page Dark Mode, Social | Demonstrates MemoCare's warm charcoal night palette (`WARM_NIGHT`) with soft high-contrast cream typography. |
| `06_today__active_spotlight__hc_xl.png` | `TodayScreen` — High Contrast + Extra Large Showcase | `hc_xl` | Patient | **Play Store Slot 8 (Accessibility Hero)**, Landing Page | Maximum-contrast black/white/amber borders + Extra Large print proving zero text truncation or overlap for low-vision seniors. |
| `07_caregiver_overview__synced_healthy__dark_md.png` | `CaregiverOverviewTab` — Caregiver Warm Night Showcase | `dark_md` | Caregiver | Landing Page Dark Mode, Social | Late-night caregiver check-in view in comfortable Warm Night colors. |
| `08_alert_takeover__active_spoken_alarm__dark_xl.png` | `AlertTakeoverScreen` — Spoken Alarm at Extra Large Scale | `dark_xl` | Patient | Accessibility Spotlight, Landing Page | Full-screen spoken alarm rendered at Extra Large typography scale with generous touch targets (`>=48dp`). |
| `09_paywall__active_pro_subscriber__light_md.png` | `PremiumPaywallScreen` — Active Pro Subscriber | `light_md` | Caregiver | Subscription QA, Trust Proof | Active Caregiver Alerts Pro confirmation badge and one-tap **Manage Subscription** in Google Play. |

---

## 5. Marketing & Channel Asset Mapping Matrix

Use this quick-pick map when assembling external deliverables from `screenshots/`:

### Google Play Store Phone Screenshots (8 Recommended Slots)

| Slot | Recommended Screenshot | Suggested Headline Overlay |
| :--- | :--- | :--- |
| **1 (Hero)** | `03_patient_today/01_today__active_spotlight_and_chain__light_md.png` | *One Calm Screen for Daily Routines* |
| **2** | `04_patient_routines_and_alert/05_alert_takeover__active_spoken_alarm__dark_md.png` | *Full-Screen Spoken Alarms You Can't Miss* |
| **3** | `06_caregiver_mode/01_caregiver_overview__synced_healthy__light_md.png` | *Peace of Mind for Family — Anywhere* |
| **4** | `02_family_pairing/01_caregiver_wizard__step1_draft_reminders__light_md.png` | *Set Up on Your Phone. Send One Link.* |
| **5** | `04_patient_routines_and_alert/01_routines__my_chains__light_md.png` | *Smart Linked Chains Keep Steps in Order* |
| **6** | `05_patient_history_and_settings/01_history__adherence_and_doctor_pdf__light_md.png` | *Free 7-Day Adherence & Doctor Visit PDF* |
| **7** | `06_caregiver_mode/05_caregiver_alerts__unread_skipped_and_missed__light_md.png` | *Instant Missed & Skipped Routine Alerts* |
| **8** | `07_pricing_system_and_themes/06_today__active_spotlight__hc_xl.png` | *High Contrast & Extra Large Senior Print* |

### Landing Page Section Mapping

| Landing Page Section | Primary Asset | Supporting / Hover Asset |
| :--- | :--- | :--- |
| **Above-the-Fold Hero** | `03_patient_today/10_today__with_bottom_nav_shell__light_md.png` | `06_caregiver_mode/11_caregiver_overview__multi_parent_and_paused__light_md.png` |
| **Impossible-to-Miss Spoken Alarms** | `04_patient_routines_and_alert/05_alert_takeover__active_spoken_alarm__dark_md.png` | `01_onboarding_and_auth/05_guided_permissions__checklist_and_test_alert__light_md.png` |
| **Remote Family Setup & Consent** | `02_family_pairing/03_caregiver_wizard__step2_share_https_link__light_md.png` | `02_family_pairing/06_patient_invite_approval__consent_and_drafts__light_md.png` |
| **Smart Meal Shifting & Safety-First Chains** | `03_patient_today/07_today__just_happened_expanded__light_md.png` | `03_patient_today/09_today__paused_chain_after_skip__light_md.png` |
| **Senior Accessibility & Themes** | `07_pricing_system_and_themes/06_today__active_spotlight__hc_xl.png` | `05_patient_history_and_settings/05_settings__visual_comfort_and_voice__light_md.png` |
| **Free Doctor Reports & Honest Pricing** | `05_patient_history_and_settings/01_history__adherence_and_doctor_pdf__light_md.png` | `07_pricing_system_and_themes/01_paywall__active_30d_trial__light_md.png` |

---

## 6. Agent Visual Audit Checklist (Before Publishing Assets)

Before publishing or compositing any captured PNG into marketing graphics, verify:
1. **Manifest Integrity:** `screenshots/manifest.json` reports `"total_present": 55` and `"missing_count": 0`.
2. **Non-PHI & Prescription Safety:** Confirm zero real drug names, clinical mg dosages, or personal phone/email strings appear in any frame.
3. **Extra-Large & High-Contrast Legibility:** Visually inspect `07_pricing_system_and_themes/06_today__active_spotlight__hc_xl.png` and `08_alert_takeover__active_spoken_alarm__dark_xl.png` to confirm zero clipped buttons, overlapping cards, or truncated primary CTAs.
4. **Banner Visibility in State Variants:** Verify `06_caregiver_mode/02` displays the >6h offline warning, `03` shows the 7-day trial notice, and `04` shows the Free View-Only banner.
5. **Status Bar Cleanliness (ADB Mode Only):** Confirm `09:41` clock, full Wi-Fi/battery icons, and zero stray notification icons if live ADB captures were used.
