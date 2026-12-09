# srj terminal phone — a text-only home screen for the Galaxy S24

**Agents / contributors: read [`AGENTS.md`](./AGENTS.md) first.** It documents the
branches and variants, the device, the pad navigation, the platform channel, the
presets, and the traps already hit (PageView disposal, `ensureVisible` twitching
the pager, Long-vs-Int channel casts, ADB tap pacing).

A Flutter launcher rebuilt from the look of the "minimalist phone" home screen on
this S24: no icons, no wallpaper, no widgets.

This is the shipping build (`main`): a terminal UI driven by a right-hand pad
instead of touch, with minimal Lucide line icons. The first screen shows the clock, date, label-free battery bar
(with a drawn lightning bolt while charging) and the favourite apps; the second
is a searchable app list. `up` / `enter` / `down` move an inverse-video cursor and
launch (hold up/down to keep scrolling), and a single arrow per screen moves
between them (right on the first, left on the second). Dragging the app list
moves the cursor with it, so the selection never leaves the screen. Neither list
is tappable and page swipes are disabled.

- Package: `dev.ssrinivas.minimal_home` · label **srj terminal phone**
- Status: **set as the default home app** on the S24 (2026-12-08)
- Local project: `~/Work/minimal_home`
- 8 favourites: Calendar, WhatsApp, Maps, Gmail, Spotify, Gemini, Claude, CloudAI
- Screenshots: `/tmp/opencode/h1.png` (home), `/tmp/opencode/s2.png` (search)

## Versions

- **`main`** — the current shipping build: terminal UI, pad navigation, five
  presets, lock-screen wallpaper.
- **tag `v1.0-standard`** — the original slate "minimalist phone" rebuild, kept
  for history. The development branches (`standard`, `variation-*`) have been
  retired now that this build shipped.

## Device facts (these drive the layout)

| | |
|---|---|
| Model | SM-S921U1 (Galaxy S24, One UI) |
| Android | 17 / API 37, `arm64-v8a` |
| Panel | 1080×2340 @ 480 dpi → **360×780 dp canvas**, dpr 3.0 |
| ADB | wireless, `adb connect 192.168.1.126:38343` (pairing port changes each time; use `adb mdns services` to find `_adb-tls-pairing._tcp`) |
| Status bar | hidden (`SystemUiMode.manual`, overlays `[bottom]`); nav bar kept |

## Build + deploy

```bash
export JAVA_HOME=$HOME/.local/opt/jdk17 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/bin:$PATH
cd ~/Work/minimal_home
flutter analyze
flutter build apk --release --target-platform android-arm64   # ~16 s after the first build
adb -s 192.168.1.126:38343 install -r build/app/outputs/flutter-apk/app-release.apk
adb -s 192.168.1.126:38343 shell am start -n dev.ssrinivas.minimal_home/.MainActivity
```

It is the default home app. To set it again after a reset, or to verify:

```bash
adb shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

To revert to the minimalist phone launcher: **Settings → Apps → Choose default
apps → Home app → minimalist phone** (or `com.qqlabs.minimalistlauncher`).

The APK is signed with the debug key (fine for local use).

## Design notes

- Dark palettes come from the preset table above (default: phosphor green
  `#33FF33` on `#000000`). The original slate `#264653` palette lives only in the
  `v1.0-standard` tag. Light "paper" is the alternate.
- Clock: 12-hour with AM/PM, ordinal date (`Tuesday, 8th December`) **inside** the
  168 dp battery ring. The ring is battery percentage, 1.5 dp stroke.
- Favourites: 20 sp with a 14 dp row gap (10 dp on `dos`), 20 dp left margin,
  vertically centred between the clock and the pad.
- Apps page: swipe left; letter-sectioned text list, search row on top, cog
  bottom-right. Swipe up on either page opens search. Back always returns home.
- Long-press the home screen for settings (palette, favourites editor, Home app
  shortcut).

## Preferences (`SharedPreferences`, app-private)

| Key | Type | Meaning |
|---|---|---|
| `favorites` | StringList | ordered packages shown on home |
| `favorites_seed` | int | `2` once the reference order has been seeded |
| `label_overrides` | JSON string | display-name overrides, `package → label` |
| `light` | bool | paper palette |
| `terminal_style` | string | `green`, `amber`, `dos`, `solarized`, `ubuntu` (`vt220` is aliased to `dos`) |

`pm clear dev.ssrinivas.minimal_home` resets everything and re-seeds the reference
favourites on next start.

Seeded order (`_seedFavorites` in `lib/main.dart`):

| Label | Package |
|---|---|
| Calendar | `com.google.android.calendar` |
| WhatsApp | `com.whatsapp` |
| Maps | `com.google.android.apps.maps` |
| Gmail | `com.google.android.gm` |
| Spotify | `com.spotify.music` |
| Gemini | `com.google.android.apps.bard` |
| Claude | `com.anthropic.claude` |
| CloudAI | `xyz.chatboxapp.chatbox` (renamed from Chatbox in the reference) |

## Layout / limits

- `lib/main.dart` is the whole UI; `MainActivity.kt` is a thin MethodChannel
  (`getApps`, `launch`, `batteryLevel`, `openHomeSettings`).
- Apps with identical labels (Google and Samsung Messages both "Messages") are
  collapsed to one entry, tie-break by package name.
- No rename UI yet: `label_overrides` is seeded, not editable in-app.
- Clock is fixed to 12-hour (matching the reference), and the status bar is
  hidden. Both are one-line changes.
- Search matches app labels only (no contacts/settings providers yet).
- `test/preview_test.dart` renders the UI offscreen at 360×780 and writes PNGs to
  `/tmp/opencode/previews/` — useful when the phone is not connected.
