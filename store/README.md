# Play Store release runbook

The code side is ready for an upload. This folder contains the listing copy,
graphics and privacy policy. The steps marked **you** need the Play Console
account or public hosting.

## Already done in the repo

- `targetSdk = 36` (Play requires API 36 for new apps since 31 Aug 2026).
- Package `dev.ssrinivas.minimal_home`, version `1.0.0` (`versionCode 1`).
- Android App Bundle: `android/app/build/outputs/bundle/release/app-release.aab`.
- Upload key generated at `~/.android-keystores/srj-terminal-upload.jks`
  (alias `upload`, RSA 4096, valid until 2054). Its local credentials are in
  `android/keystore.properties`; both are **gitignored**.
- Release APK and AAB are signed with that upload key. The AAB validates with
  bundletool and installs as split APKs on the API 36 emulator.
- Adaptive + monochrome + round icon, 512 px listing icon.
- Portrait-only layout, predictive-back handling, accessibility descriptions on
  custom views and rows.
- Privacy policy and full store listing copy.

**Back up `~/.android-keystores` and `android/keystore.properties` now.** They
are outside git. Losing the upload key blocks updates; Play App Signing key
resets are a support process, not a normal fix.

## 1. Play Console account — you

- Create a Google Play developer account ($25 one-time), complete identity and
  tax details, and accept the Developer Program Policies.
- If this is a personal account created after 13 Nov 2023, plan for a **closed
  test with at least 12 testers opted in continuously for 14 days** before
  production access. Internal testing does not count.
- Create the app in Play Console with package
  `dev.ssrinivas.minimal_home`, default language English, app (not game), free.

## 2. Play App Signing and upload — you

- Enroll in **Play App Signing**. Keep the local keystore as the **upload key**;
  Google holds the app signing key.
- Build the bundle:

```bash
cd android
JAVA_HOME=$HOME/.local/opt/jdk17 ./gradlew :app:bundleRelease
```

- Upload `app/build/outputs/bundle/release/app-release.aab`.
- Verify the upload certificate before uploading:

```bash
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
# SHA-256: 9006223c79209789981a4771c2409131fd8681ebd4cc71da2bea44679bde2834
```

- Test the exact bundle locally with split installs:

```bash
scripts/emulator.sh bundle
```

## 3. App content forms — you

Open **Policy → App content** and answer:

| Section | Answer |
|---|---|
| Privacy policy | Public HTTPS URL hosting `store/privacy-policy.html` |
| Ads | No ads |
| App access | All functionality available without login |
| Content rating | Fill the questionnaire; expected Everyone |
| Target audience | 13+; not child-directed |
| News app | No |
| COVID-19 contact tracing | No |
| Data safety | No data collected, no data shared |
| Government app | No |
| Financial features | No |
| Health | No |
| Permissions | No sensitive permissions; `SET_WALLPAPER` is normal |

**Privacy URL is a hard blocker:** Play requires a public URL. Publish
`store/privacy-policy.html` on any static HTTPS host (GitHub Pages, Cloudflare
Pages, Netlify, your own domain), then paste that URL into the listing. The
repo is private, so GitHub Pages needs either a public copy or a public gist/host.

Reviewer notes to paste into **App access → Instructions**:

> This is a home-screen launcher. It opens normally from the app drawer. Use the
> on-screen arrow pad: up/down move, enter opens, right opens the app drawer.
> Long-press the home screen for settings. "Set as home app" opens Android's
> system Home-app screen; no login, no credentials, no network access.

## 4. Store listing — you

Copy the fields from `listing.md`:

- App name: **tty_ launcher**
- Short and full description: from `listing.md`
- Category: **Personalization**
- Contact email: `surajsemailid@gmail.com`
- Graphics:
  - `store/icon-512.png` (512×512)
  - `store/feature-graphic-1024x500.png`
  - `store/screenshots/01-home-ubuntu.png` … `06-paper.png`
- Screenshots are 1080×2340. Play's phone limit is 2.3:1, so they pass; 9:16
  versions are only needed for large-format promotion.
- No promotional video required.
- The launcher is portrait-first for phones. Under **Release → Setup →
  Advanced settings → Form factors**, keep phones (and optionally foldables)
  and exclude tablets/Chromebooks unless a responsive large-screen layout is
  added. Android 16 may ignore portrait locks on large screens.

## 5. Testing and rollout — you

1. **Internal testing** first: upload the AAB, add yourself, install from the
   Play link, and check the launcher on the real S24.
2. **Closed testing** if your personal account requires it: 12 testers for 14
   continuous days, collect feedback, fix, then apply for production access.
3. **Pre-launch report**: review crashes, accessibility, and the screenshot
   device matrix. The emulator smoke test is the local equivalent for layout
   and interaction.
4. **Production**: create a release, review the countries/pricing (free), and
   roll out. Staged rollout is recommended.

## 6. Updating later

- Bump `versionCode` (must increase for every upload) and `versionName` in
  `android/app/build.gradle.kts`.
- Re-run `scripts/emulator.sh bundle`.
- Upload the new AAB. Do not replace the signing key.

## Local install note

The phone currently has a **debug-signed** sideload. The Play-signed build has a
different signature, so installing the upload-signed APK over it requires an
uninstall and loses favourites. Keep using `./gradlew :app:assembleDebug` for
phone iteration, or install the Play build once and keep that as the daily app.
