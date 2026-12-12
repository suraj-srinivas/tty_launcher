# AGENTS.md — tty_ launcher (native Android)

Handoff notes for anyone picking this up. Written from the state of the S24 as of
2026-12-09. If something here disagrees with the device or the code, trust the
device/code and update this file.

This branch is the **native Kotlin/View port**, released under the **MIT**
license. The Flutter implementation it was ported from is preserved on
`design/terminal-card`; this branch has no Flutter toolchain, engine or Dart
sources. F-Droid metadata lives in `fdroid/`; listing assets in `fastlane/`.

---

## 0. Docs are part of "done"

When you change behaviour, update this file and `README.md` in the same commit:

| Change | Update |
|---|---|
| preset / palette / font / prompt | §8 + README **Presets** |
| typography, spacing, keycaps | §8 + README **How it works** |
| build, device, ADB, install | §3 / §4 |
| a new trap or bug fix | §9 |
| timers, polling, reloads | §11 |
| screens/gestures/behaviour | §5 + README **How it works** |

CI (`.github/workflows/ci.yml`) builds debug + unsigned release and runs lint on every push/PR.

## 1. What this is

A custom Android home screen for a Galaxy S24. Terminal-style UI: clock, date,
battery bar, a pad-driven list of favourite apps, and a searchable alphabetical
app list. No app icons, no wallpaper behind the UI, no widgets. Small Lucide
pictograms are used only on the control keys.

- Package: `dev.ssrinivas.minimal_home` (label **tty_ launcher**)
- License: **MIT** (see `LICENSE`); fonts/icons under OFL/UFL/ISC
- Local project: `~/Work/minimal_home`
- Repo: `github.com/suraj-srinivas/srj-terminal-phone`
- **Installed and set as the default home app** on the development S24
- The phone runs a debug-signed sideload, so `assembleDebug` updates it. Release
  APKs are intentionally unsigned for F-Droid; installing an F-Droid build over
  the sideload requires an uninstall.

## 2. Versions / history

- **`main`** — the open-source native app (this port); plain Android Views.
- **`design/terminal-card`** — the Flutter branch this was ported from; kept for
  design reference and history.
- **`v1.0.0`** — first open-source/F-Droid release.
- `tag v1.0-standard` — the original slate "minimalist phone" rebuild.

## 3. Device + environment

| | |
|---|---|
| Model | SM-S921U1 (Galaxy S24, US unlocked) |
| OS | Android 17 / API 37, One UI |
| ABI | `arm64-v8a` |
| Panel | 1080×2340 @ 480 dpi → **360×780 dp canvas**, dpr 3.0 |
| ADB | wireless; use `adb connect <phone-ip>:<port>` |
| Java | `~/.local/opt/jdk17` |
| Android SDK | `~/Android/Sdk` (platform 36, build-tools 36.x) |
| Build | AGP 9.3.1 (built-in Kotlin), Gradle 9.5.0, `minSdk 30`, `target/compileSdk 36` |
| Emulator | AVD `terminal_s24`: API 36 `google_apis/x86_64`, 1080×2340 @ 480 dpi (360×780 dp), KVM + SwiftShader |

Wireless debugging pairing expires: the pairing port is random each time it is
opened. Re-pair with a fresh code and find the ports via `adb mdns services`
(`_adb-tls-pairing._tcp`, then `_adb-tls-connect._tcp`).

The phone has a **secure lock credential**. ADB input cannot get past it: unlock
by hand before bringing the launcher to the front for screenshots or memory
measurements. `KEYCODE_WAKEUP` only lights the lock screen.

## 4. Build, deploy, default home

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home/android
./gradlew :app:assembleDebug      # signed with the debug key; local testing
./gradlew :app:assembleRelease    # unsigned APK for F-Droid-style signing
./gradlew :app:lintRelease
D=<phone-ip>:<port>
adb -s "$D" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$D" shell am force-stop dev.ssrinivas.minimal_home
adb -s "$D" shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

The release APK is **unsigned on purpose**; F-Droid signs its own build. Do not
add a signing config or commit a keystore.

### Emulator workflow

```bash
scripts/emulator.sh start       # boot terminal_s24 if needed
scripts/emulator.sh smoke       # build debug APK + install + assert all screens
scripts/emulator.sh screenshot  # /tmp/opencode/emulator/screen.png
scripts/emulator.sh stop
```

`smoke` uninstalls/reinstalls the debug app, so every run starts from the green
preset and seeded favourites. Taps use live `uiautomator` bounds via
`scripts/ui.py`, not hard-coded coordinates. Use it for functional regression;
never for performance claims (the emulator is not the S24).

Set as home app (already set; after a reset):

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Revert to the previous launcher (minimalist phone, still installed):
**Settings → Apps → Choose default apps → Home app → minimalist phone**
(`com.qqlabs.minimalistlauncher`).

**Reinstalling keeps app data and the default-home assignment. Do not change the
application id casually — it looks like a new app and resets both.**

APK size: **~2.6 MB release**. Cold start on the S24: **~116–125 ms** release
(`am start -W`), warm ~79 ms. Foreground PSS: **~81 MB** (Flutter was ~141 MB).

## 5. What the current build does

### Screen 1 — favourites

- Centred header: 24 h clock **hh:mm** (56 sp bold), short date (`Wed 09 Dec
  2026`, 14 sp), battery bar plus percentage (14 sp). While charging, a painted
  lightning bolt appears in the preset accent. Battery comes from the sticky
  `ACTION_BATTERY_CHANGED` broadcast.
- Favourites live in a **recessed terminal panel**: `surface` face, 10 dp
  rounded corners, a 2 dp dark top/left bevel, a 2 dp light bottom/right lip,
  and a 1 dp `line` outline; 18 dp horizontal padding, 14 dp top / 12 dp bottom.
  The card **fills the middle area**, from 28 dp below the header to 12 dp above
  the phone/camera row, so the number of visible rows follows the screen height.
  Extra favourites are revealed by the pad; touch scrolling inside the card is
  disabled. Rows are 16 sp at 1.6 line height; every label is lower
  case. Selected row is `> app` in accent bold; idle rows have a leading space.
  Rows are **not tappable**.
- Card + pad group is vertically centred between the battery header and the
  phone/camera row; the card keeps its original top edge but runs down to the
  bottom keys. The pad is top-aligned with the card's top edge: `up`, `enter`,
  `down` then the info key, all 12 dp apart, so the bottom of the column clears
  the camera. Home pad: 62×60 keys, one 12 dp gap, Lucide 26 px icons; `enter`
  has an accent top face. The **info key** (a small lowercase `i` inside a thin
  circle, drawn as text) sits 12 dp below `down` and opens the app menu. `up`/`down` fire on
  press and auto-repeat (350 ms, then every 110 ms); `enter` and the menu key
  fire on release. The menu is a **headerless in-window strip**, not a Dialog,
  only as tall as its rows, so the pad stays live. It reuses the recessed
  `TerminalPanel` and the card's text style: the selected row is `> label` bold
  accent, idle rows are `  label` in fg, with no row fill. `up`/`down` move the
  `>` cursor, `enter` activates, Back closes. There is no scrim; rows are also
  tappable. The info key toggles the strip, so pressing it again dismisses it
  without choosing anything. A slim inverted title bar (fg fill, bg text, 10 sp,
  top corners rounded) is attached above the strip and reads
  `press ⓘ button again to close`. It carries `reorder` on home, plus `uninstall` and
  `app info`.
  `reorder` closes the strip and puts the favourites card in move mode: the
  cursor becomes `↕`, and a slim inverted title bar attached to the card's top
  edge reads `use arrows to move, enter to confirm` (10 sp, bg text on fg,
  top corners rounded). `up`/`down` (including auto-repeat) move the selected app
  through the list, `enter` confirms, and Back — or leaving the page — cancels
  and restores the old order. Haptics: selection click per initial step, light
  impact for enter/actions; there is no enter long-press.
- Bottom: **phone** and **camera** split the full width (12 dp gap, 60 dp tall,
  each half ~158 dp on a 360 dp canvas). Missing dialer/camera falls back to
  opening the apps page.
- Hold still anywhere (except keys) and release to open settings. Swipes never
  open settings; the stationary-hold detector waits for ACTION_UP.

### Screen 2 — apps

- Boxed inline search (64 dp, 10 dp radius matching the card, preset prompt
  inside, 17 sp, 16 dp side padding, live filter, border brightens on focus).
  The whole box is a tap target — prompt and padding included. The `x` clear
  control has a 48×48 dp target (22 sp glyph). The size is theme-independent so
  every preset matches. The keyboard overlays; the page does not resize
  (`windowSoftInputMode=adjustNothing`, decor-fits off). Tapping the list or pad
  dismisses the keyboard. Filtering jumps the list to the top.
- Leaving screen 2 clears an **active** search and drops the keyboard; a quiet
  page keeps its cursor and scroll.
- Alphabetical app list inside the **same recessed panel** as screen 1, filling from
  the search box to the 8 dp bottom inset. Screen padding is 16 dp. The pad sits
  directly under the search box, and the settings key is bottom-right, outside
  the card. `[A]` headers are 11 sp; rows 16 sp at 1.6 line height. Selected row is accent
  `> app`, idle rows a leading space. The search field is the **only** blinking
  cursor (an accent block caret). Rows are not tappable; the pad moves the cursor
  and `enter` launches. The info key above the config key opens the app-options
  menu for the selected row (and drops the keyboard first). `up`/`down` repeat as
  above. Touch scrolling is allowed;
  the cursor snaps to the row nearest the card centre.
- Pad has `up`, `enter`, `down`, then a 62×60 info key (circled `i`), one gap below
  `down`, immediately under the search box; the real 62×60 settings key (sliders,
  launcher settings) is anchored to the bottom of the right column.
  While the keyboard is up only the bottom settings key lifts, by the IME inset
  beyond a **146 dp clearance** (cap 220 dp); the pad is already above the IME.
- Both pages stay mounted; the inactive one is `INVISIBLE`, not `GONE`, so
  returning is instant.

### Shared

- Page switches animate horizontally over 220 ms. Horizontal swipes switch pages
  (left for apps, right for home); they are suppressed while the app menu, the
  favourites editor or reorder mode is active. The pad no longer has page arrows.
- Status bar hidden (insets controller); navigation bar stays and is padded
  under by the root view. Re-hidden on resume and window focus.
- Back never leaves the launcher. On API 33+ an `OnBackInvokedCallback` replaces
  the legacy hook: it closes the favourites editor (discarding), or returns from
  screen 2 to screen 1. On screen 1 it does nothing.
- Resuming the activity always returns to screen 1 and clears an active search,
  matching the Flutter behaviour.
- The lock screen cannot be restyled by a launcher. *lock screen wallpaper*
  renders the preset background (+ scanlines on phosphor presets, no text) and
  applies it to `FLAG_SYSTEM`/`FLAG_LOCK`. One UI keeps its own clock.
- Long-press `enter`: `ACTION_APPLICATION_DETAILS_SETTINGS` for app info and
  `ACTION_DELETE` for uninstall (Android always shows its own confirmation; the
  app list is force-reloaded on resume). Reorder mode rewrites the package order
  in `repo.favorites` and re-derives `favoriteRows`, so uninstalled or
  duplicate-label entries cannot leave the cursor pointing at the wrong row;
  cancelling restores the pre-mode snapshot.
- Presets: see §8. Solarized is the fresh-install default.
- F-Droid metadata: `fdroid/metadata/dev.ssrinivas.minimal_home.yml`; listing
  text and screenshots: `fastlane/`. The app is portrait-first; a responsive
  large-screen layout is a future improvement (Android 16 may ignore the
  portrait lock on large screens).

## 6. Code map

All under `android/app/src/main/kotlin/dev/ssrinivas/minimal_home/`:

| File | Role |
|---|---|
| `MainActivity.kt` | Activity lifecycle, two-page host + slide animation, clock handler, battery receiver, app reloads, settings sheet, in-window favourites editor, wallpaper, back handling, window insets/system bars |
| `Theme.kt` | `TerminalStyle` presets, `Palette` (paper/light + accent/headerMuted/scaled/label), bundled `Fonts` cache |
| `Prefs.kt` | Flutter-compatible `SharedPreferences` reader/writer; list encoding/decoding |
| `AppsRepository.kt` | Package query, label overrides, sort + label dedupe, favourites seed/cleanup, dialer/camera lookup, persistence |
| `HomePage.kt` | Screen 1 layout: header, favourites card, pad, phone/camera keys |
| `AppsPage.kt` | Screen 2: search box, `ListView` adapter, headers, cursor + scroll sync, pad lift |
| `Views.kt` | Metrics/drawable helpers, icon bitmap cache, `KeycapView`, `HomeCardView`, `BatteryMeterView`, `ScanlineView`, pad builder, rounded card frame |

Platform surface (no MethodChannel): `PackageManager` queries with the
`<queries>` MAIN/LAUNCHER entry, `getLaunchIntentForPackage`, sticky battery
broadcast, `WallpaperManager`, `Settings.ACTION_HOME_SETTINGS`.

Manifest: `SET_WALLPAPER`, `MAIN/LAUNCHER/HOME/DEFAULT`, `<queries>` for launcher
activities (no `QUERY_ALL_PACKAGES`), `android:allowBackup="false"`,
`enableOnBackInvokedCallback="true"`, `launchMode=singleTop`, empty
`taskAffinity`, `windowSoftInputMode=adjustNothing`.

## 7. Data / preferences

Same file/keys as Flutter: `FlutterSharedPreferences`, all keys prefixed
`flutter.`.

| Key | Type | Meaning |
|---|---|---|
| `favorites` | StringList | ordered packages |
| `favorites_seed` | int | `2` once the reference order was seeded |
| `label_overrides` | JSON | `package → label`; seeded with `xyz.chatboxapp.chatbox → CloudAI` |
| `light` | bool | paper palette |
| `terminal_style` | string | `green` / `amber` / `dos` / `solarized` / `ubuntu` |

String lists are written as
`VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu!` + JSON. Read also accepts the
older Java-serialized Base64 form and raw JSON.

`pm clear dev.ssrinivas.minimal_home` resets everything and re-seeds favourites.
The device currently has extra user entries: Messages, Settings, Slack, Chrome.

## 8. Design system

| id | bg / fg | font | prompt | notes |
|---|---|---|---|---|
| `green` | `#0A130C` / `#A8D5B2` | JetBrains Mono | `>` | calm sage, CRT scanlines |
| `amber` | `#15100A` / `#D7B27A` | JetBrains Mono | `»` | calm sand, CRT scanlines |
| `dos` | `#141414` / `#CFCFCF` | JetBrains Mono | `>` | soft grey, mixed case, scanlines |
| `solarized` | `#002B36` / `#93A1A1` | JetBrains Mono | `λ` | blue accent, **default** |
| `ubuntu` | `#2B1220` / `#E6E3DD` | JetBrains Mono | `$` | muted terracotta |
| `paper` | `#F4F2ED` / `#121211` | JetBrains Mono | — | light mode |

Selection on both screens is accent `> app` text; only the search field has a
blinking block caret. `TerminalStyle.byId(null)` and `Palette` fall back to
Solarized, so a fresh install starts on it. The app icon uses `#002B36` with a
`#268BD2` prompt and `#93A1A1` underscore. **Every preset uses JetBrains Mono at
scale 1.0**, so type sizes, row height, spacing and the 10-row card height match
Solarized/Paper. All visible labels, dates and alphabetical headers are lower
case. VT323, IBM Plex Mono and Ubuntu Mono remain bundled but are no longer
active presets.

**The terminal card surface must always be darker than the page.** Green
(`#0A130C`/`#050A06`), amber (`#15100A`/`#0A0805`), DOS (`#141414`/`#0A0A0A`),
Solarized (`#002B36`/`#002028`), Ubuntu (`#2B1220`/`#1A0A14`) and Paper
(`#FBFAF7`/`#F4F2ED`) all preserve this order. Any new preset must too. Green,
amber, DOS and Ubuntu are deliberately muted; Solarized and Paper are the calm
reference palettes and should not be altered casually.

Typography: clock 56 sp bold; date/battery 14 sp; app rows 16 sp at 1.6 line
height on both screens; headers 11 sp; 16 dp side padding on both screens. The
home card fills the area between the header and the bottom keys (14 top / 12
bottom internal padding). Apps card fills above the settings key. Type scales by `style.scale`
(all active presets 1.0); system font scale is clamped to 1.25.

Icons: **Lucide** (ISC) PNG masks rasterised at 96 px and tinted through a
`PorterDuffColorFilter(SRC_IN)`. Size: 26 dp on every key and action key.
Do not hand-draw new glyphs; add an asset from the same set.

Keycaps: 62×60 everywhere except the full-width phone/camera halves (12 dp gap,
60 dp tall). They are
**fill-only** (no outline, no outer shadow) with a subtle 8-bit bevel: 8 dp
rounded corners, 6 dp rounded top face, 2 dp top/left highlight, 2 dp
bottom/right shade. Enter is a **solid accent key with a page-coloured glyph**
in every preset, pulled 12% toward the page so it stays pleasant; the 2 dp rim
keeps it reading as a keycap. The top face drops 1 dp while pressed. Paper uses
a much softer bevel (10% base, 4.5% face, 42% white hairline) because a bright
highlight reads as glossy plastic on cream, and its enter inverts to a solid ink
face with a cream glyph — paper's accent is the ink itself. The recessed terminal panel uses a 10 dp rounded outer edge, an
8 dp rounded face, a 2 dp inset bevel and a 1 dp outline. Page keys sit 12 dp
below `down`, so the four keys share one gap. Enter/page keys fire on release; up/down fire on press and repeat.
Every key consumes touch so the page long-press cannot fire mid-press.

Paper mode uses `Palette.accent` (dark) — never `style.accent` directly.

Fonts (bundled with licences in `android/app/src/main/assets/fonts/`):
JetBrains Mono OFL, VT323 OFL, IBM Plex Mono OFL, Ubuntu Mono UFL. Icons:
`assets/icons/NOTICE.md`.

## 9. Native traps (hard-won)

1. **AGP 9 has built-in Kotlin.** Do not apply `org.jetbrains.kotlin.android`
   (it fails with "no longer required"). There is no `kotlin {}` block.
2. **Flutter prefs are not obvious.** File `FlutterSharedPreferences`, keys
   prefixed `flutter.`, string lists under LIST_PREFIX + `!` + JSON. Read the old
   Java-serialized form too. `favorites_seed` is stored as a long.
3. **Do not replace a view's LayoutParams with WRAP_CONTENT** when adding it.
   `KeycapView` already gets 62×60 from `keycap()`; overriding it to WRAP made the
   settings key measure the full width, which starved the app card to 0 px and
   floated the pad into the centre. Pass explicit dp sizes or add without new LP.
4. **Dialogs are positioned below the hidden status bar.** A full-screen `Dialog`
   left a 34 dp transparent band above the favourites editor even with
   decor-fits off and layout flags. Use an in-window overlay added to the page
   host instead; it starts at the real top edge and keeps the scanline overlay
   above it.
5. **Back must be registered for API 33+.** Overriding `onBackPressed()` alone is
   not enough once predictive back is enabled; a back press finished the
   activity and revealed Settings. Register
   `onBackInvokedDispatcher.registerOnBackInvokedCallback(...)` and keep the
   `onBackPressed()` override as the older-API fallback. Never call `finish()`.
6. **A custom-drawn list must clip to its viewport, not the whole card.** Rows
   drew into the 12 dp bottom padding and showed a sliver of the next favourite.
   Clip to `padTop..(height - bottomPad - border)`.
7. **Do not reveal the selection before layout.** `HomeCardView` was asked to
   scroll to row 0 while `height == 0`, computed a row-height offset and skipped
   the first favourite. Defer the reveal until the card has a height.
8. **A preset change rebuilds the whole view tree.** Re-apply the clock, date and
   last battery reading afterwards, or the new header is blank/0%. Re-reveal the
   apps cursor too, or the list returns to the top with the selection off-screen.
9. **`resetSearch()` must preserve a quiet page.** Only clear the field when a
   query is active. Calling `applyQuery("")` unconditionally reset the apps
   cursor to the top on every page switch.
10. **Keyboard needs `decorFitsSystemWindows=false` + `adjustNothing`.** Then
    listen to `WindowInsets.Type.ime()` and lift the pad by
    `ime - 138 dp` (cap 220 dp). Root padding also carries the nav-bar inset.
11. **`AbsListView` scroll-state constants live on `OnScrollListener`.** Use
    `AbsListView.OnScrollListener.SCROLL_STATE_*`.
12. **`clipToPadding=false` on the apps ListView** is deliberate — content
    scrolls under the card padding like the Flutter viewport.
13. **`BatteryManager.isCharging()` lies on this One UI build.** Read the sticky
    `ACTION_BATTERY_CHANGED` broadcast and `EXTRA_STATUS`.
14. **`android:allowBackup` is deliberately false.** With it on, Auto Backup
    restored stale prefs on reinstall, reverting preset/favourites.
15. **The app-list cursor must survive touch scrolling.** Snap to the visible row
    nearest the card centre during/after a drag; suppress that sync for ~800 ms
    after a pad move and ~300 ms after filtering.
16. **No app icons anywhere.** The repository returns labels only; duplicate
    labels collapse to one, tie-break by package.
17. **The wallpaper bitmap is ~10 MB.** Build it off the main thread and recycle
    it in `finally` right after `WallpaperManager` copies it.
18. **Keep pages `INVISIBLE`, not `GONE`.** Both are already laid out; returning
    home must not trigger a fresh measure/layout path.
19. **The home clock handler is gated by `pageIndex == 0`.** Don't tick an
    offstage header; update it immediately when returning home.
20. **Debug, release and F-Droid builds have different signatures.** Local
    testers use the debug APK; `assembleRelease` is unsigned for F-Droid, which
    signs with its own key. Installing an F-Droid build over the debug sideload
    requires an uninstall. `scripts/emulator.sh` uninstalls before installing.
21. **Do not use `View.setOnLongClickListener` for the home screen.** A slow
    swipe can sit inside the platform's long-press timeout before its first move,
    so the settings sheet opened from swipes. `HomePage.onTouchEvent` tracks the
    down point and only opens settings on release if the whole touch stayed
    inside touch slop (`longPressMs = 600`, `scaledTouchSlop`). The emulator
    smoke test asserts a 700 ms diagonal swipe does nothing and a stationary
    800 ms hold opens settings.
22. **Measure coordinates; don't eyeball.** Screenshots are 1080×2340; visual
    estimates were repeatedly ~100 px off. Use `uiautomator dump` for bounds.
    `adb shell input tap` pacing: use 0.7–1 s between scripted taps.
23. **`ACTION_DELETE` needs `REQUEST_DELETE_PACKAGES`.** Without it the system
    installer logs `does not have android.permission.REQUEST_DELETE_PACKAGES` and
    closes without a prompt. It is a normal permission; no runtime request.
24. **Page swipes live on the host.** `SwipeHost` only intercepts once a drag
    is clearly horizontal, so vertical `ListView` scrolling, key taps and the
    stationary hold-to-settings still reach the page. Swipes are suppressed
    while the app menu, favourites editor or reorder mode is up.
25. **The emulator uses gesture navigation; the phone uses 3-button.** The nav
    inset changes, so absolute tap coordinates drift by ~24 dp. Use
    `scripts/ui.py`, which parses the current `uiautomator` bounds, instead of
    fixed points for emulator tests.

## 10. Verifying without eyes on the screen

```bash
D=<phone-ip>:<port>
adb -s $D shell dumpsys window | grep -m1 mCurrentFocus
adb -s $D exec-out screencap -p > /tmp/x.png
adb -s $D shell uiautomator dump /sdcard/ui.xml
adb -s $D shell cat /sdcard/ui.xml
adb -s $D shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s $D shell dumpsys meminfo dev.ssrinivas.minimal_home | sed -n '1,45p'
adb -s $D shell am start -W -n dev.ssrinivas.minimal_home/.MainActivity
```

The quickest functional gate is `scripts/emulator.sh smoke`; it writes home,
apps, search, settings and editor screenshots to `/tmp/opencode/emulator/`.

`am start -W` after a force-stop reports cold start; warm start is the same
command with the process alive. Foreground PSS settles after a few seconds; a
reading taken mid-launch can include transient allocations and is not meaningful.
Do not benchmark on the emulator; use the S24.

## 11. Resource rules (keep it lean)

- Framework views only; no AndroidX runtime dependency, no Compose, no Flutter.
- Keep both pages alive (`INVISIBLE`); don't re-inflate on a return.
- Clock timer is aligned to the minute boundary and gated to screen 1. Battery is
  event-driven (one sticky receiver while resumed), not a 5 s poll.
- App list reload is throttled to 15 s and runs on a single background executor;
  concurrent loads are rejected. Only visible rows exist in the ListView.
- Home favourites are drawn on one canvas; a cursor move repaints only that card.
- Icons are loaded once into a small bitmap cache and tinted while drawing.
- Scanlines are one overlay view, only for CRT presets.
- Don't add per-frame allocations to `onDraw`; cache paints/rects/paths.
- The wallpaper bitmap is recycled immediately after use.
- Release build measured ~81 MB PSS / ~2.6 MB APK. Re-measure before accepting a
  regression.

## 12. Open source + F-Droid

- `LICENSE` is MIT. Third-party assets are listed in `THIRD_PARTY_NOTICES.md`;
  their full texts are in `android/app/src/main/assets/`.
- F-Droid builds from a public Git tag, uses `subdir: android`, runs the Gradle
  release build and signs the **unsigned** APK itself. Do not add a signing
  config.
- `fastlane/metadata/android/en-US/` holds the title, descriptions, changelog,
  icon and phone screenshots that F-Droid reads.
- The canonical recipe lives in the separate `fdroiddata` repository; the copy
  in `fdroid/metadata/` is the proposed recipe. Submission steps are in
  `fdroid/README.md`.
- Bump `versionCode`/`versionName`, add a changelog, tag `v<versionName>`, and
  update `Builds` in the metadata for each release.

## 13. Known rough edges / plausible next steps

- No rename UI: `label_overrides` is seeded but not editable in-app.
- Favourites editor is a tappable list (settings context), as designed.
- Search matches app labels only (no contacts/settings providers).
- The lock wallpaper is static; re-apply after changing preset.
- The app list can lag newly installed apps by up to the 15 s reload window.
- No unit/instrumentation suite; the emulator smoke test, lint and device
  screenshots are the gate.
- Icons are PNG masks; re-render from Lucide SVGs at 96 px if you need new sizes.

## 14. Full revert

```bash
adb shell cmd package set-home-activity com.qqlabs.minimalistlauncher/.ui.MainActivity
adb shell pm uninstall dev.ssrinivas.minimal_home   # also drops prefs + wallpapers
```

The system wallpaper stays as generated; set another from Settings if needed.
