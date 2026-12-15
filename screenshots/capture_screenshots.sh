#!/usr/bin/env bash
# ==============================================================================
# MemoCare Automated Screenshot Capture & Manifest Generator
# ==============================================================================
# Designed for automated AI agents (including Antigravity) and human maintainers
# to deterministically capture, verify, and catalog all 55 MemoCare screens,
# dialogs, states, and accessibility/theme showcases.
#
# Modes:
#   --mode roborazzi   (Default, Zero-Emulator) Runs MemoCareScreenshotsTest via
#                      Roborazzi to render all 55 prefilled PNGs into
#                      screenshots/<domain>/ and builds screenshots/manifest.json.
#
#   --mode adb         Live device/emulator helper commands:
#                      ./screenshots/capture_screenshots.sh --mode adb demo-on
#                      ./screenshots/capture_screenshots.sh --mode adb capture <rel_path>
#                      ./screenshots/capture_screenshots.sh --mode adb demo-off
#                      ./screenshots/capture_screenshots.sh --mode adb verify
#
#   --manifest-only    Regenerates screenshots/manifest.json from files currently
#                      present in screenshots/ without running Gradle or ADB.
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
SCREENSHOTS_DIR="${REPO_ROOT}/screenshots"
MANIFEST_FILE="${SCREENSHOTS_DIR}/manifest.json"
PACKAGE_NAME="com.moyeen.memocare"

MODE="roborazzi"
ADB_ACTION=""
ADB_TARGET_PATH=""

usage() {
  cat <<'EOF'
Usage:
  ./screenshots/capture_screenshots.sh [--mode roborazzi]
  ./screenshots/capture_screenshots.sh --mode adb <demo-on|demo-off|capture <rel_path>|verify>
  ./screenshots/capture_screenshots.sh --manifest-only

Examples:
  ./screenshots/capture_screenshots.sh --mode roborazzi
  ./screenshots/capture_screenshots.sh --mode adb demo-on
  ./screenshots/capture_screenshots.sh --mode adb capture 03_patient_today/01_today__active_spotlight_and_chain__light_md.png
  ./screenshots/capture_screenshots.sh --mode adb demo-off
  ./screenshots/capture_screenshots.sh --manifest-only
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --mode)
      MODE="${2:-}"
      shift 2
      ;;
    --manifest-only)
      MODE="manifest-only"
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      if [[ "${MODE}" == "adb" && -z "${ADB_ACTION}" ]]; then
        ADB_ACTION="$1"
        shift
      elif [[ "${MODE}" == "adb" && "${ADB_ACTION}" == "capture" && -z "${ADB_TARGET_PATH}" ]]; then
        ADB_TARGET_PATH="$1"
        shift
      else
        echo "Unknown argument: $1" >&2
        usage
        exit 1
      fi
      ;;
  esac
done

generate_manifest() {
  python3 - "${SCREENSHOTS_DIR}" "${MANIFEST_FILE}" <<'PYEOF'
import json
import os
import sys
from datetime import datetime, timezone

screenshots_dir = sys.argv[1]
manifest_file = sys.argv[2]

CATALOG = [
    # Domain 01: Onboarding & Auth
    {
        "id": "d01_01",
        "path": "01_onboarding_and_auth/01_auth__google_signin__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "AuthScreen",
        "state": "Google Sign-In Welcome",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Landing Page Trust", "Onboarding Flow"],
        "play_store_slot": None,
        "caption_hook": "One-tap Google sign-in — no complex passwords for older adults or family."
    },
    {
        "id": "d01_02",
        "path": "01_onboarding_and_auth/02_role_selection__default__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "RoleSelectionScreen",
        "state": "Role Chooser (Patient vs Caregiver)",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Landing Page How It Works", "Onboarding Flow"],
        "play_store_slot": None,
        "caption_hook": "Choose your role once: large-print calm interface for patients, or remote Care Circle for family."
    },
    {
        "id": "d01_03",
        "path": "01_onboarding_and_auth/03_role_selection__pending_invite_banner__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "RoleSelectionScreen",
        "state": "Pending Family Invite Deep-Link Banner",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Landing Page Family Setup", "Deep-Link Demo"],
        "play_store_slot": None,
        "caption_hook": "Tap a family invite link and MemoCare guides your loved one straight into approval."
    },
    {
        "id": "d01_04",
        "path": "01_onboarding_and_auth/04_patient_onboarding__first_reminder__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "OnboardingScreen",
        "state": "Patient First Reminder Quick-Start",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Onboarding Flow", "Feature Spotlight"],
        "play_store_slot": None,
        "caption_hook": "Set up a daily routine in seconds with large buttons and clear meal-time presets."
    },
    {
        "id": "d01_05",
        "path": "01_onboarding_and_auth/05_guided_permissions__checklist_and_test_alert__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "GuidedPermissionsScreen",
        "state": "Alarm Reliability Checklist & 5-Second Test Alert",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Trust & Reliability Proof", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Verify exact alarms, battery safety, and full-screen spoken alerts with a 5-second test."
    },
    {
        "id": "d01_06",
        "path": "01_onboarding_and_auth/06_patient_onboarding__enter_family_code__light_md.png",
        "domain": "01_onboarding_and_auth",
        "screen": "OnboardingScreen",
        "state": "Patient Enters 6-Character Family Invite Code",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Landing Page Family Setup", "Onboarding Flow"],
        "play_store_slot": None,
        "caption_hook": "Prefer a simple code over links? Seniors can enter a 6-character family code right in onboarding."
    },

    # Domain 02: Family Pairing & Consent
    {
        "id": "d02_01",
        "path": "02_family_pairing/01_caregiver_wizard__step1_draft_reminders__light_md.png",
        "domain": "02_family_pairing",
        "screen": "CaregiverSetupWizardScreen",
        "state": "Step 1 — Draft Reminders & Prescription Safety Confirmation",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Play Store Feature", "Landing Page Family Setup"],
        "play_store_slot": 4,
        "caption_hook": "Set up routines on your own phone first — then send one link to your parent."
    },
    {
        "id": "d02_02",
        "path": "02_family_pairing/02_caregiver_wizard__add_draft_dialog__light_md.png",
        "domain": "02_family_pairing",
        "screen": "AddDraftReminderDialog",
        "state": "Add Draft Reminder Modal",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Feature Detail", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Draft custom routine steps with gentle instructions before inviting your loved one."
    },
    {
        "id": "d02_03",
        "path": "02_family_pairing/03_caregiver_wizard__step2_share_https_link__light_md.png",
        "domain": "02_family_pairing",
        "screen": "CaregiverSetupWizardScreen",
        "state": "Step 2 — Shareable HTTPS Join Link & 6-Character Code",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Landing Page Family Setup", "Social Carousel"],
        "play_store_slot": None,
        "caption_hook": "Share a secure WhatsApp or SMS link — works even if your parent hasn't installed the app yet."
    },
    {
        "id": "d02_04",
        "path": "02_family_pairing/04_join_circle__code_entry__light_md.png",
        "domain": "02_family_pairing",
        "screen": "JoinCareCircleScreen",
        "state": "Join Circle with 6-Character Code & Pending Invites",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Onboarding Flow", "Feature Detail"],
        "play_store_slot": None,
        "caption_hook": "Connect to an existing Care Circle with a 6-character code or start a guided family setup."
    },
    {
        "id": "d02_05",
        "path": "02_family_pairing/05_join_circle__pending_approval__light_md.png",
        "domain": "02_family_pairing",
        "screen": "JoinCareCircleScreen",
        "state": "Pending Patient Consent Confirmation",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Privacy & Consent Proof", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Zero stealth tracking — caregivers wait until their loved one explicitly taps Approve."
    },
    {
        "id": "d02_06",
        "path": "02_family_pairing/06_patient_invite_approval__consent_and_drafts__light_md.png",
        "domain": "02_family_pairing",
        "screen": "PatientInviteApprovalScreen",
        "state": "Patient Reviews Draft Reminders & Grants Consent",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Privacy & Trust Spotlight", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Full dignity and control: your loved one previews every routine and taps Approve in one click."
    },

    # Domain 03: Patient Today & Safety
    {
        "id": "d03_01",
        "path": "03_patient_today/01_today__active_spotlight_and_chain__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Active Routine Spotlight, Gentle Family Note & Linked Chain",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Play Store Hero", "Landing Page Hero"],
        "play_store_slot": 1,
        "caption_hook": "One calm screen shows what's next, a gentle family note, and a single big Done button."
    },
    {
        "id": "d03_02",
        "path": "03_patient_today/02_today__empty_zero_state__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Empty Zero State",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["QA Reference", "Onboarding Flow"],
        "play_store_slot": None,
        "caption_hook": "Clean, calm empty state guides new users to add their first reminder without clutter."
    },
    {
        "id": "d03_03",
        "path": "03_patient_today/03_today__all_done_celebration__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "All Done Today Celebration Card",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Social Positive Proof", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Warm positive reinforcement once every daily routine step is safely completed."
    },
    {
        "id": "d03_04",
        "path": "03_patient_today/04_today__consent_request_and_trial_notice__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Incoming Caregiver Join Request & Trial Notice Banners",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Trust & Consent Proof", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Approve or decline family join requests directly on Today — with transparent trial notices."
    },
    {
        "id": "d03_05",
        "path": "03_patient_today/05_skip_reason__dialog__light_md.png",
        "domain": "03_patient_today",
        "screen": "SkipReasonDialog",
        "state": "Gentle Skip Reason Picker",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Feature Detail", "Caregiver Communication"],
        "play_store_slot": None,
        "caption_hook": "Skipping a step captures why — like feeling unwell or out of supply — and notifies family."
    },
    {
        "id": "d03_06",
        "path": "03_patient_today/06_run_anyway__safety_warning_dialog__light_md.png",
        "domain": "03_patient_today",
        "screen": "RunAnywaySafetyDialog",
        "state": "Skipped-Step Chain Safety Warning",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Safety Proof", "Play Store Feature"],
        "play_store_slot": None,
        "caption_hook": "Smart Chain Safety pauses follow-up steps if a prerequisite was skipped and asks before proceeding."
    },
    {
        "id": "d03_07",
        "path": "03_patient_today/07_today__just_happened_expanded__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Just Happened? Live Meal-Shift Panel Expanded",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Landing Page Smart Routines", "Feature Spotlight"],
        "play_store_slot": None,
        "caption_hook": "Had breakfast late? Tap 'Just Happened?' to automatically shift every meal-linked reminder for today."
    },
    {
        "id": "d03_08",
        "path": "03_patient_today/08_today__paused_today_banner__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Alerts Paused for Today Banner",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Comfort & Control Proof", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Quiet rest days made safe: pause today's alarms with one tap and resume automatically tomorrow."
    },
    {
        "id": "d03_09",
        "path": "03_patient_today/09_today__paused_chain_after_skip__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen",
        "state": "Inline Amber Paused Follow-Up Chain Card After Parent Skip",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Safety Proof", "Landing Page Linked Routines"],
        "play_store_slot": None,
        "caption_hook": "When a morning step is skipped, linked follow-ups automatically pause in amber with a safe Run Anyway check."
    },
    {
        "id": "d03_10",
        "path": "03_patient_today/10_today__with_bottom_nav_shell__light_md.png",
        "domain": "03_patient_today",
        "screen": "TodayScreen + NavigationBar",
        "state": "Full Patient App Chrome (Bottom Navigation & Add FAB)",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Play Store Hero Alt", "Landing Page Full App Mockup"],
        "play_store_slot": None,
        "caption_hook": "Four clear bottom tabs—Today, Routines, Log, and Settings—built for effortless senior navigation."
    },

    # Domain 04: Patient Routines & Full-Screen Alert
    {
        "id": "d04_01",
        "path": "04_patient_routines_and_alert/01_routines__my_chains__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "RoutinesScreen",
        "state": "My Routines — Linked Sequence Chains",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Play Store Feature", "Landing Page Linked Routines"],
        "play_store_slot": 5,
        "caption_hook": "Link follow-up steps automatically (e.g., 30 minutes after your morning step) so nothing overlaps."
    },
    {
        "id": "d04_02",
        "path": "04_patient_routines_and_alert/02_routines__safe_templates__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "RoutinesScreen",
        "state": "Safe Routine Templates Gallery",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Feature Spotlight", "Safety Proof"],
        "play_store_slot": None,
        "caption_hook": "Non-prescriptive timing templates help structure morning, meal-anchored, and hydration routines."
    },
    {
        "id": "d04_03",
        "path": "04_patient_routines_and_alert/03_template__prescription_confirm_dialog__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "PrescriptionTemplateDialog",
        "state": "Doctor Prescription Safety Confirmation Modal",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Medical Safety & Trust Proof", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Built-in prescription confirmation ensures users always enter schedules from their doctor's plan."
    },
    {
        "id": "d04_04",
        "path": "04_patient_routines_and_alert/04_manual_setup__step1_what__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "ManualSetupScreen",
        "state": "3-Step Guided Reminder Builder (Step 1: What)",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Feature Detail", "Accessibility Proof"],
        "play_store_slot": None,
        "caption_hook": "Calm 3-step wizard with big category cards makes creating a new reminder effortless."
    },
    {
        "id": "d04_05",
        "path": "04_patient_routines_and_alert/05_alert_takeover__active_spoken_alarm__dark_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "AlertTakeoverScreen",
        "state": "Full-Screen Lock-Screen Spoken Alarm",
        "theme": "dark",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Play Store Hero", "Landing Page Hero"],
        "play_store_slot": 2,
        "caption_hook": "Wakes the screen and speaks aloud clearly — impossible to miss like tiny silent notifications."
    },
    {
        "id": "d04_06",
        "path": "04_patient_routines_and_alert/06_alert_takeover__test_alert_preview__dark_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "AlertTakeoverScreen",
        "state": "5-Second Test Alert Confirmation Preview",
        "theme": "dark",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Reliability Proof", "Onboarding Flow"],
        "play_store_slot": None,
        "caption_hook": "Test voice and lock-screen wake-up in 5 seconds before relying on a single real alarm."
    },
    {
        "id": "d04_07",
        "path": "04_patient_routines_and_alert/07_manual_setup__step2_when_and_chain__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "ManualSetupScreen",
        "state": "3-Step Reminder Builder (Step 2: When & Linked Chain)",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Feature Detail", "Landing Page Linked Routines"],
        "play_store_slot": None,
        "caption_hook": "Anchor any reminder to a clock time, a daily meal, or automatically chain it after an earlier step."
    },
    {
        "id": "d04_08",
        "path": "04_patient_routines_and_alert/08_manual_setup__step3_notes_and_review__light_md.png",
        "domain": "04_patient_routines_and_alert",
        "screen": "ManualSetupScreen",
        "state": "3-Step Reminder Builder (Step 3: Repeat Days & Review)",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Feature Detail", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Pick active days of the week and review a plain-English summary before saving your reminder."
    },

    # Domain 05: Patient Care Log, Settings & Guide
    {
        "id": "d05_01",
        "path": "05_patient_history_and_settings/01_history__adherence_and_doctor_pdf__light_md.png",
        "domain": "05_patient_history_and_settings",
        "screen": "HistoryScreen",
        "state": "7-Day Adherence Ring & Free Doctor Visit PDF Export",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Play Store Feature", "Landing Page Doctor Report"],
        "play_store_slot": 6,
        "caption_hook": "Always-free 7-day adherence summary and one-tap Doctor Visit PDF export for appointments."
    },
    {
        "id": "d05_02",
        "path": "05_patient_history_and_settings/02_history__empty_state__light_md.png",
        "domain": "05_patient_history_and_settings",
        "screen": "HistoryScreen",
        "state": "Empty Care Log Zero State",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Clean zero-state care log ready to track every completed and skipped routine step."
    },
    {
        "id": "d05_03",
        "path": "05_patient_history_and_settings/03_settings__comfort_and_care_circle__light_md.png",
        "domain": "05_patient_history_and_settings",
        "screen": "SettingsScreen",
        "state": "Visual Comfort (Themes & Text Size), Voice & Care Circle",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Accessibility Feature", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Customize Warm Light, Warm Night, or High Contrast plus Medium, Large, or Extra Large text."
    },
    {
        "id": "d05_04",
        "path": "05_patient_history_and_settings/04_guide__family_how_it_works__light_md.png",
        "domain": "05_patient_history_and_settings",
        "screen": "MemoCareGuideScreen",
        "state": "Built-In Family & Caregiver How-It-Works Guide",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["Onboarding & Help Proof", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Plain-language in-app guide explains alarms, linked routines, and family setup step by step."
    },
    {
        "id": "d05_05",
        "path": "05_patient_history_and_settings/05_settings__visual_comfort_and_voice__light_md.png",
        "domain": "05_patient_history_and_settings",
        "screen": "SettingsScreen",
        "state": "Visual Comfort (Themes, Text Scale), Spoken Voice & Pause Controls",
        "theme": "light",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Accessibility Feature", "Landing Page Accessibility"],
        "play_store_slot": None,
        "caption_hook": "Fine-tune Warm Light/Night/High Contrast, Medium-to-XL text, and calm slow-spoken voice speed."
    },

    # Domain 06: Caregiver Mode
    {
        "id": "d06_01",
        "path": "06_caregiver_mode/01_caregiver_overview__synced_healthy__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverOverviewTab",
        "state": "Synced & Healthy — Live Progress, Quick Call & Send Note",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Play Store Hero", "Landing Page Caregiver Hero"],
        "play_store_slot": 3,
        "caption_hook": "Peace of mind from anywhere: see today's progress, call in one tap, or send a warm family note."
    },
    {
        "id": "d06_02",
        "path": "06_caregiver_mode/02_caregiver_overview__offline_6h_warning__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverOverviewTab",
        "state": "Device Offline >6h Heartbeat Warning",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Safety & Reliability Proof", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Honest phone heartbeat monitoring warns family if a loved one's phone hasn't synced in 6+ hours."
    },
    {
        "id": "d06_03",
        "path": "06_caregiver_mode/03_caregiver_overview__trial_ending_7d__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverOverviewTab",
        "state": "30-Day Trial Ending Soon (<=7 Days Left) Banner",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Transparent Pricing Proof", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Honest, no-surprise reminder before your 30-day free Caregiver Alerts trial wraps up."
    },
    {
        "id": "d06_04",
        "path": "06_caregiver_mode/04_caregiver_overview__free_view_only__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverOverviewTab",
        "state": "Post-Trial Free View-Only Mode Banner",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Trust & Ethical Pricing Proof", "Landing Page Pricing"],
        "play_store_slot": None,
        "caption_hook": "Never locked out: live Care Circle viewing and Doctor PDFs stay free even without a subscription."
    },
    {
        "id": "d06_05",
        "path": "06_caregiver_mode/05_caregiver_alerts__unread_skipped_and_missed__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverAlertsTab",
        "state": "Unread Skipped & Missed Dose Alerts Feed",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Play Store Feature", "Landing Page Caregiver Alerts"],
        "play_store_slot": 7,
        "caption_hook": "Instant alerts when a dose is missed or skipped — with one-tap Call and Acknowledge actions."
    },
    {
        "id": "d06_06",
        "path": "06_caregiver_mode/06_caregiver_alerts__all_caught_up__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverAlertsTab",
        "state": "All Caught Up Calm Empty Feed",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Peace-of-Mind Social Post", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Quiet reassurance when every routine is right on track and no alerts need attention."
    },
    {
        "id": "d06_07",
        "path": "06_caregiver_mode/07_caregiver_routines__remote_chains_and_meals__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverRoutinesTab",
        "state": "Remote Routine Chains & Meal-Time Anchors",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Landing Page Remote Management", "Feature Spotlight"],
        "play_store_slot": None,
        "caption_hook": "Add, adjust, or pause your loved one's routines and meal times remotely — synced in real time."
    },
    {
        "id": "d06_08",
        "path": "06_caregiver_mode/08_caregiver_log_settings__free_pdf_and_more__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverLogAndSettingsTab",
        "state": "Caregiver Care Log, Free Doctor PDF & Preferences",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Feature Detail", "Landing Page Doctor Report"],
        "play_store_slot": None,
        "caption_hook": "Review full history and export a clean Doctor Visit PDF directly from the caregiver phone."
    },
    {
        "id": "d06_09",
        "path": "06_caregiver_mode/09_caregiver_send_note__dialog__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "SendFamilyNoteDialog",
        "state": "Send Gentle Family Note Modal",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Emotional Hook Social Post", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Send a warm one-line check-in that appears right at the top of your parent's Today screen."
    },
    {
        "id": "d06_10",
        "path": "06_caregiver_mode/10_caregiver_remote_editor__dialog__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "RemoteReminderEditorDialog",
        "state": "Remote Reminder & Chain Step Editor Modal",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Feature Detail", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Edit reminder titles, schedules, and linked follow-up delays remotely with zero phone juggling."
    },
    {
        "id": "d06_11",
        "path": "06_caregiver_mode/11_caregiver_overview__multi_parent_and_paused__light_md.png",
        "domain": "06_caregiver_mode",
        "screen": "CaregiverOverviewTab + NavigationBar",
        "state": "Multi-Parent Switcher (Margaret & Arthur), Paused Today & Bottom Nav",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Landing Page Multi-Parent Care", "Play Store Hero Alt"],
        "play_store_slot": None,
        "caption_hook": "Care for Mom and Dad from one calm dashboard with instant Care Circle switching and badged alert tabs."
    },

    # Domain 07: Pricing, System Modals & Accessibility Showcase
    {
        "id": "d07_01",
        "path": "07_pricing_system_and_themes/01_paywall__active_30d_trial__light_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "PremiumPaywallScreen",
        "state": "Active 30-Day Free Trial — Transparent Free vs Pro Comparison",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Landing Page Pricing", "Ethical Pricing Proof"],
        "play_store_slot": None,
        "caption_hook": "Patient phone is 100% free forever — caregivers enjoy a full 30-day free trial with no credit card."
    },
    {
        "id": "d07_02",
        "path": "07_pricing_system_and_themes/02_paywall__post_trial_free_view_only__light_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "PremiumPaywallScreen",
        "state": "Post-Trial Upgrade Offer (Free View-Only Still Active)",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Pricing Comparison", "QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Clear Monthly or Yearly Caregiver Alerts plans — while live viewing and PDFs remain free."
    },
    {
        "id": "d07_03",
        "path": "07_pricing_system_and_themes/03_app_upgrade__optional_update_dialog__light_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "AppUpgradeDialog",
        "state": "Optional App Update Prompt",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Friendly optional update notice with Not Now escape hatch."
    },
    {
        "id": "d07_04",
        "path": "07_pricing_system_and_themes/04_app_upgrade__force_update_dialog__light_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "AppUpgradeDialog",
        "state": "Required Safety Update Prompt",
        "theme": "light",
        "text_size": "md",
        "persona": "Both",
        "marketing_use": ["QA Reference"],
        "play_store_slot": None,
        "caption_hook": "Blocking safety update dialog when critical reliability fixes are required."
    },
    {
        "id": "d07_05",
        "path": "07_pricing_system_and_themes/05_today__active_spotlight__dark_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "TodayScreen",
        "state": "Warm Night (Dark) Theme Showcase",
        "theme": "dark",
        "text_size": "md",
        "persona": "Patient",
        "marketing_use": ["Landing Page Theme Comparison", "Social Post"],
        "play_store_slot": None,
        "caption_hook": "Gentle Warm Night palette reduces evening glare without harsh pure-black eye strain."
    },
    {
        "id": "d07_06",
        "path": "07_pricing_system_and_themes/06_today__active_spotlight__hc_xl.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "TodayScreen",
        "state": "High Contrast + Extra Large Text Accessibility Showcase",
        "theme": "hc",
        "text_size": "xl",
        "persona": "Patient",
        "marketing_use": ["Play Store Accessibility Hero", "Landing Page Accessibility"],
        "play_store_slot": 8,
        "caption_hook": "True senior-first design: High Contrast + Extra Large print with zero clipped text."
    },
    {
        "id": "d07_07",
        "path": "07_pricing_system_and_themes/07_caregiver_overview__synced_healthy__dark_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "CaregiverOverviewTab",
        "state": "Caregiver Dashboard — Warm Night (Dark) Showcase",
        "theme": "dark",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Landing Page Dark Mode", "Social Post"],
        "play_store_slot": None,
        "caption_hook": "Check in on your loved one late at night with a calm Warm Night caregiver dashboard."
    },
    {
        "id": "d07_08",
        "path": "07_pricing_system_and_themes/08_alert_takeover__active_spoken_alarm__dark_xl.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "AlertTakeoverScreen",
        "state": "Full-Screen Spoken Alarm — Extra Large Text Showcase",
        "theme": "dark",
        "text_size": "xl",
        "persona": "Patient",
        "marketing_use": ["Accessibility Spotlight", "Landing Page"],
        "play_store_slot": None,
        "caption_hook": "Ultra-readable full-screen spoken alarm engineered for low-vision clarity at Extra Large scale."
    },
    {
        "id": "d07_09",
        "path": "07_pricing_system_and_themes/09_paywall__active_pro_subscriber__light_md.png",
        "domain": "07_pricing_system_and_themes",
        "screen": "PremiumPaywallScreen",
        "state": "Active Caregiver Alerts Pro Subscriber Confirmation",
        "theme": "light",
        "text_size": "md",
        "persona": "Caregiver",
        "marketing_use": ["Pricing & Subscription QA", "Trust Proof"],
        "play_store_slot": None,
        "caption_hook": "Active Caregiver Alerts Pro status with transparent one-tap Google Play subscription management."
    }
]

entries = []
present_count = 0
missing_paths = []

for item in CATALOG:
    full_path = os.path.join(screenshots_dir, item["path"])
    exists = os.path.isfile(full_path) and os.path.getsize(full_path) > 0
    size_bytes = os.path.getsize(full_path) if exists else 0
    if exists:
        present_count += 1
    else:
        missing_paths.append(item["path"])
    entry = dict(item)
    entry["exists"] = exists
    entry["size_bytes"] = size_bytes
    entries.append(entry)

manifest = {
    "app_name": "MemoCare",
    "generated_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "viewport_spec": "412dp x 915dp @ 420dpi (1080x2400px Portrait Phone)",
    "total_expected": len(CATALOG),
    "total_present": present_count,
    "missing_count": len(missing_paths),
    "missing_paths": missing_paths,
    "screenshots": entries
}

with open(manifest_file, "w", encoding="utf-8") as f:
    json.dump(manifest, f, indent=2)
    f.write("\n")

print(f"Manifest written to {manifest_file}: {present_count}/{len(CATALOG)} screenshots present.")
if missing_paths:
    print("Missing screenshots:")
    for p in missing_paths:
        print(f"  - {p}")
    sys.exit(2)
PYEOF
}

run_roborazzi() {
  echo "[MemoCare] Running Roborazzi zero-emulator capture for all 55 screens..."
  cd "${REPO_ROOT}"
  ./gradlew :app:recordRoborazziDebug --tests "com.example.MemoCareScreenshotsTest"
  generate_manifest
  echo "[MemoCare] All 55 screenshots captured and verified in ${SCREENSHOTS_DIR}/"
}

adb_demo_on() {
  echo "[MemoCare] Enabling Android Demo Mode (09:41, full battery/Wi-Fi, clean status bar)..."
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
  adb shell settings put global window_animation_scale 0
  adb shell settings put global transition_animation_scale 0
  adb shell settings put global animator_duration_scale 0
  echo "[MemoCare] Demo Mode active. Launch ${PACKAGE_NAME} and capture frames."
}

adb_demo_off() {
  echo "[MemoCare] Disabling Android Demo Mode and restoring animations..."
  adb shell am broadcast -a com.android.systemui.demo -e command exit
  adb shell settings put global window_animation_scale 1
  adb shell settings put global transition_animation_scale 1
  adb shell settings put global animator_duration_scale 1
  echo "[MemoCare] Demo Mode disabled."
}

adb_capture_one() {
  local rel_path="$1"
  if [[ -z "${rel_path}" ]]; then
    echo "Error: Provide relative path under screenshots/ (e.g. 03_patient_today/01_today__active_spotlight_and_chain__light_md.png)" >&2
    exit 1
  fi
  local out_file="${SCREENSHOTS_DIR}/${rel_path}"
  mkdir -p "$(dirname "${out_file}")"
  adb exec-out screencap -p > "${out_file}"
  echo "[MemoCare] Saved live ADB screenshot to ${out_file}"
}

case "${MODE}" in
  roborazzi)
    run_roborazzi
    ;;
  manifest-only)
    generate_manifest
    ;;
  adb)
    case "${ADB_ACTION}" in
      demo-on)
        adb_demo_on
        ;;
      demo-off)
        adb_demo_off
        ;;
      capture)
        adb_capture_one "${ADB_TARGET_PATH}"
        ;;
      verify)
        generate_manifest
        ;;
      *)
        echo "Error: Invalid --mode adb action '${ADB_ACTION}'." >&2
        usage
        exit 1
        ;;
    esac
    ;;
  *)
    echo "Error: Unsupported mode '${MODE}'." >&2
    usage
    exit 1
    ;;
esac
