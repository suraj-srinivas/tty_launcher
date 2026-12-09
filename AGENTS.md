# AGENTS.md — srj terminal phone

Handoff notes for any agent (or human) picking this up. Written from the state of
the machine and the S24 as of 2026-12-08. If something here disagrees with the
device or the code, trust the device/code and update this file.

---

## 1. What this is

A custom Android home screen for a Galaxy S24, written in Flutter with a thin
Kotlin bridge. It is a text-only terminal UI: clock, date, battery meter, a
selectable list of favourite apps, and an alphabetical app list. No icons, no
wallpaper on the home screen, no widgets.

- Package: `dev.ssrinivas.minimal_home` (kept from the first build; the label is
  **srj terminal phone**)
- Local project: `~/Work/minimal_home`
- Repo: `github.com/suraj-srinivas/srj-terminal-phone` (private)
- **Currently installed and set as the default home app**: branch
  `variation-dpad` (commit `eaffa43` or later)

## 2. Branches / versions

| Branch | Tag | What it is |
|---|---|---|
| `main` | — | Same commit as `standard` |
| `standard` | `v1.0-standard` | The original "minimalist phone" rebuild: slate `#264653`, 12 h clock, 8 favourites, 48 dp rows, icon row. Baseline for all variations |
| `variation-black` | — | `standard` with a true black background and neutral greys |
| `variation-terminal` | — | Terminal styling: five presets, bundled mono fonts, pad-less tapping, swipe-up search, lock wallpaper |
| `variation-dpad` | — | **Current.** Everything in `variation-terminal`, but navigation is pad-only: no list taps, no page swipes, asymmetric left/right arrows |

`main`/`standard` are deliberately frozen; variations branch from each other
(e.g. `variation-dpad` was cut from `variation-terminal`, which was cut from
`variation-black`). When a variation wins, merge to `main` and tag it.

## 3. Device + environment

| | |
|---|---|
| Model | SM-S921U1 (Galaxy S24, US unlocked) |
| OS | Android 17 / API 37, One UI |
| ABI | `arm64-v8a` |
| Panel | 1080×2340 @ 480 dpi → **360×780 dp canvas**, dpr 3.0 |
| ADB | wireless, `192.168.1.126:38343` (`adb connect 192.168.1.126:38343`) |
| Flutter | `~/development/flutter` (3.50.2, Dart 3.14.2) |
| Android SDK / JDK | `~/Android/Sdk`, `~/.local/opt/jdk17` |

Wireless debugging pairing expires: the pairing port is random each time it is
opened. If the connection drops, re-pair with a fresh code and find the ports
via `adb mdns services` (`_adb-tls-pairing._tcp` then `_adb-tls-connect._tcp`).
`adb connect` to a stale port hangs/fails.

The device has **no secure lock** configured, so `KEYCODE_WAKEUP` usually returns
straight to the launcher; a real keyguard screenshot needs `KEYCODE_POWER` →
wait → `KEYCODE_WAKEUP`.

## 4. Build, deploy, default home

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home
flutter analyze
flutter test                       # fast; includes the offscreen preview test
flutter build apk --release --target-platform android-arm64   # ~16-20 s
adb -s 192.168.1.126:38343 install -r build/app/outputs/flutter-apk/app-release.apk
adb -s 192.168.1.126:38343 shell am force-stop dev.ssrinivas.minimal_home
adb -s 192.168.1.126:38343 shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

Set as home app:

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Revert to the previous launcher (minimalist phone, still installed):
Settings → Apps → Choose default apps → Home app → *minimalist phone*
(`com.qqlabs.minimalistlauncher`).

**Reinstalling keeps app data and the default-home assignment.** Do not change
the application id casually — it looks like a new app and resets both.

## 5. What the current build does (`variation-dpad`)

### Screen 1 — favourites
- Centred header: 24 h clock with seconds, date (`Tue 08 Dec 2026`), and a
  label-free battery bar (cells only). A drawn lightning bolt appears while
  charging; it is painted, because none of the bundled fonts have U+26A1.
- 8 favourites (seeded; user-editable): Calendar, WhatsApp, Maps, Gmail,
  Spotify, Gemini, Claude, CloudAI. Rows are **not tappable**.
- Right-hand pad: `up` / `enter` / `down`, then a single `right` arrow.
  `up`/`down` **auto-repeat while held** (first repeat after 350 ms, then every
  110 ms); release stops it. Selection is inverse video; the preset prompt glyph
  appears only on the selected row (space reserved so text doesn't shift).
- Bottom: bordered `phone` and `camera` buttons (118×52 dp).
- Long-press anywhere opens settings. Swipe gestures do nothing.

### Screen 2 — apps
- Boxed inline search field (52 dp, preset prompt inside, live filter, `x`
  clears, border brightens on focus). Keyboard overlays; the page does not
  resize (`resizeToAvoidBottomInset: false`).
- Alphabetical list with `[A]` section headers. Rows are **not tappable**;
  the same pad moves an inverse-video cursor and `enter` launches. The list
  auto-scrolls to keep the cursor visible.
- Pad has `up` / `enter` / `down` (up/down auto-repeat while held), then a
  single `left` arrow.
- **Touch scrolling is allowed**, but the cursor follows it: while you drag (and
  when the scroll ends) the selection snaps to the row nearest the vertical
  centre of the viewport, so it can never scroll off-screen. Pad-triggered
  `ensureVisible` sets `_suspendSync` so it does not fight this.
- Bottom-right `cfg` button (88×52 dp) opens settings.
- Page state (query, cursor, scroll) survives switching screens
  (`AutomaticKeepAliveClientMixin`).

### Shared
- PageView swipes are disabled (`NeverScrollableScrollPhysics`); only the
  left/right arrow buttons switch pages.
- Status bar is hidden (`SystemUiMode.manual`, overlays `[bottom]`); navbar kept.
- The lock screen cannot be restyled by a launcher. Settings → *lock screen
  wallpaper* renders the preset background (+ scanlines on phosphor presets)
  and applies it to `FLAG_SYSTEM`/`FLAG_LOCK`. One UI keeps its own clock.
- Themes/presets (persisted): see §8.

## 6. Code map

Everything UI is `lib/main.dart` (~1.95k lines, one file):

| Symbol | Role |
|---|---|
| `TerminalStyle` | A preset: id/label, bg/fg/muted/line/surface/accent, font family, prompt glyph, type `scale`, row `gap`, `crt` scanlines flag. `TerminalStyle.all` drives the picker; `byId` aliases legacy `vt220` → `dos` |
| `Palette` | Light "paper" colours or the active `TerminalStyle`; `scaled()` applies the style's type scale |
| `MinimalApp` / `_MinimalAppState` | `MaterialApp`; loads `light` + `terminal_style`, applies theme font, wraps the app in `_Scanlines` for CRT presets |
| `Launcher` / `_LauncherState` | Owns app list, favourites, page index, home cursor, settings/preset callbacks. No per-second state |
| `_TerminalHeader` | **Stateful and self-contained**: 1 s clock + 5 s battery poll, stops both on pause and restarts on resume |
| `_HomePage` | Header + favourites + pad + phone/camera |
| `_TerminalHeader` | Clock / date / battery meter (drawn cells, not glyphs) |
| `_FavoriteRow` | Inverse-video row; prompt only when selected |
| `_NavPad` / `_PadButton` / `_ChevronPainter` | 74×56 keycaps; arrows are painted triangles (fonts lack reliable arrow glyphs) |
| `_KeySurface` | Shared keycap shell: double-line TUI frame on a 6% foreground wash, inverting to solid on press |
| `_TerminalAction` | Action keycap (phone/camera/cfg) using `_KeySurface` |
| `_AppsPage` / `_AppsPageState` | Inline search + selectable app list + pad + cfg |
| ~~`SearchSheet`~~ | Removed. If the dialer/camera package is missing the phone/camera keys now open the apps page |
| `SettingsSheet`, `_Choice`, `_SheetRow` | Style picker (green/amber/dos/solarized/ubuntu/paper), lock wallpaper, favourites editor, home-app shortcut |
| `FavoritesEditor` | Toggle favourites; still a normal tappable list |

Kotlin: `android/app/src/main/kotlin/dev/ssrinivas/minimal_home/MainActivity.kt`
— MethodChannel `dev.ssrinivas/minimal`:

| Method | Args | Returns |
|---|---|---|
| `getApps` | – | `[{package, label}]`, sorted, self excluded |
| `launch` | `package` | bool |
| `batteryStatus` | – | `{level: 0–100, charging: bool}` |
| `openHomeSettings` | – | bool |
| `setTerminalWallpaper` | `bg` (int), `scanlines` (bool) | bool; renders a 1080×2340 bitmap and sets system+lock wallpaper |

Manifest: `SET_WALLPAPER`, `MAIN/LAUNCHER/HOME/DEFAULT` intent filter, `<queries>`
for launcher activities (no `QUERY_ALL_PACKAGES`).

## 7. Data / preferences

`SharedPreferences` (app-private):

| Key | Type | Meaning |
|---|---|---|
| `favorites` | StringList | ordered packages |
| `favorites_seed` | int | `2` once the reference order was seeded |
| `label_overrides` | JSON | `package → label`; seeded with `xyz.chatboxapp.chatbox → CloudAI` |
| `light` | bool | paper palette |
| `terminal_style` | string | `green` / `amber` / `dos` / `solarized` / `ubuntu` |

`pm clear dev.ssrinivas.minimal_home` resets everything and re-seeds favourites.

Seeded favourites: `com.google.android.calendar`, `com.whatsapp`,
`com.google.android.apps.maps`, `com.google.android.gm`, `com.spotify.music`,
`com.google.android.apps.bard`, `com.anthropic.claude`,
`xyz.chatboxapp.chatbox` (displayed as CloudAI). The device may currently have
extra entries (e.g. Messages) from the user editing them — that is data, not code.

## 8. Design system

Presets (each has its own font / prompt / accent):

| id | bg / fg | font | prompt | notes |
|---|---|---|---|---|
| `green` | `#000` / `#33FF33` | JetBrains Mono | `>` | CRT scanlines |
| `amber` | `#000` / `#FFB000` | IBM Plex Mono | `»` | CRT scanlines |
| `dos` | `#080808` / `#E8E8E8` | VT323 | `>` | scale 1.15, row gap 9, uppercase listing, scanlines |
| `solarized` | `#002B36` / `#93A1A1` | JetBrains Mono | `λ` | blue accent `#268BD2` |
| `ubuntu` | `#300A24` / `#EEEEEC` | Ubuntu Mono | `$` | orange accent `#E95420` |
| `paper` | `#F4F2ED` / `#121211` | JetBrains Mono | — | light mode |

Other rules: 20 dp side padding; favourite gap 14 dp (10 for `dos`); selection is
always inverse video; headers and labels are lowercase mono; the prompt glyph
belongs to the preset, not the screen.

Buttons (pad and actions) use `_KeySurface`: a 1 dp outer frame in `muted`, a 1 dp
inner frame in `line`, and a 6% foreground wash (`surface` is too close to the
background). Arrows are drawn in the preset accent; labels use `fg`. Pressing
inverts the whole key to solid `fg` with `bg` content. Hold-to-repeat and the
pressed visual both use raw pointer events, and every key claims `onLongPress`
so the page's long-press-to-settings cannot fire while pressing a key.

Fonts are bundled under `assets/fonts/` with JetBrains Mono's OFL, VT323's OFL,
IBM Plex Mono's OFL and Ubuntu Mono's UFL. Do not add a preset without its
licence file.

## 9. Hard-won gotchas

1. **`Scrollable.ensureVisible` walks every scrollable ancestor**, including the
   horizontal `PageView`, and applies its `alignment` to all of them. Using it
   with `alignment: 0.4` made the whole screen twitch sideways on every up/down
   and snap back. Fix: `Scrollable.maybeOf(context)?.position.ensureVisible(...)`
   so only the list scrolls.
2. **Flutter sends Dart ints to Kotlin as `Long`.** `call.argument<Int>("bg")`
   throws `ClassCastException: Long cannot be cast to Integer`. Read
   `(call.argument<Any>(key) as? Number)?.toInt()`.
3. **`PageView` disposes off-screen pages.** Without
   `AutomaticKeepAliveClientMixin`, the apps page loses its search query and
   cursor each time you leave it.
4. **Taps on Flutter `GestureDetector`s work fine** — when a "button doesn't
   respond", check your coordinates first. Screenshots are 1080×2340 but visual
   estimates of button positions were repeatedly ~100 px off. Measure borders
   programmatically (see §10) before tapping.
5. **`adb shell input tap` pacing**: taps closer than ~0.8 s apart get dropped or
   coalesced by the input stack (18 taps at 0.5 s moved the cursor only ~10
   steps). Use 0.8–1 s when scripting sequences.
6. **Pad positions differ per screen**: the apps page pad sits higher because the
   search field is shorter than the clock header. Re-measure after layout
   changes.
7. **`resizeToAvoidBottomInset: false`** on the launcher `Scaffold` is
   deliberate: the keyboard must overlay, not reflow, the list.
8. **A launcher cannot replace One UI's keyguard.** Only the wallpaper is
   reachable; the clock/notifications stay Samsung's.
9. **No app icons anywhere.** The bridge only returns labels; duplicate labels
   (Google + Samsung Messages) are collapsed by label, tie-break by package.
10. **`android/gradle/wrapper/gradle-wrapper.jar`, `gradlew`, `gradlew.bat` are
    force-added** (Flutter's `android/.gitignore` excludes them) so fresh clones
    can build. `local.properties`, `build/`, `.dart_tool/` stay ignored.
11. Home button/gesture works because the app is the default HOME activity; if
    the default is reset, Home goes to the previous launcher. The minimalist
    phone app shows its own "set as default" screen when it loses the role —
    that is not our bug.
12. Be careful when scripting taps on a real phone: an app *does* launch if you
    hit a pad `enter` by accident (we once opened a banking app during testing).
    Also, the wireless-charging full-screen animation can appear on wake; force
    the launcher to the front and screenshot before tapping coordinates.
13. **`BatteryManager.isCharging()` lies on this One UI build** (returns false
    while `dumpsys battery` reports charging). Read the sticky
    `ACTION_BATTERY_CHANGED` broadcast's `EXTRA_STATUS` instead. Battery is
    polled every 5 s, so simulated state changes take up to 5 s to show.
14. **`android:allowBackup` is deliberately false.** With it on, Android Auto
    Backup restored stale SharedPreferences on every reinstall, reverting the
    selected preset and favourites. Do not re-enable it.
15. **Always `adb shell dumpsys battery reset` after faking battery state.**
    `dumpsys battery set ac/status/unplug` persists; we once left the phone
    reporting "discharging" on a real wireless charger. `reset` restores the real
    fuel gauge immediately (verify `Wireless powered: true` / `status: 2`).

## 10. Verifying without eyes on the screen

```bash
D=192.168.1.126:38343
adb -s $D shell dumpsys window | grep -m1 mCurrentFocus
adb -s $D shell screencap -p /sdcard/x.png && adb -s $D pull /sdcard/x.png /tmp/x.png
adb -s $D shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s $D shell dumpsys wallpaper | grep -A4 mLastLockWallpaper
```

Measure pad/button boxes in a screenshot (border colour `#4A2540` on the ubuntu
palette is subtle, so use a low threshold):

```python
# prints horizontal border lines in the right-hand pad column
import subprocess
out = subprocess.run(['magick','x.png','-colorspace','gray','-depth','8',
                      '-compress','none','pgm:-'], capture_output=True, text=True).stdout.split()
w, h = int(out[1]), int(out[2]); px = list(map(int, out[4:]))
for y in range(400, 2200):
    run = best = 0
    for x in range(600, 1080):
        if px[y*w + x] > 28: run += 1; best = max(best, run)
        else: run = 0
    if best > 150: print(y)
```

`flutter test` also contains `test/preview_test.dart`, which renders the UI
offscreen at 360×780 and writes PNGs to `/tmp/opencode/previews/`. It needs
`tester.runAsync` for font loading and `toImage`, and currently hardcodes the
host font paths under `/home/ssrinivas/development/flutter/...` — fix that if the
machine changes.

## 11. Resource rules (keep it lean)

The launcher is always-on home; these rules exist to keep it cheap:

- The clock ticker lives **inside `_TerminalHeader`**, not `Launcher`. Only the
  header rebuilds each second; the app list and page tree do not. Do not move
  `_now`/battery back into the Launcher state.
- The header stops its timer on `inactive`/`paused` and restarts on `resumed`
  (it is a `WidgetsBindingObserver`). It also refreshes the battery on resume.
- Battery is polled every 5 s, not per tick, and `setState` only when the level
  or charging flag actually changed.
- `getApps` is throttled: `_reload()` skips if the last successful load was under
  15 s ago. Startup and a long-background resume still refresh. The list is only
  `setState`-ed if packages/labels actually changed.
- `SharedPreferences` writes happen only when favourites/seed/label overrides
  actually changed (`_sameStrings`/`_sameApps`); label overrides are parsed once
  into `_labelOverrides`.
- Apps-page scroll sync is throttled to ~16 Hz; programmatic `ensureVisible` sets
  `_suspendSync` and `_suppressSyncUntil`, so it cannot fight the pad or the
  horizontal `PageView`.
- Filtering jumps the list to the top (`_scroll.jumpTo(0)`), otherwise the cursor
  can be left off-screen after a search.
- The status bar is re-hidden on every resume (some OEM system UI re-shows it).
- No per-frame allocations in painters; scanlines are a single `CustomPaint` over
  the tree and only exist for CRT presets.

## 12. Known rough edges / plausible next steps

- No rename UI: `label_overrides` is seeded but not editable.
- The favourites editor is still a tappable list (settings context), unlike the
  two home screens.
- Search matches app labels only (no contacts/settings providers).
- The legacy `SearchSheet` is dead code except as a dialer/camera fallback;
  deleting it would simplify `_openSearch`.
- The lock wallpaper is static and ignores the preset change until re-applied
  from settings.
- No tests for layout/gestures; `flutter analyze` + `flutter test` + device
  screenshots are the current gate.
- `variation-black` predates the pad and presets; decide whether to rebase or
  retire it.

## 13. Full revert

```bash
adb shell cmd package set-home-activity com.qqlabs.minimalistlauncher/.ui.MainActivity
adb shell pm uninstall dev.ssrinivas.minimal_home   # also drops prefs + wallpapers
```

The system wallpaper stays as generated; set another one from Settings if needed.
