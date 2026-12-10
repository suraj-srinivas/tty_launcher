# tty_ launcher — a native Android home screen

A native Android launcher for the Galaxy S24: no app icons, no wallpaper behind
the UI, no widgets. The interface is a terminal — a clock and battery bar, a
pad-driven favourites list, and a searchable app list. Control keys carry minimal
[Lucide](https://lucide.dev) line icons.

This branch is the **native Kotlin/View port** of the Flutter design. The app that
inspired it (and the Flutter implementation it was ported from) is preserved on
the `design/terminal-card` branch.

- Package: `dev.ssrinivas.minimal_home` · label **tty_ launcher**
- Status: **default home app** on the S24 · Play package ready (account/hosting steps in [`store/`](./store/README.md))
- Device: SM-S921U1 (Galaxy S24), Android 17 / API 37, 360×780 dp canvas
- Local project: `~/Work/minimal_home`

**Contributors: read [`AGENTS.md`](./AGENTS.md) first.** It has the build
commands, code map, prefs format, design constants, and the native-Android traps
already hit.

## Why native

The Flutter build was already near its practical limit, but every cold start had
to bring up the Flutter engine, Dart isolate and a Skia surface. The UI is text,
boxes and eight PNG masks, so it did not need a cross-platform renderer.

Measured on the S24 (`am start -W`, `dumpsys meminfo`):

| | Native (release) | Flutter (release) |
|---|---|---|
| Cold start | **~116–125 ms** | seconds (engine startup) |
| Warm start | **~79 ms** | ~200 ms+ |
| Foreground PSS | **~81 MB** | ~141 MB |
| APK | **~2.6 MB** | ~18 MB |

Native also survives low-memory pressure better because it has no engine isolate
or GPU render surface. It is still a user app, so it does not get the
preloaded-at-boot status of One UI Home.

## How it works

- **Screen 1** — a large 24 h clock (hh:mm), date, and battery bar with
  percentage (a lightning bolt appears while charging). Below it, a boxed
  terminal card with the favourites. It is the same height as the four-key pad,
  showing 10 apps at default type; extra favourites are revealed by the pad
  (touch scrolling is disabled inside the card). Nothing in the list is
  tappable: the right-hand pad moves an accent `>` cursor, and `enter` launches.
  `up`/`down` auto-repeat while held. The card and pad group is vertically
  centred between the battery header and the phone/camera row; the pad is
  centred against the card. The home page arrow is a boxed `right` key 20 dp
  below `down`.
- **Screen 2** — a boxed inline search above the alphabetical app list, in the
  same terminal card as screen 1 and with the same 16 dp side margins. The
  search field is the only blinking cursor (an accent block caret); list
  selection is accent `>` text. The settings key sits below the left arrow,
  same size as the pad keys and bottom-aligned with the card. Typing filters
  live; dragging the list carries the cursor to the row nearest the card centre.
  While the keyboard is up the right column lifts so `up`, `enter` and `down`
  stay tappable. Leaving the screen clears an active search and drops the
  keyboard.
- **Bottom keys** — phone and camera are wide icon keycaps. A missing
  dialer/camera opens the apps screen instead.
- **Settings** (long-press anywhere, or the settings key) — preset picker,
  lock-screen wallpaper, favourites editor, shortcut to the system Home-app
  setting.
- Back never exits the launcher: from screen 2 it returns to screen 1, and from
  the favourites editor it discards the edit. Page swipes and list taps are
  disabled by design.

## Presets

| id | palette | font | prompt |
|---|---|---|---|
| `green` | `#33FF33` on black, scanlines | JetBrains Mono | `>` |
| `amber` | `#FFB000` on black, scanlines | IBM Plex Mono | `»` |
| `dos` | `#E8E8E8` on `#080808`, scanlines | VT323 | `>` (uppercase listing) |
| `solarized` | `#002B36` / `#93A1A1` | JetBrains Mono | `λ` |
| `ubuntu` | `#300A24` / `#EEEEEC` | Ubuntu Mono | `$` (lowercase listing) |
| `paper` | `#F4F2ED` / `#121211` | JetBrains Mono | — |

Selection on both screens is accent `> app` text; the search field keeps a
blinking block caret.

Fonts and Lucide icon masks are bundled under
`android/app/src/main/assets/` with their licences.

## Build + deploy

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home/android
./gradlew :app:assembleDebug            # phone iteration (debug key, keeps data)
./gradlew :app:assembleRelease          # signed APK (upload key) for emulator
./gradlew :app:bundleRelease            # Play upload AAB
adb -s 192.168.1.126:43465 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 192.168.1.126:43465 shell am force-stop dev.ssrinivas.minimal_home
adb -s 192.168.1.126:43465 shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

Release builds use the Play upload key from `android/keystore.properties`
(gitignored). Without that file they fall back to the debug key so CI still
builds. The phone's current sideload is debug-signed: keep using
`assembleDebug` for it, or uninstall it once to install the Play build. Do not
change the application id casually.

Publishing assets, signing notes and the Play Console checklist live in
[`store/README.md`](./store/README.md).

Wireless ADB: `adb connect 192.168.1.126:43465`. If pairing expired, re-pair and
find ports with `adb mdns services` (`_adb-tls-pairing._tcp`, then
`_adb-tls-connect._tcp`).

Default home (already set; needed after a reset):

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
scripts/emulator.sh smoke       # build APK, install, launch, assert the UI
scripts/emulator.sh bundle      # build AAB, validate + install split APKs, assert
scripts/emulator.sh screenshot  # /tmp/opencode/emulator/screen.png
scripts/emulator.sh stop
```

`smoke` and `bundle` reset app data to defaults, then verify the home keys, apps
page, search field/list, settings sheet and favourites editor, taking
screenshots to `/tmp/opencode/emulator/`. Taps come from live UIAutomator
bounds (`scripts/ui.py`), so the same checks work with the emulator's gesture
nav and the phone's 3-button nav. `bundle` needs `bundletool` at
`~/.local/opt/bundletool.jar`.

Use the emulator for **layout, interaction and regression checks**. It cannot
reproduce your installed app set, Samsung One UI behaviour, real battery /
keyguard / wallpaper handling, process residency, or meaningful cold-start and
PSS numbers. Those still require the S24.

## Preferences (`SharedPreferences`, app-private)

The native build reads and writes the same store as the Flutter build
(`FlutterSharedPreferences`, every key prefixed `flutter.`), so installing it
over the old APK preserved everything. String lists use the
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
favourites: Calendar, WhatsApp, Maps, Gmail, Spotify, Gemini, Claude, CloudAI.
On this device the user has also added Messages, Settings, Slack and Chrome.

## Layout / limits

- All UI lives in `android/app/src/main/kotlin/dev/ssrinivas/minimal_home/`:
  `MainActivity.kt` wires pages, settings, editor and wallpaper; `Theme.kt` is
  the preset palette; `AppsRepository.kt` queries and sorts apps; `HomePage.kt`
  and `AppsPage.kt` are the two screens; `Views.kt` has the custom keycaps,
  favourites card and battery meter.
- Apps with identical labels (Google + Samsung Messages both "Messages")
  collapse to one entry, tie-break by package.
- No rename UI: `label_overrides` is seeded, not editable in-app.
- Search covers app labels only.
- A launcher cannot restyle One UI's keyguard; the generated wallpaper only
  paints the background behind Samsung's clock.
- The home card is exactly the four-key pad height (10 rows at default type).
  Further favourites are revealed by the pad; touch scrolling inside the card is
  disabled.
- Both pages stay mounted (`INVISIBLE`, not `GONE`) while the other is showing,
  so a return is instant. The clock timer updates only while screen 1 is
  current.
- Clock and battery updates stop while backgrounded; app-list reloads are
  throttled to 15 s. The wallpaper bitmap is generated off the main thread and
  recycled immediately after `WallpaperManager` copies it.
