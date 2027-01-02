# Publishing to Google Play

Ready in the repository:

- `app.zoride` application id, target API 36
- signed AAB: `sh scripts/release.sh` → `dist/ZoRide.aab`
- no self-updater and no install-packages permission
- privacy policy: https://github.com/zgabor11/zoride/blob/main/PRIVACY.md
- privacy screen for Health Connect (`PrivacyActivity`)
- icon and screenshots: `store/`, `docs/images/`

To do in the Play Console (needs the developer account):

1. Create the app, turn on Play App Signing, upload `ZoRide.aab` (the local key is the upload key).
2. Data safety form: location, health and fitness data; processed on the device; see the policy for what is sent.
3. Health apps declaration and Health Connect permission justification (one line per permission).
4. Foreground service declaration: location, used only while recording.
5. Location permission declaration, content rating, target audience.
6. New personal accounts must run a closed test (12 testers, 14 days) before production.
