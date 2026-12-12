# tty_ launcher — a native Android terminal home screen

A text-only Android home screen: no app icons, no wallpaper behind the UI, no
widgets. The interface is a clock, a battery bar, a pad-driven favourites drawer
and a searchable app drawer. Control keys carry minimal
[Lucide](https://lucide.dev) line icons.

`tty_ launcher` is free software under the **MIT license**. The Flutter design
branch it was ported from is preserved on `design/terminal-card`.

- Package: `dev.ssrinivas.minimal_home` · label **tty_ launcher**
- Source: https://github.com/suraj-srinivas/srj-terminal-phone
- License: [MIT](./LICENSE) · [third-party notices](./THIRD_PARTY_NOTICES.md) · [privacy](./PRIVACY.md)
- F-Droid: metadata and submission notes in [`fdroid/`](./fdroid/README.md)
- Device used for development: SM-S921U1 (Galaxy S24), Android 17 / API 37,
  360×780 dp canvas
- Package target: `minSdk 30`, `targetSdk 36`

**Contributors: read [`AGENTS.md`](./AGENTS.md) first.** It has the build
commands, code map, prefs format, design constants and native-Android traps
already hit. See also [`CONTRIBUTING.md`](./CONTRIBUTING.md).

| Home | Apps | Settings |
|---|---|---|
| ![](fastlane/metadata/android/en-US/images/phoneScreenshots/1.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/2.png) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/4.png) |

## Why native

The Flutter version was already near its practical limit, but every cold start
had to bring up the Flutter engine, Dart isolate and a Skia surface. The UI is
text, boxes and eight PNG masks, so it did not need a cross-platform renderer.

Measured on the S24 (`am start -W`, `dumpsys meminfo`):

| | Native (release) | Flutter (release) |
|---|---|---|
| Cold start | **~116–125 ms** | seconds (engine startup) |
| Warm start | **~79 ms** | ~200 ms+ |
| Foreground PSS | **~81 MB** | ~141 MB |
| APK | **~2.6 MB** | ~18 MB |

It is still a user app, so it does not get the preloaded-at-boot status of a
stock system launcher.

## How it works

- **Screen 1** — a large 24 h clock (hh:mm), date, and battery bar with
  percentage (a lightning bolt appears while charging). Below it, a recessed
  terminal panel with the favourites. It extends from below the header down to
  the phone/camera keys; extra favourites are revealed by the pad (touch
  scrolling is disabled inside the card). Nothing in the list is
  tappable: the pad moves an accent `>` cursor, and `enter` launches.
  `up`/`down` auto-repeat while held. The card and pad group is vertically
  centred between the battery header and the phone/camera row; the pad's `up`
  key lines up with the card's top edge. The info key (a small circled `i`)
  follows `down` after one gap and opens the app menu. Keycaps use
  a subtle 8-bit bevel: 8 dp rounded corners, a 2 dp top/left highlight and
  bottom/right shade, and a
  flat inset top face. There is no button outline or outer shadow; `enter` is a
  solid accent key with a page-coloured glyph (ink on paper). The app menu is a
  short in-window strip in the terminal-card style — `>` on the selected row in
  bold accent, no row fill — with uninstall and app info, plus reorder on the
  home screen; the arrows move the cursor, `enter` activates, and Back — or the
  info key again — dismisses it. A slim inverted title bar attached above the
  strip reads `press ⓘ button again to close`. Reorder turns
  the arrows into a move cursor (↕) and attaches a slim inverted title bar
  (`use arrows to move, enter to confirm`) to the card's top edge until `enter`
  confirms or Back cancels. The terminal card is a recessed panel with rounded
  10 dp corners, a 2 dp inset bevel and a thin outline.
- **Screen 2** — a boxed 64 dp inline search above the alphabetical app list, in
  the same recessed terminal card as screen 1 and with the same 16 dp side
  margins. The search field is the only blinking cursor (an accent block
  caret); list selection is accent `>` text. The arrows sit under the search box;
  the info key above the 62×60 settings key at the bottom-right opens the
  app-options menu, and the settings key opens the launcher settings. Typing filters
  live; dragging the list carries the cursor to the row nearest the card centre.
  While the keyboard is up only the bottom settings key lifts, so it stays
  tappable. Leaving the screen clears an active search and drops the keyboard.
- **Page switching** — horizontal swipes move between the two screens (swipe
  left for apps, right for home); the pad no longer has page arrows.
- **Bottom keys** — phone and camera are wide icon keycaps. A missing
  dialer/camera opens the apps screen instead.
- **Settings** (hold still on the home screen until release, or the bottom
  settings key on screen 2) — preset picker, lock-screen wallpaper, favourites
  editor, shortcut to the system Home-app setting. Swipes never open settings.
  **Solarized is the default on a fresh install.**
- Back never exits the launcher: from screen 2 it returns to screen 1, and from
  the favourites editor it discards the edit. List rows are not tappable.

## Presets

| id | palette | font | prompt |
|---|---|---|---|
| `green` | `#A8D5B2` on `#0A130C`, scanlines | JetBrains Mono | `>` |
| `amber` | `#D7B27A` on `#15100A`, scanlines | JetBrains Mono | `»` |
| `dos` | `#CFCFCF` on `#141414`, scanlines | JetBrains Mono | `>` (mixed-case listing) |
| `solarized` | `#002B36` / `#93A1A1` | JetBrains Mono | `λ` |
| `ubuntu` | `#2B1220` / `#E6E3DD` | JetBrains Mono | `$` |
| `paper` | `#F4F2ED` / `#121211` | JetBrains Mono | — |

Selection on both screens is accent `> app` text; the search field keeps a
blinking block caret. **Solarized is the default preset**, and the app icon uses
its base03 background, blue prompt and base1 underscore. All visible labels,
dates and alphabetical headers are lower case.

The terminal card is **always a darker shade than the page**. Green, amber, DOS
and Ubuntu use muted, lower-saturation palettes so they stay calm next to
Solarized and Paper; the green/amber phosphor is sage/sand rather than neon.

JetBrains Mono metrics are used by **every** preset, so sizes, line height,
spacing and wrapping are identical everywhere. The other bundled font families
remain in the assets for optional future presets but are not active. Fonts and
Lucide icon masks are bundled under `android/app/src/main/assets/` with their
licences.

## Build

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home/android
./gradlew :app:assembleDebug            # signed with the debug key, for local testing
./gradlew :app:assembleRelease          # unsigned APK, for F-Droid-style signing
./gradlew :app:lintRelease
```

`assembleRelease` is deliberately **unsigned**. F-Droid builds from source and
signs with its own key; do not commit a keystore. Local testers should install
the debug APK.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am force-stop dev.ssrinivas.minimal_home
adb shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

Set as home app (already set on the development device; needed after a reset):

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Revert: **Settings → Apps → Choose default apps → Home app → minimalist phone**
(`com.qqlabs.minimalistlauncher`).

## Emulator (no phone needed)

A headless AVD is installed on this machine: `terminal_s24`, API 36 Google APIs,
x86_64, 1080×2340 @ 480 dpi — the same 360×780 dp canvas as the S24. KVM is used
when available; rendering is SwiftShader so no display is required.

```bash
scripts/emulator.sh start       # boot if needed (~40 s cold)
scripts/emulator.sh smoke       # build debug APK, install, launch, assert the UI
scripts/emulator.sh screenshot  # /tmp/opencode/emulator/screen.png
scripts/emulator.sh stop
```

`smoke` resets app data to defaults, then verifies the home keys, apps page,
search field/list, settings sheet and favourites editor, taking screenshots to
`/tmp/opencode/emulator/`. Taps come from live UIAutomator bounds
(`scripts/ui.py`), so the same checks work with the emulator's gesture nav and
the phone's 3-button nav.

Use the emulator for **layout, interaction and regression checks**. It cannot
reproduce a real installed app set, One UI behaviour, battery / keyguard /
wallpaper handling, process residency, or meaningful cold-start and PSS
numbers. Those still need a phone.

## F-Droid

The recipe is in [`fdroid/metadata/dev.ssrinivas.minimal_home.yml`](./fdroid/metadata/dev.ssrinivas.minimal_home.yml)
and the listing assets are in `fastlane/metadata/android/en-US/`.

- License: **MIT**
- No ads, tracking, analytics or internet permission.
- Runtime dependencies: none beyond the Kotlin standard library.
- Release APK is unsigned; F-Droid signs its build.
- Build source: public Git tag `v1.0.0`, `subdir: android`, Gradle release build.

See [`fdroid/README.md`](./fdroid/README.md) for the submission steps and
[`fdroid/MR_TEMPLATE.md`](./fdroid/MR_TEMPLATE.md) for the merge-request draft.

## Preferences (`SharedPreferences`, app-private)

The native build reads and writes the same store as the Flutter version
(`FlutterSharedPreferences`, every key prefixed `flutter.`). String lists use the
`LIST_PREFIX + "!" + JSON` encoding; older Java-serialized Base64 lists are
accepted on read.

| Key | Type | Meaning |
|---|---|---|
| `favorites` | StringList | ordered packages on the home screen |
| `favorites_seed` | int | `2` once the reference order was seeded |
| `label_overrides` | JSON | `package → label`; seeded `xyz.chatboxapp.chatbox → CloudAI` |
| `light` | bool | paper palette |
| `terminal_style` | string | `green` / `amber` / `dos` / `solarized` / `ubuntu` |

`pm clear dev.ssrinivas.minimal_home` resets everything and re-seeds the
favourites. Settings never leave the device.

## Layout / limits

- All UI lives in `android/app/src/main/kotlin/dev/ssrinivas/minimal_home/`:
  `MainActivity.kt` wires pages, settings, editor and wallpaper; `Theme.kt` is
  the preset palette; `AppsRepository.kt` queries and sorts apps; `HomePage.kt`
  and `AppsPage.kt` are the two screens; `Views.kt` has the custom keycaps,
  favourites card and battery meter.
- Apps with identical labels collapse to one entry, tie-break by package.
- No rename UI: `label_overrides` is seeded, not editable in-app.
- Search covers app labels only.
- A launcher cannot restyle One UI's keyguard; the generated wallpaper only
  paints the background behind Samsung's clock.
- The home card fills the space between the header and the bottom keys; further
  favourites are revealed by the pad, and touch scrolling inside the card is
  disabled.
- Both pages stay mounted (`INVISIBLE`, not `GONE`) while the other is showing,
  so a return is instant. The clock timer updates only while screen 1 is
  current.
- Clock and battery updates stop while backgrounded; app-list reloads are
  throttled to 15 s. The wallpaper bitmap is generated off the main thread and
  recycled immediately after `WallpaperManager` copies it.
- Portrait-first for phones. Android 16 may ignore a portrait lock on large
  screens; a responsive tablet layout is a future improvement.

## Credits

- Active font: JetBrains Mono (OFL). IBM Plex Mono, VT323 and Ubuntu Mono are
  bundled for optional future presets under their respective licences.
- Icons: [Lucide](https://lucide.dev) (ISC).
- Design ported from the project's Flutter branch.

See [`THIRD_PARTY_NOTICES.md`](./THIRD_PARTY_NOTICES.md) for details.

## Contributing

Fork the repository, branch from `main`, build and run the emulator smoke test,
then open a pull request. Read [`CONTRIBUTING.md`](./CONTRIBUTING.md). By
contributing you agree to license your changes under MIT.
