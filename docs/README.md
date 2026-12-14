# MemoCare GitHub Pages App Link Hosting

Publish the contents of this `docs/` folder to your `moyeenhaider3.github.io` repository so that:

1. `https://moyeenhaider3.github.io/.well-known/assetlinks.json` is served at the domain root (keep the empty `.nojekyll` file in the root of `moyeenhaider3.github.io` so GitHub Pages serves the `.well-known` directory).
2. `https://moyeenhaider3.github.io/memocare/join/index.html` is reachable at `https://moyeenhaider3.github.io/memocare/join?code=XXXXXX`.
3. Replace `REPLACE_WITH_GOOGLE_PLAY_APP_SIGNING_SHA256_FINGERPRINT` in `.well-known/assetlinks.json` with your SHA-256 certificate fingerprint from **Google Play Console → Setup → App signing** (uppercase colon-separated hex).

## Verify After Publishing

1. Confirm the Asset Links file is publicly reachable with HTTP 200 and valid JSON:
   ```bash
   curl -i https://moyeenhaider3.github.io/.well-known/assetlinks.json
   ```
2. Confirm Android verified the domain on a test device with the Play-signed app installed:
   ```bash
   adb shell pm get-app-links io.github.moyeenhaider3.memocare
   ```
   Look for `moyeenhaider3.github.io: verified`.

Once verified, Android handles the HTTPS invite link automatically:
- **App installed:** Tapping the link in WhatsApp or SMS opens MemoCare directly to the invite approval screen.
- **App not installed:** The link opens this page and redirects straight to Google Play with `referrer=invite_code%3DXXXXXX`, which MemoCare reads automatically on first launch via Google Play Install Referrer.
