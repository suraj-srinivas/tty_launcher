# tty_ launcher

A text-only terminal home screen for Android. No app icons, widgets or
wallpaper behind the UI — just a 24-hour clock, a battery bar, a pad-driven
favourites drawer and a searchable app list, set in JetBrains Mono.

| Home | Apps | Settings |
|---|---|---|
| <img src="screenshots/home.png" width="240"> | <img src="screenshots/apps.png" width="240"> | <img src="screenshots/settings.png" width="240"> |

## Download

[**Download the APK**](https://github.com/suraj-srinivas/srj-terminal-phone/releases/latest/download/tty-launcher-1.0.0.apk)
— Android 11+, ~3.2 MB. This is a debug-signed sideload build: open it on the
phone and allow installs from your browser or file manager.

## Features

- **Favourites drawer** — up/down to move, enter to launch, auto-repeat when
  held. The terminal card runs from the header down to the bottom keys.
- **Four control keys** in two units: `up`/`down` for navigation, a wider
  gutter, then `enter` and the circled-`i` info key.
- **App actions** — the info key opens a short terminal-style menu for the
  selected app: reorder, uninstall and app info. Reorder turns the arrows into
  a move cursor; enter confirms, Back cancels.
- **App drawer** — live search, alphabetical list, and the same control stack
  under the search field. Swipe left/right to switch screens.
- **Six presets**, all JetBrains Mono at the same metrics. Solarized is the
  default.
- **No internet permission**, ads, analytics, accounts or app icons. Settings
  are stored on the device only.

## Themes

| Preset | Palette | Notes |
|---|---|---|
| `solarized` | `#002B36` / `#93A1A1` | default, blue accent |
| `green` | `#0A130C` / `#A8D5B2` | muted sage, scanlines |
| `amber` | `#15100A` / `#D7B27A` | muted sand, scanlines |
| `dos` | `#141414` / `#CFCFCF` | soft grey, scanlines |
| `ubuntu` | `#2B1220` / `#E6E3DD` | terracotta accent |
| `paper` | `#FBFAF7` / `#121211` | light mode |

<img src="screenshots/paper.png" width="240" alt="Paper theme">

## Build

Needs JDK 17 and Android SDK 36.

```bash
cd android
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To make it the home app:

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
```

The downloadable APK is a debug-signed sideload build; `assembleRelease` is
unsigned. CI builds debug, release and lint on every push.

## License

MIT — see [LICENSE](./LICENSE). Bundled fonts (JetBrains Mono, VT323, IBM Plex
Mono, Ubuntu Mono) and Lucide icons keep their own licences; see
[THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md).
