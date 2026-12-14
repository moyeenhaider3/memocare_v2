# MemoCare GitHub Pages App Link Hosting

Publish the contents of this `docs/` folder to your `moyeenhaider3.github.io` repository so that:

1. `https://moyeenhaider3.github.io/.well-known/assetlinks.json` is served at the domain root (note: include an empty `.nojekyll` file in the root of `moyeenhaider3.github.io` so GitHub Pages serves the `.well-known` directory).
2. `https://moyeenhaider3.github.io/memocare/join/index.html` is reachable at `https://moyeenhaider3.github.io/memocare/join?code=XXXXXX`.
3. Replace `REPLACE_WITH_GOOGLE_PLAY_APP_SIGNING_SHA256_FINGERPRINT` in `.well-known/assetlinks.json` with your SHA-256 certificate fingerprint from **Google Play Console → Setup → App signing**.

Once published, Android verifies the App Link automatically:
- **App installed:** Tapping the link in WhatsApp or SMS opens MemoCare directly to the invite approval screen.
- **App not installed:** The link opens this page and redirects straight to Google Play with `referrer=invite_code%3DXXXXXX`, which MemoCare reads automatically on first launch via Google Play Install Referrer.
