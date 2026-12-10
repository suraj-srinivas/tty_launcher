# Third-party notices

`tty_ launcher` is distributed under the MIT license (see `LICENSE`). It
bundles the following third-party assets and runtime code under their own
permissive licenses.

## Fonts

| Asset | License | Files |
|---|---|---|
| JetBrains Mono | SIL Open Font License 1.1 | `android/app/src/main/assets/fonts/JetBrainsMono-*.ttf`, `JetBrainsMono-OFL.txt` |
| IBM Plex Mono | SIL Open Font License 1.1 | `android/app/src/main/assets/fonts/IBMPlexMono-Regular.ttf`, `IBMPlexMono-OFL.txt` |
| VT323 | SIL Open Font License 1.1 | `android/app/src/main/assets/fonts/VT323-Regular.ttf`, `VT323-OFL.txt` |
| Ubuntu Mono | Ubuntu Font Licence 1.0 | `android/app/src/main/assets/fonts/UbuntuMono-Regular.ttf`, `UbuntuMono-UFL.txt` |

OFL: https://openfontlicense.org/
Ubuntu Font Licence: https://ubuntu.com/legal/font-licence

## Icons

The eight control glyphs and the app prompt are derived from
[Lucide](https://lucide.dev), licensed under the ISC License. The full notice
and asset list are in `android/app/src/main/assets/icons/NOTICE.md`.

## Runtime code

| Component | License |
|---|---|
| Kotlin standard library (packaged in the APK) | Apache License 2.0 |
| Android framework APIs (platform) | Apache License 2.0 |

Build-time tooling (Gradle, Android Gradle Plugin, Kotlin compiler) is not
distributed in the APK. Their notices are available from their respective
projects.

## App artwork

The app icon, adaptive icon, prompt mark and feature artwork are original work
by the project authors and are covered by the MIT license unless a file says
otherwise.
