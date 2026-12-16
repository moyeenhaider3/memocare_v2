<div align="center">

# MemoCare

**Calm daily medication & routine companion — built for older adults and connected with family caregivers in real time.**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-155E63?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Version](https://img.shields.io/badge/Version-2.0.9-357A54?style=flat-square)](#)
[![Experience](https://img.shields.io/badge/Experience-100%25%20Ad--Free-2E6F73?style=flat-square)](#)
[![Accessibility](https://img.shields.io/badge/Accessibility-Large%20Text%20%26%20Voice-B86B2B?style=flat-square)](#accessibility--comfort)
[![Care Circle](https://img.shields.io/badge/Family%20Sync-Consent--First%20Care%20Circle-155E63?style=flat-square)](#1-caregiver-first-family-setup-recommended)

[Website](https://moyeenhaider3.github.io/memocare/) • [Privacy Policy](https://moyeenhaider3.github.io/memocare/privacy/) • [Account & Data Deletion](https://moyeenhaider3.github.io/memocare/delete-account/) • [Terms of Service](https://moyeenhaider3.github.io/memocare/terms/)

</div>

---

## Table of Contents

- [What Is MemoCare?](#what-is-memocare)
- [The Problems MemoCare Solves](#the-problems-memocare-solves)
- [Key Capabilities at a Glance](#key-capabilities-at-a-glance)
- [Prescription-Safe Routine Templates](#prescription-safe-routine-templates)
- [How MemoCare Works](#how-memocare-works)
- [How to Use MemoCare](#how-to-use-memocare)
  - [1. Caregiver-First Family Setup (Recommended)](#1-caregiver-first-family-setup-recommended)
  - [2. Short Patient-First Setup](#2-short-patient-first-setup)
  - [3. Guided Alarm Permissions & 5-Second Test Alert](#3-guided-alarm-permissions--5-second-test-alert)
  - [4. Daily Use in Patient Mode](#4-daily-use-in-patient-mode)
  - [5. Monitoring & Remote Care in Caregiver Mode](#5-monitoring--remote-care-in-caregiver-mode)
- [Accessibility & Comfort](#accessibility--comfort)
- [Pricing: Always Free vs. MemoCare Gold](#pricing-always-free-vs-memocare-gold)
- [Privacy, Security & Permissions](#privacy-security--permissions)
- [Pending Backend Deployment (Instant Cloud Push Alerts)](#pending-backend-deployment-instant-cloud-push-alerts)
- [Medical Disclaimer & License](#medical-disclaimer--license)

---

## What Is MemoCare?

**MemoCare** is a calm, accessible Android app that helps older adults, people managing multi-step daily schedules, and adult children caring for aging parents stay on top of medications and daily routines—without rigid clock alarms, confusing multi-screen forms, or constant check-in texts.

Unlike standard reminder apps that only ring at fixed times and leave family members guessing, MemoCare is built around how families actually coordinate care:

- **Caregiver-First Setup with Tappable HTTPS App Links:** An adult child creates a Care Circle, drafts their parent's daily reminders directly from the parent's prescription, and shares a single tappable `https://` invite link over **WhatsApp** or **SMS** (with a 6-character code fallback). If MemoCare is already installed, the link opens straight to the approval screen; if not, it sends the parent to Google Play and carries the invite code automatically through **Google Play Install Referrer**.
- **Calm, Senior-Friendly Patient Experience:** Large, high-contrast screens with one clear action at a time, routine-anchored reminders (*Wake Up, Breakfast, Lunch, Dinner, Bedtime*), step-by-step linked chains with safety pauses, and full-screen spoken alerts that work reliably even offline.
- **Proactive, Honest Caregiver Alerts:** Real-time push notifications (with background fallback) alert family members when a step is skipped or missed **and proactively alert caregivers if a parent's phone hasn't synced for 6 hours**—backed by a lightweight 2-hour patient heartbeat so missing data is never shown as *"all fine"*.

---

## The Problems MemoCare Solves

| Everyday Problem | Why Standard Reminder Apps Fail | How MemoCare Solves It |
| :--- | :--- | :--- |
| **Setup & broken links cause drop-off** | Custom app schemes aren't tappable in WhatsApp before the app is installed, and expecting older parents to configure everything from scratch creates friction. | **Caregiver-First Setup + Verified HTTPS App Links** (`https://moyeenhaider3.github.io/memocare/join?code=XXXXXX`) open MemoCare directly if installed or carry the invite code through Google Play Install Referrer automatically—with a 6-character code fallback. |
| **Meals & wake-up times shift** | Fixed clock alarms ring at the wrong moment when breakfast or dinner runs late. | **Daily Routine Anchors & "Just Happened?"** anchor reminders to meals and shift today's schedule in one tap (with Undo). |
| **Multi-step timing & safety matter** | Taking a follow-up step too early—or after skipping step one—can be risky. | **Step-by-Step Chained Routines** start the next countdown only after step one is marked **Done**, auto-pause follow-ups on a skip, and show a **safety warning confirmation** before allowing **Run Anyway**. |
| **Silent alarms fail unnoticed** | Missing Android permissions or battery restrictions silently delay or block critical reminders. | **Guided One-at-a-Time Permissions + 5-Second Test Alert** explains every permission in plain language, verifies an actual alarm fires, and displays a clear warning if alarms are at risk. |
| **Parent's phone goes offline unnoticed** | An "offline" badge inside the app only helps if the caregiver remembers to open it; showing `100%` or *"All good"* creates dangerous false confidence. | **Proactive 6-Hour Offline-Parent Alerts & Honest Sync Status** run a quiet 2-hour patient heartbeat, notify caregivers automatically if no sync arrives for **6 hours**, display **Last Synced** timestamps, and show `—` instead of `100%` when unsynced. |
| **Preset medical templates risk dosage mistakes** | Pre-filled drug names, doses, and medical intervals can conflict with a patient's actual prescription. | **Prescription-Safe Routine Templates** contain zero preset drug names, doses, or medical timings—users enter and explicitly confirm every detail from their own prescription. |

---

## Key Capabilities at a Glance

### Patient Mode
- **Short Senior Onboarding:** One action per screen with large text—either approve a family invite automatically captured from your invite link / 6-character code, or create your first reminder right away, then verify alerts with the Guided Permissions & Test Alert flow. Themes and optional profile fields wait cleanly in Settings.
- **Patient Consent & Privacy Control:** Before any caregiver gains access, the patient explicitly sees what will be shared (daily schedule, Done/Skipped/Missed status, skip reasons, and caregiver remote edits) and taps **Approve** or **Decline**. Caregivers can be removed instantly at any time.
- **Up Next Spotlight:** Highlights the next scheduled step on **Today** with one-tap **Mark Done**, **Snooze**, **Skip** (with quick skip reasons), and **Read Aloud**.
- **Three Flexible Trigger Modes:**
  1. **At a Specific Time** — Rings at a fixed clock time.
  2. **Around a Daily Routine** — Rings *Before*, *At*, or *After* Wake Up, Breakfast, Lunch, Dinner, or Bedtime.
  3. **After Another Task** — Chains after any prerequisite reminder and waits until that step is marked **Done**.
- **Safe "Run Anyway" Override:** If a prerequisite step was skipped, linked follow-ups auto-pause. Tapping **Run Anyway** shows a clear medical safety warning asking the user to confirm they have checked their prescription or doctor's guidance before proceeding.
- **Full Offline Reliability & Quiet Heartbeat:** Core reminders, local exact alarms, full-screen spoken alerts, daily logs, phone restart recovery, and timezone change recalculations all work directly on the device—even without internet. When online, a lightweight 2-hour heartbeat keeps family sync status accurate between reminders.
- **Free Care Log & Doctor PDF:** Review 7-day, 30-day, or all-time history, daily streaks, per-reminder adherence, and export a formatted **Doctor PDF** or text summary—**100% free on-device for every user**.

### Caregiver Mode
- **Caregiver-First Setup Wizard:** Enter your loved one's name, draft their daily reminders from their prescription (with required confirmation), and share a single tappable `https://` invite link (valid for 72 hours) over **WhatsApp**, **SMS**, **More Share Options**, or a **6-character code**.
- **Proactive Push Alerts (Missed, Skipped & 6-Hour Offline):** Instant push notifications (with 15-minute background fallback) arrive when your loved one skips or misses a reminder—**or when their phone hasn't synced for 6 hours**, deduplicated once per outage so you aren't spammed.
- **Honest Sync Status:** Every Overview card shows **Last Synced** timing, flags when the caregiver device is offline or the parent's phone hasn't synced for 6+ hours, shows `—` instead of `100%` when no data is available, and never displays *"All caught up"* when sync is stale or offline.
- **Multi-Loved-One Support:** Switch between connected family members from the **Overview** header.
- **One-Tap Support, Free Doctor PDF & Remote Edits:** Call your loved one directly, export their **Doctor PDF** for free, send a warm **Gentle Family Note** that displays and speaks aloud on their Today screen, update routines or shared meal times remotely, or pause today's reminders when needed.

---

## Prescription-Safe Routine Templates

MemoCare includes structured schedule templates with **zero hardcoded drug names, doses, or medical intervals**. For every medical template, you enter each item name, dose note, and timing directly from your own prescription and confirm accuracy before saving:

| Routine Template | Category | How It Works |
| :--- | :--- | :--- |
| **Morning & Follow-Up Chain** | Medical *(confirmation required)* | Two linked steps where Step 2 starts only after Step 1 is marked Done, using the wait time from your prescription. |
| **Twice-Daily Schedule** | Medical *(confirmation required)* | Morning (Breakfast-anchored) and Evening (Dinner-anchored) slots filled in from your prescription label. |
| **Meal-Anchored Check-In** | Medical *(confirmation required)* | Single custom reminder anchored before, at, or after Breakfast, Lunch, or Dinner. |
| **Daily Hydration Check-Ins** | Hydration *(non-medical)* | Gentle Morning, Afternoon, and Evening water check-ins you can customize freely. |

---

## How MemoCare Works

### 1. Caregiver-First Family Pairing & HTTPS App Link Flow

```text
┌────────────────────────────────────┐     ┌────────────────────────────────────┐
│  CAREGIVER PHONE (Google Acct A)   │     │   PATIENT PHONE (Google Acct B)    │
│                                    │     │                                    │
│ 1. Signs in & picks Caregiver Mode │     │ 4. Taps https:// invite link in    │
│ 2. Drafts parent's reminders from  │     │    WhatsApp/SMS:                   │
│    prescription & confirms details │     │    • Installed → opens MemoCare    │
│ 3. Sends 72h HTTPS App Link via    │────►│    • Not installed → Google Play   │
│    WhatsApp or SMS (+ 6-char code) │     │      carries code via Install Ref  │
│                                    │     │ 5. Signs in with OWN Google acct   │
│                                    │     │ 6. Reviews privacy disclosure +    │
│                                    │     │    drafted reminders               │
│                                    │◄────│ 7. Taps [ Approve & Start ]        │
└─────────────────┬──────────────────┘     └─────────────────┬──────────────────┘
                  │                                          │
                  │  2h quiet heartbeat & "Last Synced",     │
                  │  Push alerts on SKIPPED/MISSED &         │
                  │  6h offline-phone silence                │
                  │◄─────────────────────────────────────────┤
                  │                                          │
                  │  Remote schedule updates, shared meal    │
                  │  times, pause toggle & Family Notes      │
                  ├─────────────────────────────────────────►│
                  ▼                                          ▼
       Overview, Push Alerts,                    Local Exact Alarms fire even
       Routines & Free Doctor PDF                offline, after reboot & travel
```

### 2. Chained Routine & Safety Auto-Pause Flow

```text
┌─────────────────────────────────────────────────────────────────────────┐
│  Step 1 Rings (User-entered prescription item & timing)                 │
│  Full-screen alert wakes phone & speaks reminder aloud                  │
└───────────────────────────────┬─────────────────────────────────────────┘
                                │
             ┌──────────────────┼──────────────────┐
             ▼                  ▼                  ▼
       [ I've Done It ]    [ Snooze ]          [ Skip ]
             │                  │                  │
             ▼                  ▼                  ▼
   Logs "DONE" & starts   Rings again after   Picks quick reason
   configured wait time   chosen snooze min   & logs "SKIPPED"
             │                                     │
             ▼                                     ▼
   Step 2 rings after                   Step 2 auto-pauses safely
   your chosen interval                 ("Run Anyway" requires explicit
                                         safety warning confirmation)
                                                   │
                                                   ▼
                                        Sends real-time Push Alert to
                                        approved Family Caregivers
```

---

## How to Use MemoCare

### 1. Caregiver-First Family Setup (Recommended)

> [!IMPORTANT]
> **Two-Account Rule:** A Care Circle links a **Patient's Google account** with a **Caregiver's separate Google account**. Entering your own Patient code on the same Google account is blocked by design so patient and caregiver data stay cleanly separated.

1. **On the Caregiver's phone:** Sign in with Google and select **Caregiver Mode** (*"I'm caring for a loved one"*).
2. Tap **Set Up a Loved One's Care Circle** to launch the 2-step Caregiver Setup Wizard:
   - **Step 1:** Enter your loved one's name, add their daily reminders directly from their prescription (with dose notes and meal/clock timing), and confirm the prescription accuracy checkbox.
   - **Step 2:** Tap **Send via WhatsApp**, **Send via SMS**, **More Share Options**, or copy the **6-character code** fallback. Each message shares one clean, tappable `https://moyeenhaider3.github.io/memocare/join?code=XXXXXX` Android App Link plus the 6-character code fallback, and expires automatically after **72 hours**.
3. **On the Patient's phone:**
   - Tap the `https://` link in WhatsApp or SMS. If MemoCare is not installed yet, the page forwards directly to Google Play with the invite code attached via **Play Install Referrer** so it pre-fills automatically on first open (or enter the 6-character code manually at any time).
   - Sign in with the **patient's own Google account**.
   - Review the **Consent & Privacy Summary** showing exactly what is shared and toggle any drafted reminders on or off.
   - Tap **Approve & Start** to activate the Care Circle and schedule local alarms immediately.

---

### 2. Short Patient-First Setup

Prefer to set up on the patient's phone first?

1. Sign in with Google and select **Patient Mode**.
2. **Step 1 (One Action):** Either enter a 6-character family code from your caregiver *or* add your first reminder right away with large, simple inputs.
3. **Step 2 (Guided Alarm Check):** Walk through the one-at-a-time permission guide and run the **5-Second Test Alert** to confirm alarms wake and speak aloud reliably.
4. *(Later, whenever you want)* Invite family caregivers from **Settings → Care Circle & Family Sync** via WhatsApp, SMS, or 6-character code. When a caregiver submits a code, you receive a **Pending Caregiver Request** card on **Today** and in **Settings** to explicitly **Approve** or **Decline** their access.

---

### 3. Guided Alarm Permissions & 5-Second Test Alert

MemoCare never bombards you with unexplained Android permission popups on launch. Instead, **Guided Alarm Setup** (shown during onboarding and anytime under **Settings → Alarm Reliability Checklist**) checks each Play-compliant permission one at a time with a plain-English reason:

1. **Notifications** — Needed to ring alarms and display medication alerts.
2. **Exact Alarm Timing** — Keeps time-sensitive reminders punctual instead of delayed by system batching.
3. **Full-Screen Lock Alerts** — Wakes the lock screen with large Done / Snooze / Skip buttons.
4. **Unrestricted Battery** — Prevents the phone from silencing alarms while asleep.
5. **5-Second Test Alert** — Fires a real, safe practice alarm so you can see and hear it work before relying on it (never added to your medical Care Log).

If critical permissions are still missing, MemoCare displays a clear **Alarms May Not Ring** warning banner on the Today screen until resolved.

---

### 4. Daily Use in Patient Mode

- **Today Tab:** Act on the **Up Next** spotlight card (**Mark Done**, **Snooze**, **Skip**, or **Read Aloud**), tap **Just Happened?** when meals run early or late, review pending caregiver approval requests, see advance notices if a caregiver's automatic alerts are ending or paused, or listen to incoming **Gentle Family Notes**.
- **Routines Tab:** Build custom fixed, meal-anchored, or chained reminders, or open **Routine Templates** to fill in a prescription-safe schedule.
- **Log Tab:** Track adherence streaks, filter by **7 Days**, **30 Days**, or **All Time**, and export a **free Doctor PDF** or text summary directly on-device.
- **Settings Tab:** Customize theme (*Warm Light*, *Warm Night*, *High Contrast*), text size (*Medium*, *Large*, *XL*), spoken voice pace, meal times, Care Circle sharing/revocation (with per-caregiver alert status), and Alarm Reliability checks.

---

### 5. Monitoring & Remote Care in Caregiver Mode

- **Overview Tab:** See **Last Synced** timing, live adherence (`—` if unsynced or empty—never a misleading `100%`), offline/stale warnings when the parent's phone hasn't synced for 6+ hours, today's schedule, and one-tap **Call**, **Send Note**, and **Pause Today's Reminders** actions.
- **Alerts Tab:** View skipped and missed reminders with timestamps and skip reasons (plus clear advance notice or Free View-Only status if your 30-day trial is ending or paused); tap **Call**, **Note**, **Reviewed**, or **Mark all read**.
- **Routines Tab:** Add, edit, toggle, or remove reminders, update shared meal times, or add prescription-confirmed routine templates remotely *(included in the 30-day trial and MemoCare Gold)*.
- **Log & More Tab:** Export **free Doctor PDF** adherence reports, manage background alert checks, customize display comfort, connect additional loved ones, or leave a Care Circle.

---

## Accessibility & Comfort

- **Three Calm Themes:** **Warm Light**, **Warm Night** (low-glare dark mode), and **High Contrast** (crisp outlines and maximum legibility).
- **Adaptive Text Sizes (Medium, Large, XL):** Primary action buttons automatically fit cleanly onto a single line without awkward wrapping or clipping at any text scale.
- **Spoken Voice Assistance:** Optional **Read Alerts Aloud** with a **Slow & Clear Voice** pace for full-screen alerts, Today cards, and Family Notes.
- **Accessible Touch Targets & Screen Reader Support:** Generous 48dp+ touch targets and descriptive labels throughout Patient and Caregiver modes.

---

## Pricing: Always Free vs. MemoCare Gold

MemoCare is **100% ad-free** and explains who pays, what stays free, and what changes after the trial *before* any trial begins.

> **Who Pays?** **Only the Caregiver pays** ($4.99 / month via Google Play after the 30-day free trial). **Patients never pay**, and one caregiver subscription covers their connected loved ones.

### Always Free Forever (Patients & Free Caregivers)
- **For Patients (100% Free Forever):**
  - Unlimited local medication & routine reminders (fixed, meal-anchored, and chained)
  - Exact alarms, full-screen spoken alerts, voice read-aloud, and Guided Alarm Checks
  - Full offline reliability, phone reboot & timezone alarm recovery, and on-device Care Log
  - **Doctor-Ready Adherence PDF Exports** (generated locally on-device—free for everyone)
  - **Alarm Safety Promise:** Existing patient alarms **never stop** when a caregiver's trial ends.
- **For Free Caregivers (After the 30-Day Trial, Without Upgrading):**
  - **View-Only Daily Status:** Open MemoCare anytime to check today's schedule, **Last Synced** time, and completed/missed items
  - **One-Tap Calling** to check in on your loved one
  - **Free Doctor PDF Exports** generated locally on-device

### MemoCare Gold (Caregiver Subscription — 30-Day Free Trial, then $4.99 / month via Google Play)
Unlocks ongoing cloud alerts and active remote management for caregivers after the 30-day free trial:
- **Automatic Missed & Skipped-Dose Push Alerts** (real-time cloud notifications + background fallback)
- **Proactive 6-Hour Offline-Parent Alerts** when a parent's phone stops syncing
- **Remote Routine & Meal-Time Edits**, remote pause toggle, Gentle Family Notes, and **Multi-Loved-One Care Circles**
- **7-Day Dual Advance Notice:** Starting **7 days before** the 30-day trial ends, MemoCare notifies **both the Caregiver and the Patient** clearly before automatic missed-dose and offline-parent alerts pause—so neither person is ever surprised.
- Cancel anytime in Google Play Subscriptions at least 24 hours before renewal; no charge during the 30-day trial.

---

## Privacy, Security & Permissions

### How Your Data Is Protected
- **Consent-First Pairing:** Caregivers can never join a patient's Care Circle without the patient's explicit approval (either approving a caregiver-first draft invite or approving a caregiver's join request).
- **Expiring, Rate-Limited Invites:** All invite links and 6-character codes expire after **72 hours**, caregiver-first drafts are single-use, and repeated invalid code attempts are rate-limited automatically.
- **Instant Revocation:** Removing a caregiver in **Settings → Care Circle & Family Sync** immediately revokes their read and write access across the circle, live status, reminders, logs, alerts, and notes.
- **Privacy-Safe Analytics (Zero Health Data):** Basic onboarding and reliability metrics (such as role chosen, test alert completed, pairing completed, and retention) use a strict non-PHI allowlist. **Medicine names, dosages, notes, skip reasons, and personal health details are never sent to analytics.**
- **Zero Ads & No Data Selling:** MemoCare contains no advertising SDKs and never sells health or family data.
- **Google Play Billing v9 & Legal Disclosures:** MemoCare Gold uses **Google Play Billing Library `9.2.1`** with automatic service reconnection and links directly to the public [Privacy Policy](https://moyeenhaider3.github.io/memocare/privacy/) and [Terms of Service](https://moyeenhaider3.github.io/memocare/terms/) from the subscription paywall.
- **Public Website & Compliance Hosting (`docs/`):** Ready-to-deploy GitHub Pages landing page, Privacy Policy, Account & Data Deletion page, Terms of Service, and Android App Links verification files live in [`docs/`](docs/README.md).

### Google Play–Compliant Android Permissions

| Permission | Purpose |
| :--- | :--- |
| **Notifications** (`POST_NOTIFICATIONS`) | Displays medication reminders, follow-up alerts, and real-time caregiver push notifications (including 6-hour offline-phone alerts). Requested during Guided Alarm Setup—never unexpectedly on first launch. |
| **Exact Alarms** (`SCHEDULE_EXACT_ALARM`) | Ensures time-sensitive medications ring on time rather than being delayed by system batching (user-granted via Android Settings). |
| **Full-Screen Alerts** (`USE_FULL_SCREEN_INTENT`) | Shows the high-contrast spoken alert screen when the phone is locked. |
| **Boot & Wake Lock** (`RECEIVE_BOOT_COMPLETED` / `WAKE_LOCK`) | Automatically restores scheduled alarms after a phone restart or timezone change. |
| **Network Access** (`INTERNET` / `ACCESS_NETWORK_STATE`) | Syncs live Care Circle updates, quiet 2-hour patient heartbeats, family notes, and caregiver push alerts while keeping core alarms 100% functional offline. |

*(MemoCare intentionally avoids Play-restricted permissions such as `USE_EXACT_ALARM` and `SYSTEM_ALERT_WINDOW`.)*

---

## Pending Backend Deployment (Instant Cloud Push Alerts)

> [!NOTE]
> **Current Status (Spark Plan — Active Fallback):** Care Circle sync, Firestore security rules, and caregiver notifications already work today without deploying Cloud Functions—live listeners deliver updates immediately while the app is open, and the built-in background worker checks every **15 minutes** for missed/skipped doses and 6-hour offline parents when closed.

**Later Action Required (Blaze Plan):** To enable **instant sub-second FCM push wake-ups** while the app is closed or in deep Doze, upgrade the Firebase project to the **Blaze (pay-as-you-go)** plan and deploy `firebase_functions/`:

| Cloud Function | Functionality Unlocked Once Deployed |
| :--- | :--- |
| **`onCaregiverAlertCreated`** | Sends instant FCM push alerts to Trial/Gold caregivers as soon as a loved one skips or misses a reminder. |
| **`onJoinRequestCreated`** | Sends an instant FCM push notification to the patient when a caregiver submits a 6-character code requesting Care Circle approval. |
| **`checkOfflinePatients`** *(hourly)* | Runs server-side every 60 minutes to send a deduplicated FCM push alert to Trial/Gold caregivers if a parent's phone has not synced for 6+ hours. |

See `firebase_functions/README.md` for the deployment commands once Blaze is enabled.

---

## Medical Disclaimer & License

> **Medical Disclaimer:** MemoCare is a personal organization and family communication tool designed to help users remember daily routines and track adherence history. It does not provide medical advice, diagnosis, or treatment, and does not supply preset medication regimens. Always enter and confirm medication names, dosages, and timings directly from your prescription and consult a qualified healthcare professional before making medical changes.

### License

Copyright © 2026 MemoCare. All rights reserved.
