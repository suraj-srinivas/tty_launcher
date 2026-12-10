# F-Droid submission

F-Droid builds from source and signs the APK itself. There is no store
signing key, AAB or upload step in this project.

## What is here

- `fdroid/metadata/dev.ssrinivas.minimal_home.yml` — the metadata recipe to
  copy into the `fdroiddata` repository.
- `fastlane/metadata/android/en-US/` — title, short/full description, icon,
  phone screenshots and changelog, which F-Droid reads automatically.
- `MR_TEMPLATE.md` — a ready-to-paste GitLab merge-request description.
- `LICENSE` — MIT.
- `THIRD_PARTY_NOTICES.md` — OFL/UFL font and ISC icon notices.

## Before submitting

1. Make the GitHub repository **public**. F-Droid cannot build a private repo.
2. Merge the native launcher into the default branch and push it.
3. Tag the release:
   ```bash
   git tag -a v1.0.0 -m "tty_ launcher 1.0.0"
   git push origin main v1.0.0
   ```
4. Confirm a clean unsigned release build:
   ```bash
   cd android
   ./gradlew :app:assembleRelease
   ls app/build/outputs/apk/release/app-release-unsigned.apk
   ```
5. Make sure `versionCode` and `versionName` in
   `android/app/build.gradle.kts` match the metadata, and add
   `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
6. Put the **full commit hash** of the tagged commit in `Builds.commit`, not the
   tag name. F-Droid rejects tags and branches in a hand-written recipe. Use
   `git rev-parse v1.0.0^{commit}`.

## Submit the metadata

F-Droid keeps app metadata in its GitLab project, not in this repository. The
copy in `fdroid/` is the proposed recipe.

1. Create a GitLab account and fork
   [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata).
2. Clone your fork and add one file:
   ```bash
   git clone https://gitlab.com/<your-account>/fdroiddata.git
   cd fdroiddata
   git checkout -b tty-launcher
   cp /path/to/minimal_home/fdroid/metadata/dev.ssrinivas.minimal_home.yml metadata/
   ```
3. Validate and commit:
   ```bash
   fdroid lint dev.ssrinivas.minimal_home
   git add metadata/dev.ssrinivas.minimal_home.yml
   git commit -m "Add tty_ launcher"
   git push origin tty-launcher
   ```
4. Open a merge request from your branch to `fdroid/fdroiddata` and use the
   **New App** template. [`MR_TEMPLATE.md`](./MR_TEMPLATE.md) has a filled-in
   draft covering the app ID, license, source, build and inclusion checks.

F-Droid maintainers review the recipe, run the build server, and may ask for
small changes. After inclusion there is no manual APK upload: releases are
built from tags.

## Release checklist

- Bump `versionCode` and `versionName`.
- Add a changelog file named after the new version code.
- Rebuild the release (unsigned) and run `scripts/emulator.sh smoke` with the
  debug build.
- Tag `v<versionName>` and push.
- Update `Builds`, `CurrentVersion` and `CurrentVersionCode` in the fdroiddata
  metadata and open a pull request.
