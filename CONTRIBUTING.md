# Contributing to tty_ launcher

Thanks for helping. This is a small native Android launcher; the whole UI is
Kotlin and framework Views.

## Before you start

- Read `AGENTS.md`. It documents the design constants, code map and the native
  traps that have already cost time.
- By contributing you agree that your contribution is licensed under the
  project's MIT license.
- Do not add proprietary dependencies, analytics, ads, or network code. The
  app intentionally has no internet permission.

## Build

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd android
./gradlew :app:assembleDebug
```

`assembleRelease` intentionally produces an **unsigned** APK. F-Droid signs its
own builds; local testers should use the debug APK. Do not add a signing config
or commit a keystore.

## Test

```bash
cd ..
scripts/emulator.sh smoke
```

This boots the headless `terminal_s24` AVD, installs the debug build, and checks
home, apps, search, settings and the favourites editor, writing screenshots to
`/tmp/opencode/emulator/`. The phone is not required.

Before opening a pull request:

```bash
cd android
./gradlew :app:lintRelease
```

Lint warnings are tolerated, errors are not. Also run the emulator smoke test
for any layout or interaction change.

## What to change

- Keep the terminal design language: text, boxes, one-pixel frames, the bundled
  fonts and Lucide glyphs. New icons must come from the same set.
- Update `AGENTS.md` and `README.md` with behaviour, spacing, platform or build
  changes in the same commit.
- Bump `versionCode` and `versionName` for a release and add a
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
- F-Droid metadata lives in `fdroid/metadata/`; update `Builds` when releasing a
  new tag.

## Pull requests

- Branch from `main`, keep the change focused, and explain the user-visible
  effect.
- Include the commands you ran and any device/emulator results.
- Do not force-push a shared branch or rewrite published history.
