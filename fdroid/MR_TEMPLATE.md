# F-Droid merge-request draft

Use this as the description for the `fdroiddata` merge request. It follows the
New App inclusion template.

---

## New app: tty_ launcher (dev.ssrinivas.minimal_home)

- **Name:** tty_ launcher
- **App ID:** `dev.ssrinivas.minimal_home`
- **License:** MIT (`LICENSE`)
- **Source:** https://github.com/suraj-srinivas/srj-terminal-phone
- **Issue tracker:** https://github.com/suraj-srinivas/srj-terminal-phone/issues
- **Categories:** System, Theming
- **Summary:** A text-only terminal home screen
- **Build commit:** `5fd265bc29992a8ff3c61c0803de697cc5b4ef78`
- **Version:** 1.0.0 (versionCode 1)
- **Release tag:** `v1.0.0`
- **Fastlane:** `fastlane/metadata/android/en-US/`

### Checklist

- [x] The app is free software under MIT, with source published.
- [x] No ads, tracking, analytics, accounts or telemetry.
- [x] No internet permission and no network code.
- [x] No proprietary dependencies; only the Kotlin standard library at runtime.
- [x] No binary blobs or prebuilt APKs are shipped.
- [x] No `QUERY_ALL_PACKAGES`; the launcher uses a narrow `<queries>` entry to
      list launcher activities.
- [x] Fonts are OFL/UFL; Lucide icons are ISC. Full notices are in the source
      and `THIRD_PARTY_NOTICES.md`.
- [x] Release build is intentionally unsigned; F-Droid signs it.
- [x] The build was tested from a clean clone of the build commit.

### Build notes

```yaml
Builds:
  - versionName: 1.0.0
    versionCode: 1
    commit: 5fd265bc29992a8ff3c61c0803de697cc5b4ef78
    subdir: android
    gradle:
      - yes
    output: app/build/outputs/apk/release/app-release-unsigned.apk
```

- Toolchain: AGP 9.3.1, Gradle 9.5.0, JDK 17, compileSdk/targetSdk 36.
- Clean-clone test: `cd android && ./gradlew :app:assembleRelease` produced
  `app/build/outputs/apk/release/app-release-unsigned.apk` (2.6 MB).
- `UpdateCheckMode: Tags` is restricted to semver tags so the old Flutter
  `v1.0-standard` tag is ignored.
- Fastlane title, short/full descriptions, changelog, 512 px icon and six phone
  screenshots are present.

### App notes

`tty_ launcher` is a portrait-first phone launcher. It reads installed launcher
activities only to render its own app list; no data leaves the device. The
optional wallpaper action writes the system/lock wallpaper only after the user
taps it, and Android's wallpaper picker can change it back.

---

After maintainer review, the recipe is copied to
`metadata/dev.ssrinivas.minimal_home.yml` in `fdroiddata`.
