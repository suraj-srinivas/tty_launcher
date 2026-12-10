# AGENTS.md — srj terminal phone

Handoff notes for any agent (or human) picking this up. Written from the state of
the machine and the S24 as of 2026-12-08. If something here disagrees with the
device or the code, trust the device/code and update this file.

**Quick path:** build/deploy in §4 · current UX in §5 · code map in §6 · design
constants in §8 · read §9 before scripting anything on the device · resource rules
in §11 are load-bearing for an always-on launcher.

---

## 0. Docs are part of "done"

`flutter test` runs `test/docs_test.dart`. It fails if a preset id, platform
channel method, bundled font family or icon asset is missing from this file or
`README.md`. CI (`.github/workflows/ci.yml`) runs analyze + tests on every push.

When you change something, update docs in the same commit:

| Change | Update |
|---|---|
| preset / palette / font / prompt | §8 table + README **Presets** |
| platform channel method or args | §6 table + README layout note |
| typography, spacing, keycaps | §8 + README **How it works** |
| build, device, ADB, install | §3 / §4 |
| a new trap or bug fix | §9 |
| timers, polling, reloads | §11 |
| screens/gestures/behaviour | §5 + README **How it works** |

## 1. What this is

A custom Android home screen for a Galaxy S24, written in Flutter with a thin
Kotlin bridge. It is a terminal-style UI: clock, date, battery bar, a pad-driven
list of favourite apps, and a searchable alphabetical app list. No app icons, no
wallpaper behind the UI, no widgets. Small Lucide pictograms are used only on the
control keys.

- Package: `dev.ssrinivas.minimal_home` (kept from the first build; the label is
  **srj terminal phone**)
- Local project: `~/Work/minimal_home`
- Repo: `github.com/suraj-srinivas/srj-terminal-phone` (private, **`main` only**)
- **Installed and set as the default home app**: HEAD of `main`

## 2. Versions / history

- **`main`** — the only shipping line: terminal UI, six presets, pad navigation,
  inline search, generated lock wallpaper.
- **tag `v1.0-standard`** — the first build (slate "minimalist phone" home with a
  clock ring and touch/swipe navigation), kept for history only.
- The `standard`, `variation-black`, `variation-terminal` and `variation-dpad`
  branches were retired after this build shipped. Fork for experiments; one
  shipping branch keeps things sane.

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
opened. If the connection drops, re-pair with a fresh code and find the ports via
`adb mdns services` (`_adb-tls-pairing._tcp` then `_adb-tls-connect._tcp`). A
stale pairing port fails immediately.

The device now has a **secure lock credential** (noted 2026-12-09). ADB input
cannot get past it: unlock the phone by hand before bringing the launcher to the
front for screenshots or memory measurements. `KEYCODE_WAKEUP` only lights the
lock screen.

## 4. Build, deploy, default home

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home
flutter pub get
flutter analyze
flutter test                        # fast; includes the offscreen preview test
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
**Settings → Apps → Choose default apps → Home app → minimalist phone**
(`com.qqlabs.minimalistlauncher`).

**Reinstalling keeps app data and the default-home assignment.** Do not change
the application id casually — it looks like a new app and resets both.

## 5. What the current build does (`main`)

### Screen 1 — favourites

- Centred header: 24 h clock, **hh:mm** (56 sp, bold), short date (`Wed 09 Dec
  2026`, 14 sp), and the battery bar plus percentage (14 sp). While charging, a
  painted lightning bolt appears in the preset accent. Polled every 5 s.
- Favourites live in a **boxed terminal card**: `surface` fill, 1 dp `line`
  border, 10 dp radius, 18 dp horizontal padding. There is no prompt line; the
  card is just the app list. Its height is **exactly the four-key pad height**
  (284 dp), so at default type it shows 10 rows. Extra favourites are below the
  fold and the pad auto-reveals the selected row as the cursor moves; **touch
  scrolling is disabled inside the card**. Rows are 16 sp at 1.6 line height;
  the Ubuntu preset lowercases app labels. The selected row is `> app` in accent
  bold, idle rows have a leading space. Rows are **not tappable**.
- The card + pad group is **vertically centred between the battery header and the
  phone/camera row**, so the gap above the card equals the gap below it. The pad
  itself is centred against the card. Home pad: 62×60 keycaps, 12 dp gaps, Lucide
  26 px icons; `enter` has an accent border. The page `right` key is boxed and
  **20 dp below `down`**. `up`/`down` fire on press and auto-repeat (350 ms, then
  110 ms); `enter`/page keys fire on release. Haptics: selection click per
  initial step, light impact for enter/actions.
- Bottom: icon keycaps **phone** and **camera** (150×60 dp). Missing
  dialer/camera falls back to opening the apps page.
- Long-press anywhere opens settings. Swipe gestures do nothing.

### Screen 2 — apps

- Boxed inline search (52 dp, 10 dp radius matching the card, preset prompt
  inside, 15 sp, live filter, border brightens on focus). The whole box is a tap target — prompt and padding
  included — not just the editable TextField. The `x` clear control has a
  44×44 dp target (20 sp glyph). The keyboard overlays; the page does not resize
  (`resizeToAvoidBottomInset: false`). Tapping outside the search box (list, pad)
  dismisses the keyboard. Filtering jumps the list to the top and suppresses
  scroll-sync for 300 ms so the cursor cannot be left off-screen.
- Leaving screen 2 clears an active search and drops the keyboard, so coming
  back always starts from the full alphabetical list.
- Alphabetical app list inside the **same boxed terminal card** as screen 1
  (`surface`, 1 dp `line`, 10 dp radius), filling the space from the search box
  to the 8 dp bottom inset. The page uses 16 dp side padding (same as home), so
  the card fills the previous left margin. The settings key lives outside the
  card, below the left arrow, and is bottom-aligned with the card. `[A]` headers stay 11 sp; rows are 16 sp at 1.6
  line height; the
  selected row is `> app` in accent bold, idle rows have a leading space. The
  search TextField is the only place with a blinking cursor (an accent block
  caret). Rows are **not tappable**; the pad moves the cursor and
  `enter` launches. `up`/`down` auto-repeat as above. Touch scrolling is still
  allowed here and the cursor follows it.
- Pad has `up`, `enter`, `down`, then a single boxed `left` arrow (74×56,
  24 px icons, same keycap style as the home `right` key, 20 dp below `down`).
  Below the left arrow is the settings key, same 74×56 size. While the keyboard
  is up the whole right column lifts by the inset beyond a 138 dp clearance
  (≈162 dp for the S24's ~300 dp keyboard), so `up`, `enter` and `down` stay
  fully visible and tappable. The lift drops back to zero when the keyboard
  hides.
- Touch scrolling is allowed but the cursor follows it: during a drag and at
  scroll end the selection snaps to the row nearest the viewport centre, so it can
  never scroll away. Pad-driven `ensureVisible` suspends that sync.
- Settings icon keycap (74×56 dp) below the left arrow, same size as the pad
  keys, opens the settings sheet.
- Cursor and scroll survive switching screens (`AutomaticKeepAliveClientMixin`);
  an active search is intentionally reset on leave.

### Shared

- PageView swipes are disabled (`NeverScrollableScrollPhysics`); only the
  left/right arrows switch pages.
- **Both pages are kept alive.** The home page's card/pad/header stay mounted
  behind the apps screen, so returning home (including resuming from another
  app) does not rebuild them and the keys do not pop in late. The header timer
  is stopped while page 2 is current via its `active` flag.
- Status bar is hidden (`SystemUiMode.manual`, overlays `[bottom]`) and re-hidden
  on resume; the navigation bar stays.
- The lock screen cannot be restyled by a launcher. Settings → *lock screen
  wallpaper* renders the preset background (+ scanlines on phosphor presets, no
  text) and applies it to `FLAG_SYSTEM`/`FLAG_LOCK`. One UI keeps its own clock.
- Presets: see §8.

## 6. Code map

All UI is `lib/main.dart` (~1.95k lines, one file):

| Symbol | Role |
|---|---|
| `TerminalStyle` | A preset: id/label, bg/fg/muted/line/surface/accent, font family, prompt glyph, type `scale`, `crt`, `uppercase`/`lowercase`. `TerminalStyle.all` drives the picker; `byId` aliases legacy `vt220` → `dos` |
| `Palette` | Paper (light) colours or the active preset; resolves `accent`/`headerMuted`, applies `scaled()` and `label()` |
| `MinimalApp` / `_MinimalAppState` | `MaterialApp`; loads `light` + `terminal_style`, applies the preset font, wraps the tree in `_Scanlines` for CRT presets |
| `Launcher` / `_LauncherState` | App list, favourites (cached rows + package→entry map), page index, home cursor (`ValueNotifier`), settings callbacks. **No per-second state** |
| `_TerminalHeader` | Stateful, lifecycle-aware: owns the 1 s clock and 5 s battery poll; stops on pause, restarts on resume. Sits behind a `RepaintBoundary` |
| `_HomePage` / `_HomePageState` | Header + boxed `_FavoriteCard` + `_NavPad` + phone/camera keycaps; kept alive across pages; the cursor `ValueNotifier` rebuilds only the card rows |
| `_FavoriteCard` / `_FavoriteRow` | Terminal panel of app rows; height matches the four-key pad (~10 rows at default type); pad-scroll only, touch disabled; selected row is accent `> app` |
| `_NavPad` / `_PadButton` | Control column (up/enter/down + optional left/right); repeat and release-to-act logic; geometry configurable (62×60 home, 74×56 apps) |
| `_KeySurface` | Shared keycap shell: single 1 px frame, 8 dp radius, 6% foreground wash; pressed = 14% wash; optional accent border for enter |
| `_TerminalAction` | Icon keycap (phone/camera/settings) using `_KeySurface`; 24 px Lucide asset tinted to the accent; optional height (60 dp home, 52 dp apps) |
| `_ActionGlyph` / `_padAssets` | Enum→asset mapping for the eight PNG masks |
| `_AppsPage` / `_AppsPageState` | Inline search (block caret) + carded app list + pad + settings icon; cached filter, scroll-sync, key map; accent `>` selection |
| `SettingsSheet`, `_Choice`, `_SheetRow` | Fixed 3×2 style grid, lock wallpaper, favourites editor, home-app shortcut |
| `FavoritesEditor` | Toggle favourites; a normal tappable list (settings context) |

Kotlin: `android/app/src/main/kotlin/dev/ssrinivas/minimal_home/MainActivity.kt`
— MethodChannel `dev.ssrinivas/minimal`:

| Method | Args | Returns |
|---|---|---|
| `getApps` | – | `[{package, label}]`, self excluded; Dart sorts/dedupes labels |
| `launch` | `package` | bool |
| `batteryStatus` | – | `{level: 0–100, charging: bool}` |
| `openHomeSettings` | – | bool |
| `setTerminalWallpaper` | `bg` (int), `scanlines` (bool) | bool; renders 1080×2340 and sets system+lock wallpaper |

Manifest: `SET_WALLPAPER`, `MAIN/LAUNCHER/HOME/DEFAULT`, `<queries>` for launcher
activities (no `QUERY_ALL_PACKAGES`), `android:allowBackup="false"` (see gotchas).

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
`xyz.chatboxapp.chatbox` (displayed as CloudAI). The device currently has extra
entries (Messages, Settings) from the user editing them — data, not code.

## 8. Design system

| id | bg / fg | font | prompt | notes |
|---|---|---|---|---|
| `green` | `#000` / `#33FF33` | JetBrains Mono | `>` | CRT scanlines |
| `amber` | `#000` / `#FFB000` | IBM Plex Mono | `»` | CRT scanlines |
| `dos` | `#080808` / `#E8E8E8` | VT323 | `>` | 1.05 scale, uppercase, scanlines |
| `solarized` | `#002B36` / `#93A1A1` | JetBrains Mono | `λ` | blue accent |
| `ubuntu` | `#300A24` / `#EEEEEC` | Ubuntu Mono | `$` | orange accent, lowercase listing |
| `paper` | `#F4F2ED` / `#121211` | JetBrains Mono | — | light mode |

Selection on both screens is accent `> app` text; only the search field has a
blinking block caret.

Typography: clock 56 sp bold; date/battery 14 sp; app rows 16 sp at 1.6 line
height on both screens; headers 11 sp; 16 dp home side padding, 30 dp on the
apps page. The home card is 284 dp tall (the four-key pad), with 14 dp top /
12 dp bottom padding; at default type that is 10 rows. The apps list card fills
the space above the settings key.

Icons: **Lucide** (ISC) PNG masks in `assets/icons/`, rasterised at 96 px and
tinted with `ColorFilter.mode(..., BlendMode.srcIn)`; see
`assets/icons/NOTICE.md`. Sizes: 26 px on home keys, 24 px on apps keys. Do not
hand-draw new glyphs; add an asset from the same set so the 2 px line weight
stays consistent.

Keycaps: 62×60 on home, 74×56 on apps, 150×60 for phone/camera, 74×56 for the
apps settings key (below the left arrow, same size as the pad keys). Shell =
1 px frame in `muted` (or `accent` for enter), 8 dp
radius, 6% foreground wash; pressed = 14% wash. The home page key is boxed and
20 dp below `down`; the apps back key is boxed and 20 dp below `down` (with a
48 dp bottom spacer). Enter
and page keys fire on release; up/down fire on press and repeat. Every key
claims `onLongPress` so the page's long-press-to-settings cannot fire mid-press.
Haptics are in `_begin`/`_end`.

Paper mode uses `Palette.accent` (dark) — never use `style.accent` directly, or
white icons vanish on cream.

Fonts (bundled, licensed): JetBrains Mono OFL, VT323 OFL, IBM Plex Mono OFL,
Ubuntu Mono UFL. Add new presets only with a licence.

## 9. Hard-won gotchas

1. **`Scrollable.ensureVisible` walks every scrollable ancestor**, including the
   horizontal `PageView`. With `alignment: 0.4` it twitched the page sideways on
   every cursor move. Use `Scrollable.maybeOf(context)?.position.ensureVisible`.
2. **Flutter sends Dart ints to Kotlin as `Long`.** `call.argument<Int>` throws
   `ClassCastException`. Read `(call.argument<Any>(key) as? Number)?.toInt()`.
3. **`PageView` disposes off-screen pages.** Both pages use
   `AutomaticKeepAliveClientMixin`: the apps page keeps its cursor/scroll, and the
   home card/pad/header stay mounted so a return is instant. The home header
   timer is gated by its `active` flag. The search is deliberately cleared on
   leave by `_LauncherState._resetAppsSearch()`.
4. **Measure coordinates; don't eyeball.** Screenshots are 1080×2340 but visual
   estimates were repeatedly ~100 px off. Scan borders (see §10) before tapping.
5. **`adb shell input tap` pacing**: sub-0.8 s sequences drop/coalesce events.
   Use 0.8–1 s between scripted taps.
6. **Pad positions differ per screen** (the apps page pad sits higher: shorter
   header). Re-measure after typography/layout changes.
7. **`resizeToAvoidBottomInset: false`** is deliberate — the keyboard must
   overlay, not reflow, the list.
8. **A launcher cannot replace One UI's keyguard.** Only the wallpaper is
   reachable; clock/notifications stay Samsung's.
9. **No app icons anywhere.** The bridge returns labels only; duplicate labels
   (Google + Samsung Messages) collapse by label, tie-break by package.
10. **Gradle wrapper files are force-added** (`gradle-wrapper.jar`, `gradlew`,
    `gradlew.bat`) because Flutter's `android/.gitignore` excludes them. Keep
    `local.properties`, `build/`, `.dart_tool/` ignored.
11. Home works because the app is the default HOME activity. If the default is
    reset, Home goes to the previous launcher. Minimalist phone's own "set as
    default" screen is not our bug.
12. Be careful scripting taps: a pad `enter` launches the selected app (we once
    opened a banking app). The wireless-charging animation can appear on wake;
    bring the launcher to front and screenshot before tapping.
13. **`BatteryManager.isCharging()` lies on this One UI build** (returns false
    while charging). Read sticky `ACTION_BATTERY_CHANGED` → `EXTRA_STATUS`.
    Poll is 5 s, so simulated changes take up to 5 s to show.
14. **`android:allowBackup` is deliberately false.** With it on, Auto Backup
    restored stale prefs on every reinstall, reverting preset/favourites.
15. **Always `adb shell dumpsys battery reset` after faking battery state.**
    `set ac/status/unplug` persists; we once left the phone reporting
    "discharging" on a real wireless charger.
16. **The style picker is a fixed 3×2 grid, not a `Wrap`.** With `Wrap`, DOS's
    wider VT323 labels reflowed it to 4+2 and shifted every chip. Keep the grid.
17. **Paper mode accent**: use `Palette.accent`, not `style.accent` (white-on-cream
    bug).
18. **A lazy `ListView` cannot reveal an unbuilt row.** Wrapping the apps cursor
    from the first to the last item left the selection off-screen because the
    target row's `GlobalKey` had no context. `maxScrollExtent` is only an estimate
    while the builder is filling, so one jump can land mid-list; `_move` now
    retries the end/top jump (up to six frames) until the target row is built,
    then calls `ensureVisible`. Normal one-step moves still use `ensureVisible`.

## 10. Verifying without eyes on the screen

```bash
D=192.168.1.126:38343
adb -s $D shell dumpsys window | grep -m1 mCurrentFocus
adb -s $D shell screencap -p /sdcard/x.png && adb -s $D pull /sdcard/x.png /tmp/x.png
adb -s $D shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s $D shell dumpsys wallpaper | grep -A4 mLastLockWallpaper
```

Measure keycap boxes before tapping (border colours are subtle, so threshold low):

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

`flutter test` includes `test/preview_test.dart`, which renders the UI offscreen
at 360×780 and writes PNGs to `/tmp/opencode/previews/`. It needs `tester.runAsync`
for font loading and `toImage`; the SDK font path is resolved from `FLUTTER_ROOT`
(falling back to the Dart executable), so it is CI-safe.

## 11. Resource rules (keep it lean)

- The clock ticker lives **inside `_TerminalHeader`**. The time, date and
  battery are separate `ValueNotifier`s. The clock is hh:mm; the 1 s timer also
  drives the 5 s battery poll, but the time text only changes at the minute
  boundary, the date only when the day changes, and the battery row only when
  level/charging changes. There is no per-second rebuild. The header sits behind
  a `RepaintBoundary`, so a change does not repaint the card, pad or keycaps.
- The home cursor is a `ValueNotifier`; a pad move rebuilds only the favourites
  rows. The apps-page cursor does the same for its list, so the search field,
  pad and keycaps are not rebuilt on every move.
- The header stops its timer on `inactive`/`paused`, restarts on `resumed`.
- The search field uses the TextField's native blinking caret (styled as an
  accent block); there is no custom cursor timer or RepaintBoundary to maintain.
- Keep the home page alive. It costs the home card/pad/header element tree but
  removes the visible delay when Android returns to the launcher; the header
  timer must stay stopped while `active` is false.
- The terminal card is a plain `surface`/`line` box with a scroll view; keycaps
  use a single frame (no extra layer). The apps page pad geometry is unchanged
  (74×56, 48 dp page gap, 48 dp bottom pad) so the keyboard-clearance calculation
  still applies.
- Battery poll is 5 s and only updates the notifier when level or charging
  changed.
- `getApps` is throttled to once per 15 s (startup and long resumes refresh); the
  list is only `setState`-ed when packages/labels actually changed. The initial
  reload runs after the first frame, and concurrent reloads are rejected.
- Derived data is computed once per app-list change and cached: `_appByPackage`,
  `_favoriteRows`, the filtered app list (`_filteredApps`) and the lower-cased
  `AppEntry.search` labels used by filtering/sorting. Do not reintroduce
  per-build getters that allocate a new list of ~170 entries.
- Prefs writes happen only on real favourites/seed/override changes; overrides are
  parsed once into `_labelOverrides`.
- Scroll-sync is throttled to ~16 Hz; programmatic reveals set `_suspendSync` and
  `_suppressSyncUntilMs`.
- Filtering jumps to the top (`_scroll.jumpTo(0)`) and suppresses sync for 300 ms.
- The app list sets `addAutomaticKeepAlives: false` and
  `addRepaintBoundaries: false`: rows are cheap text and per-row layers cost more
  RAM than they save.
- Keycaps invert instantly (no implicit animation) and Lucide masks are tinted
  through `Image.color`/`colorBlendMode`, not a `ColorFiltered` layer.
- Status bar is re-hidden on every resume.
- Painters are const where possible; scanlines are one `CustomPaint`, cached as a
  single path, and only for CRT presets.
- The wallpaper is a full-panel ARGB_8888 bitmap (~10 MB). Kotlin recycles it in
  a `finally` block right after `WallpaperManager` copies it; keep it that way.
- The manifest opts out of Impeller (`EnableImpeller=false`). On the S24 that
  measured ~25–30 MB less graphics RAM while home is visible (Skia EGL ~60 MB vs
  Impeller ~80–90 MB) with no visible benefit from Impeller for this text UI.
  Re-measure with `dumpsys meminfo` before changing it.

## 12. Known rough edges / plausible next steps

- No rename UI: `label_overrides` is seeded but not editable in-app.
- Favourites editor is still a tappable list (settings context).
- Search matches app labels only (no contacts/settings providers).
- Lock wallpaper is static; re-apply after changing preset.
- App list can lag newly installed apps by up to the 15 s reload window.
- No tests for layout/gestures; analyze + tests + device screenshots are the gate.
- Icons are PNG masks (no `flutter_svg` dependency). Fine at 24 px; if you need
  other sizes, re-render from Lucide SVGs at 96 px per size.
- The `v1.0-standard` tag is the only pre-pad build; old branches are gone.

## 13. Full revert

```bash
adb shell cmd package set-home-activity com.qqlabs.minimalistlauncher/.ui.MainActivity
adb shell pm uninstall dev.ssrinivas.minimal_home   # also drops prefs + wallpapers
```

The system wallpaper stays as generated; set another from Settings if needed.
