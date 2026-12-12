#!/usr/bin/env bash
# Headless Android emulator workflow for this launcher.
#
#   scripts/emulator.sh start       # boot the AVD if it is not already running
#   scripts/emulator.sh smoke       # build, install, launch and assert the UI
#   scripts/emulator.sh screenshot  # capture the current screen
#   scripts/emulator.sh stop        # shut the AVD down
#
# The AVD (terminal_s24) is API 36, 1080x2340 @ 480 dpi: exactly the S24's
# 360x780 dp canvas. KVM is used when available and rendering is SwiftShader, so
# it works without a display. Use it for functional checks, not performance:
# emulator timings and PSS are not representative of the phone.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UI="$ROOT/scripts/ui.py"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
JAVA_HOME="${JAVA_HOME:-$HOME/.local/opt/jdk17}"
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$SDK/platform-tools:$SDK/emulator:$PATH"

AVD="${AVD:-terminal_s24}"
SERIAL="${SERIAL:-emulator-5554}"
APK="$ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
OUT="${OUT:-/tmp/opencode/emulator}"
LOG="/tmp/opencode/emulator.log"

mkdir -p "$OUT"

booted() {
    [ "$(adb -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]
}

start() {
    if booted; then
        echo "emulator already booted ($SERIAL)"
        return
    fi
    if [ ! -x "$SDK/emulator/emulator" ]; then
        echo "emulator missing; install 'emulator' and an API 36 system image" >&2
        exit 1
    fi
    if ! adb -s "$SERIAL" get-state >/dev/null 2>&1; then
        echo "booting $AVD..."
        nohup "$SDK/emulator/emulator" \
            -avd "$AVD" \
            -port 5554 \
            -no-window -no-audio -no-boot-anim \
            -gpu swiftshader_indirect \
            -no-snapshot \
            >"$LOG" 2>&1 &
    fi
    adb -s "$SERIAL" wait-for-device
    for _ in $(seq 1 90); do
        if booted; then
            echo "booted"
            adb -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
            return
        fi
        sleep 2
    done
    echo "emulator did not finish booting; see $LOG" >&2
    exit 1
}

install_apk() {
    (cd "$ROOT/android" && ./gradlew :app:assembleDebug --console=plain >/dev/null)
    # A changed signing key requires a fresh install. Debug builds are signed
    # with the local debug key; release builds are unsigned for F-Droid.
    adb -s "$SERIAL" uninstall dev.ssrinivas.minimal_home >/dev/null 2>&1 || true
    adb -s "$SERIAL" install "$APK" >/dev/null
    adb -s "$SERIAL" shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity >/dev/null 2>&1 || true
}

launch() {
    adb -s "$SERIAL" shell am force-stop dev.ssrinivas.minimal_home
    adb -s "$SERIAL" shell am start -W -n dev.ssrinivas.minimal_home/.MainActivity
    sleep 1
}

assert_ui() {
    python3 "$UI" "$SERIAL" assert "$1" >/dev/null
}

tap_desc() {
    python3 "$UI" "$SERIAL" tap-desc "$1"
}

tap_text() {
    python3 "$UI" "$SERIAL" tap-text "$1"
}

shot() {
    adb -s "$SERIAL" exec-out screencap -p >"$OUT/$1.png"
    echo "screenshot: $OUT/$1.png"
}

run_checks() {

    assert_ui 'content-desc="up"'
    assert_ui 'content-desc="enter"'
    assert_ui 'content-desc="down"'
    assert_ui 'content-desc="app options"'
    assert_ui 'content-desc="phone"'
    assert_ui 'content-desc="camera"'
    shot home

    adb -s "$SERIAL" shell input swipe 800 1000 200 1000 250
    sleep 1
    assert_ui 'hint="search apps"'
    assert_ui 'class="android.widget.ListView"'
    assert_ui 'content-desc="app options"'
    assert_ui 'content-desc="open settings"'
    shot apps

    # Search box focuses and filters.
    python3 "$UI" "$SERIAL" tap-class android.widget.EditText
    adb -s "$SERIAL" shell input text cal
    sleep 1
    assert_ui 'text="&gt; '
    shot search

    # Clearing the field restores the list; down sits above the IME and tapping
    # it also dismisses the keyboard.
    tap_text x
    sleep 0.6
    tap_desc down
    sleep 1

    # Info key toggles the app menu; Back is not needed to dismiss it.
    tap_desc "app options"
    sleep 1
    assert_ui 'content-desc="uninstall, selected"'
    tap_desc "app options"
    sleep 1
    python3 "$UI" "$SERIAL" assert-absent 'content-desc="uninstall, selected"' >/dev/null
    assert_ui 'hint="search apps"'

    # Settings sheet.
    tap_desc "open settings"
    sleep 1
    assert_ui 'text="style"'
    assert_ui 'content-desc="solarized preset, selected"'
    assert_ui 'text="edit favourites"'
    shot settings

    # Favourites editor overlay.
    tap_text "edit favourites"
    sleep 1
    assert_ui 'text="favourites"'
    assert_ui 'text="done"'
    assert_ui 'text="calendar"'
    shot editor
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    sleep 0.6

    # Editor back returns to screen 2. A right swipe returns to screen 1.
    adb -s "$SERIAL" shell input swipe 200 1000 800 1000 250
    sleep 1
    assert_ui 'content-desc="app options"'

    # Back on screen 1 must not leave the launcher.
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    sleep 0.6
    assert_ui 'content-desc="app options"'

    # A slow diagonal swipe must not open settings. The old platform long-press
    # listener fired during this swipe; the stationary-hold detector must not.
    adb -s "$SERIAL" shell input swipe 300 1000 700 1200 700
    sleep 0.8
    python3 "$UI" "$SERIAL" assert-absent 'text="style"' >/dev/null
    assert_ui 'content-desc="app options"'

    # A deliberate stationary hold still opens settings, on release.
    adb -s "$SERIAL" shell input swipe 500 600 500 600 800
    sleep 0.8
    assert_ui 'text="style"'
    shot settings
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    sleep 0.5
    assert_ui 'content-desc="app options"'

    echo "smoke OK"
}

smoke() {
    start
    install_apk
    launch
    run_checks
}

case "${1:-smoke}" in
    start) start ;;
    stop)
        adb -s "$SERIAL" emu kill >/dev/null 2>&1 || true
        echo "stopped"
        ;;
    install) start; install_apk; launch ;;
    launch) launch ;;
    screenshot) shot "${2:-screen}" ;;
    smoke) smoke ;;
    *)
        echo "usage: $0 [start|stop|install|launch|smoke|screenshot]" >&2
        exit 2
        ;;
esac
