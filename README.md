# srj terminal phone — a terminal home screen for the Galaxy S24

**Docs are kept in sync by the build:** `flutter test` includes
`test/docs_test.dart`, which fails if presets, channel methods, fonts or icon
assets drift from these docs. CI runs it on every push.

**Agents / contributors: read [`AGENTS.md`](./AGENTS.md) first.** It has the
device facts, build/deploy commands, code map, platform channel, resource rules,
and every trap already hit (PageView disposal, `ensureVisible` twitching the
pager, Long-vs-Int channel casts, ADB tap pacing, battery simulation).

A Flutter launcher rebuilt from the look of the "minimalist phone" home screen on
this S24: no app icons, no wallpaper behind the UI, no widgets. The interface is a
terminal: a clock and battery bar, a pad-driven favourites list, and a searchable
app list. Control keys carry minimal [Lucide](https://lucide.dev) line icons.

- Package: `dev.ssrinivas.minimal_home` · label **srj terminal phone**
- Status: **default home app** on the S24 · repo `main`
- Device: SM-S921U1 (Galaxy S24), Android 17 / API 37, 360×780 dp canvas
- Local project: `~/Work/minimal_home`

## How it works

- **Screen 1** — a large 24 h clock (hh:mm), date, and battery bar with
  percentage (a lightning bolt appears while charging). Below it, a boxed
  terminal card with the favourites. It is the same height as the four-key pad,
  showing 10 apps at default type; extra favourites are revealed by the pad
  (touch scrolling is disabled inside the card). Nothing in the list is
  tappable: the right-hand pad moves a `>` accent cursor, and `enter` launches. `up`/`down` auto-repeat while held. The card and pad group is
  vertically centred between the battery header and the phone/camera row; the pad
  is centred against the card. The home page arrow is a boxed `right` key 20 dp
  below `down`.
- **Screen 2** — a boxed inline search above the alphabetical app list, which
  sits in the **same terminal card** as screen 1 and uses the same 16 dp side
  margins (selection is accent `>` text; only the search field blinks). The
  settings key sits below
  the left arrow, in the right column, at the same size and bottom-aligned with
  the card. Driven by the same pad
  (single `left` arrow to go back).
  The whole search box focuses the field; the `x` has a 44 dp target, and
  tapping outside the box dismisses the keyboard. Typing filters live; dragging
  the list carries the cursor with it so it never leaves the screen. While the
  keyboard is up the pad lifts so `up`, `enter` and `down` stay tappable.
  Leaving the screen clears the search.
- **Bottom keys** — phone and camera are wide icon keycaps, not text; settings
  is an icon keycap below the left arrow on screen 2. A missing dialer/camera
  opens the apps screen instead.
- **Settings** (long-press anywhere) — preset picker, lock-screen wallpaper,
  favourites editor, shortcut to the system Home-app setting.
- Page swipes, list taps and the old swipe-up search are disabled by design.

## Versions

- **`main`** — the shipping build: six presets, pad navigation, inline search,
  generated lock wallpaper.
- **tag `v1.0-standard`** — the original slate "minimalist phone" rebuild with a
  clock ring and touch navigation, kept for history. The old `standard` /
  `variation-*` branches are retired.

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

Fonts and Lucide icon masks are bundled under `assets/` with their licences
(`assets/fonts/`, `assets/icons/NOTICE.md`).

## Build + deploy

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home
flutter pub get
flutter analyze
flutter test
flutter build apk --release --target-platform android-arm64    # ~16-20 s
adb -s 192.168.1.126:38343 install -r build/app/outputs/flutter-apk/app-release.apk
adb -s 192.168.1.126:38343 shell am force-stop dev.ssrinivas.minimal_home
adb -s 192.168.1.126:38343 shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

Wireless ADB: `adb connect 192.168.1.126:38343`. If pairing expired, re-pair and
locate the new ports with `adb mdns services` (`_adb-tls-pairing._tcp`, then
`_adb-tls-connect._tcp`).

Default home (already set; needed after a reset):

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Revert: **Settings → Apps → Choose default apps → Home app → minimalist phone**
(`com.qqlabs.minimalistlauncher`). The APK is debug-signed, for local use.

## Preferences (`SharedPreferences`, app-private)

| Key | Type | Meaning |
|---|---|---|
| `favorites` | StringList | ordered packages on the home screen |
| `favorites_seed` | int | `2` once the reference order was seeded |
| `label_overrides` | JSON | `package → label`; seeded `xyz.chatboxapp.chatbox → CloudAI` |
| `light` | bool | paper palette |
| `terminal_style` | string | `green` / `amber` / `dos` / `solarized` / `ubuntu` |

`pm clear dev.ssrinivas.minimal_home` resets everything and re-seeds the
favourites: Calendar, WhatsApp, Maps, Gmail, Spotify, Gemini, Claude, CloudAI
(Google Calendar, WhatsApp, Google Maps, Gmail, Spotify, Gemini, Claude, Chatbox).
On this device the user has also added Messages and Settings.

## Layout / limits

- `lib/main.dart` is the whole UI; `MainActivity.kt` is a thin MethodChannel
  (`getApps`, `launch`, `batteryStatus`, `openHomeSettings`,
  `setTerminalWallpaper`).
- Apps with identical labels (Google + Samsung Messages both "Messages") collapse
  to one entry, tie-break by package.
- No rename UI: `label_overrides` is seeded, not editable in-app.
- Search covers app labels only.
- A launcher cannot restyle One UI's keyguard; the generated wallpaper only
  paints the background behind Samsung's clock.
- The home card is exactly the four-key pad height (10 rows at default type).
  Further favourites are revealed by the pad; touch scrolling inside the card is
  disabled.
- Both screens stay mounted in the pager. Returning from the apps screen or
  another app shows the already-built home card and pad immediately; the clock
  timer is off while the apps screen is current.
- Clock and battery poll stop while backgrounded; app-list reloads are throttled
  to 15 s and start after the first frame. Cursor moves rebuild only the list
  rows; the clock sits behind a repaint boundary and only rebuilds the text that
  changed. The clock only shows hh:mm, so it rebuilds once a minute. The
  search field's caret is the native TextField cursor; keycaps brighten
  instantly and the wallpaper bitmap is recycled.
- The build opts out of Impeller. On the S24 that measured ~25–30 MB less
  graphics RAM for this text-only UI (`dumpsys meminfo`), with no visible
  smoothness cost.
- `test/preview_test.dart` renders the UI offscreen at 360×780 and writes PNGs to
  `/tmp/opencode/previews/` when the phone is not connected.
