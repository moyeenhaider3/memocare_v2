# MemoCare Website, Compliance Pages & App Links (`docs/`)

Publish the contents of this `docs/` folder to the root of your public **`moyeenhaider3.github.io`** GitHub Pages repository so every page and Android App Link serves cleanly at the right path.

## Hosted URLs After Deploying `docs/`

| Path in `docs/` | Live URL on GitHub Pages | Purpose |
| :--- | :--- | :--- |
| `.nojekyll` | *(root config)* | Required so GitHub Pages serves the `.well-known/` directory without ignoring dotfiles. |
| `.well-known/assetlinks.json` | `https://moyeenhaider3.github.io/.well-known/assetlinks.json` | Verifies Android App Links for `io.github.moyeenhaider3.memocare`. |
| `memocare/index.html` | `https://moyeenhaider3.github.io/memocare/` | MemoCare public landing page with curated app screenshots, features, and pricing. |
| `memocare/privacy/index.html` | `https://moyeenhaider3.github.io/memocare/privacy/` | **Privacy Policy URL** for Google Play Console (*App content → Privacy policy*). |
| `memocare/delete-account/index.html` | `https://moyeenhaider3.github.io/memocare/delete-account/` | **Account & Data Deletion URL** for Google Play Console (*App content → Data safety*). |
| `memocare/terms/index.html` | `https://moyeenhaider3.github.io/memocare/terms/` | **Terms of Service** linked from the website and MemoCare Gold paywall. |
| `memocare/join/index.html` | `https://moyeenhaider3.github.io/memocare/join?code=XXXXXX` | Family Care Circle App Link fallback + Google Play Install Referrer handoff. |
| `memocare/assets/` | `https://moyeenhaider3.github.io/memocare/assets/*` | Shared stylesheet and curated PNG screenshots for the landing page. |

---

## Step 1: Copy & Deploy to `moyeenhaider3.github.io`

1. Copy all files and folders inside `docs/` (including hidden files `.nojekyll` and `.well-known/`) into the root of your **`moyeenhaider3.github.io`** repository.
2. Confirm `.well-known/assetlinks.json` contains your **Google Play App Signing SHA-256 fingerprint** (from **Google Play Console → Setup → App signing**, uppercase colon-separated hex).
3. Commit and push to `main`, then wait 1–2 minutes for GitHub Pages to publish.

## Step 2: Verify Live URLs

```bash
curl -I https://moyeenhaider3.github.io/.well-known/assetlinks.json
curl -I https://moyeenhaider3.github.io/memocare/
curl -I https://moyeenhaider3.github.io/memocare/privacy/
curl -I https://moyeenhaider3.github.io/memocare/delete-account/
curl -I https://moyeenhaider3.github.io/memocare/terms/
```

All endpoints should return `HTTP/2 200`.

To verify Android App Links on a test device with the Play-signed app installed:

```bash
adb shell pm get-app-links io.github.moyeenhaider3.memocare
```

Look for `moyeenhaider3.github.io: verified`.

---

## Step 3: Resolve Both Google Play Console Compliance Warnings

### A. Privacy Policy & Data Deletion URLs
1. Open **Google Play Console → Policy and programmes → App content → Privacy policy**.
2. Enter:
   ```text
   https://moyeenhaider3.github.io/memocare/privacy/
   ```
3. Save changes.
4. *(Recommended for Google Sign-In compliance)* In **App content → Data safety**, set the **Delete account URL** to:
   ```text
   https://moyeenhaider3.github.io/memocare/delete-account/
   ```
5. Go to **Publishing overview** and send changes for review.

### B. Google Play Billing Library 8.0.0+ Warning
- MemoCare `v2.0.9` (`versionCode 12`) uses **Google Play Billing Library `9.2.1`** (`com.android.billingclient:billing-ktx:9.2.1`) with automatic service reconnection enabled.
- Google Play checks **every active track** (Production, Open Testing, Closed Testing, and Internal Testing). If an older AAB built with Billing `< 8.0.0` is still active on *any* testing track, Play Console continues showing the warning.
- Upload the new `versionCode 12` (`2.0.9`) AAB to **every track that currently has an active release** (or pause/supersede inactive older testing tracks) and submit for review.
