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
APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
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
    (cd "$ROOT/android" && ./gradlew :app:assembleRelease --console=plain >/dev/null)
    # A changed signing key (debug -> upload) requires a fresh install.
    adb -s "$SERIAL" uninstall dev.ssrinivas.minimal_home >/dev/null 2>&1 || true
    adb -s "$SERIAL" install "$APK" >/dev/null
    adb -s "$SERIAL" shell cmd package set-home-activity dev.ssrinivas.minimal_home/.MainActivity >/dev/null 2>&1 || true
}

install_bundle() {
    local props="$ROOT/android/keystore.properties"
    if [ ! -f "$props" ]; then
        echo "keystore.properties missing; cannot test a Play-signed bundle" >&2
        exit 1
    fi
    (cd "$ROOT/android" && ./gradlew :app:bundleRelease --console=plain >/dev/null)
    local aab="$ROOT/android/app/build/outputs/bundle/release/app-release.aab"
    local bundle_jar="${BUNDLETOOL:-$HOME/.local/opt/bundletool.jar}"
    if [ ! -f "$bundle_jar" ]; then
        echo "bundletool missing at $bundle_jar" >&2
        exit 1
    fi
    local store pass alias keypass
    store="$(sed -n 's/^storeFile=//p' "$props")"
    pass="$(sed -n 's/^storePassword=//p' "$props")"
    alias="$(sed -n 's/^keyAlias=//p' "$props")"
    keypass="$(sed -n 's/^keyPassword=//p' "$props")"
    rm -rf "$OUT/bundle" && mkdir -p "$OUT/bundle"
    (cd "$ROOT" && java -jar "$bundle_jar" validate --bundle="$aab")
    (cd "$ROOT" && java -jar "$bundle_jar" build-apks \
        --bundle="$aab" \
        --output="$OUT/bundle/app.apks" \
        --ks="$store" --ks-key-alias="$alias" \
        --ks-pass="pass:$pass" --key-pass="pass:$keypass")
    adb -s "$SERIAL" uninstall dev.ssrinivas.minimal_home >/dev/null 2>&1 || true
    java -jar "$bundle_jar" install-apks --apks="$OUT/bundle/app.apks" --device-id="$SERIAL" >/dev/null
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
    assert_ui 'content-desc="right"'
    assert_ui 'content-desc="phone"'
    assert_ui 'content-desc="camera"'
    shot home

    tap_desc right
    sleep 1
    assert_ui 'hint="search apps"'
    assert_ui 'class="android.widget.ListView"'
    assert_ui 'content-desc="left"'
    assert_ui 'content-desc="settings"'
    shot apps

    # Search box focuses and filters.
    python3 "$UI" "$SERIAL" tap-class android.widget.EditText
    adb -s "$SERIAL" shell input text cal
    sleep 1
    assert_ui 'text="&gt; '
    shot search

    # Clearing the field restores the full list; the pad still lifts so down is
    # tappable with the IME up. Tapping it also dismisses the keyboard.
    tap_text x
    sleep 0.6
    tap_desc down
    sleep 1

    # Settings sheet.
    tap_desc settings
    sleep 1
    assert_ui 'text="style"'
    assert_ui 'text="green"'
    assert_ui 'text="edit favourites"'
    shot settings

    # Favourites editor overlay.
    tap_text "edit favourites"
    sleep 1
    assert_ui 'text="favourites"'
    assert_ui 'text="done"'
    assert_ui 'text="Calendar"'
    shot editor
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    sleep 0.6

    # Editor back returns to screen 2. The left key returns to screen 1.
    tap_desc left
    sleep 1
    assert_ui 'content-desc="right"'

    # Back on screen 1 must not leave the launcher.
    adb -s "$SERIAL" shell input keyevent KEYCODE_BACK
    sleep 0.6
    assert_ui 'content-desc="right"'

    echo "smoke OK"
}

smoke() {
    start
    install_apk
    launch
    run_checks
}

bundle() {
    start
    install_bundle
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
    bundle) bundle ;;
    *)
        echo "usage: $0 [start|stop|install|bundle|launch|smoke|screenshot]" >&2
        exit 2
        ;;
esac
