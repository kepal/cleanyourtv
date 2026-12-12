#!/usr/bin/env bash
# Drives Screen Time on an Android TV emulator the way a parent would with the remote, and checks that the
# blocks really hold. Run by .github/workflows/screen-time-emulators.yml, one emulator per Android version.
#
#   emulator-test.sh <app-release.apk> <output dir>
#
# Writes <output dir>/report.md (one line per check) and a screenshot per step. Exits 1 if a check failed.
# The emulator's language is English, so the labels matched below are the English strings.
set -u
APK=$1
OUT=$2
mkdir -p "$OUT"
PKG=com.simonegiansante.screentime
REPORT="$OUT/report.md"
PASS=0
FAIL=0
PIN=1234
NEW_PIN=5678

sh() { adb shell "$@" | tr -d '\r'; }
note() { echo "$*" | tee -a "$REPORT"; }
result() { # name, 0 = ok, detail
    if [ "$2" = 0 ]; then PASS=$((PASS + 1)); echo "| ✅ | $1 | ${3:-} |" >> "$REPORT"; echo "PASS $1"
    else FAIL=$((FAIL + 1)); echo "| ❌ | $1 | ${3:-} |" >> "$REPORT"; echo "FAIL $1 ${3:-}"; fi
}
shot() { adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.7; done; }
# A PIN or code typed with the remote's number keys, as the pads accept.
digits() { local s=$1 i; for ((i = 0; i < ${#s}; i++)); do adb shell input keyevent "KEYCODE_${s:$i:1}"; sleep 0.4; done; sleep 2; }
front() { sh dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'; }
wait_front() { local i; for ((i = 0; i < ${2:-12}; i++)); do front | grep -q "$1" && return 0; sleep 1; done; return 1; }
ui() { local i; for i in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && sh cat /sdcard/ui.xml && return 0; sleep 1; done; return 1; }
has_text() { ui | grep -qF "$1"; }
tap_text() {
    local xy
    xy=$(ui | python3 -c '
import re, sys
x, want = sys.stdin.read(), sys.argv[1]
for m in re.finditer(r"<node [^>]*>", x):
    n = m.group(0)
    t = re.search(r" text=\"([^\"]*)\"", n)
    b = re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", n)
    if t and b and t.group(1) == want:
        l, tp, r, bt = map(int, b.groups())
        print((l + r) // 2, (tp + bt) // 2)
        break
' "$1")
    [ -n "$xy" ] || return 1
    adb shell input tap $xy
    sleep 2
}
open_app() { sh am start -n "$PKG/.MainActivity" > /dev/null; sleep 3; }
# Leaves the app for longer than the PIN session's grace, so the next opening asks for the PIN again.
# The Home key, and the Home intent as well in case the image still ignores the key.
leave() { key HOME; sh am start -a android.intent.action.MAIN -c android.intent.category.HOME > /dev/null; sleep 4; }

echo "| | Check | Detail |" > "$REPORT"
echo "|---|---|---|" >> "$REPORT"
INFO="Android $(sh getprop ro.build.version.release) (API $(sh getprop ro.build.version.sdk)), $(sh wm size | tail -1 | sed 's/.*: //'), density $(sh wm density | tail -1 | sed 's/.*: //')"
echo "$INFO"

# Some images (Android TV 8) boot with setup not marked done, and then ignore the Home key.
sh settings put secure user_setup_complete 1
sh settings put global device_provisioned 1

# --- install and switch the guard on, as the setup step tells a parent to ---
adb install -r "$APK" > "$OUT/install.txt" 2>&1
result "Install" $? "$(tail -1 "$OUT/install.txt")"
sh settings put secure enabled_accessibility_services "$PKG/.GuardService"
sh settings put secure accessibility_enabled 1
sleep 5
# Android 8 and 9 list the service by its label, later versions by its package.
sh dumpsys accessibility | grep -q -e "$PKG" -e "Screen Time"; result "Guard (Accessibility) bound" $?

HOMES=$(sh cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep / | sed 's#/.*##; s/ //g' | sort -u | tr '\n' ' ')
TESTPKG=$(sh cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER \
    | grep / | sed 's#/.*##; s/ //g' | sort -u | grep -v -e "$PKG" -e settings -e packageinstaller -e launcher | head -1)
echo "Home apps: $HOMES; app used for the blocking checks: ${TESTPKG:-none}"

# --- first opening: PIN, recovery code, the sections ---
open_app
shot 01-create-pin
digits $PIN
digits $PIN
shot 02-recovery-code
CODE=$(ui | grep -oE 'text="[0-9]{4} [0-9]{4}"' | grep -oE '[0-9]{4} [0-9]{4}' | tr -d ' ')
[ -n "$CODE" ]; result "Recovery code shown after the first PIN" $?
key DPAD_CENTER
wait_front "$PKG/.MainActivity"; has_text "Today"; result "Today section after setup" $?
shot 03-today
n=4
for section in schedule apps report settings; do
    key DPAD_DOWN
    sleep 1.5
    shot "0$n-$section"
    n=$((n + 1))
done
key DPAD_UP DPAD_UP DPAD_UP DPAD_UP
leave

# --- settings protection: the TV's settings and the uninstall dialog ---
sh am start -a android.settings.SETTINGS > /dev/null
wait_front LockActivity; result "TV settings ask for the PIN" $? "$(front | tail -1 | sed 's/^ *//')"
shot 10-lock-settings
leave
sh am start -a android.intent.action.DELETE -d "package:$PKG" > /dev/null
wait_front LockActivity; result "Uninstall dialog asks for the PIN" $? "$(front | tail -1 | sed 's/^ *//')"
shot 11-lock-uninstall
leave
sh pm list packages | grep -q "$PKG"; result "App still installed" $?

# --- Home is never blocked, even with everything paused ---
if [ -n "$TESTPKG" ]; then
    open_app
    digits $PIN
    tap_text "Block everything now"; result "Block everything now (Today)" $?
    shot 12-today-paused
    leave
    front | grep -q LockActivity; [ $? != 0 ]; result "Home stays usable while everything is paused" $? "$(front | tail -1 | sed 's/^ *//')"
    shot 13-home-while-paused
    sh monkey -p "$TESTPKG" -c android.intent.category.LEANBACK_LAUNCHER 1 > /dev/null 2>&1
    wait_front LockActivity; result "An app is blocked while everything is paused ($TESTPKG)" $?
    shot 14-lock-paused
    # The pause goes with the PIN. Other blocks may follow (the emulator's clock is UTC, often outside the
    # default hours): each asks for the PIN again and then for how long, as on a real TV.
    screens=0
    for i in 1 2 3 4; do
        front | grep -q LockActivity || break
        screens=$((screens + 1))
        if has_text "for how long?"; then key DPAD_CENTER; sleep 3; else digits $PIN; fi
    done
    wait_front "$TESTPKG" 15; result "The PIN lifts the pause and the app comes back" $? "$screens lock screens; $(front | tail -1 | sed 's/^ *//')"
    shot 15-app-after-pin
    leave
else
    note "| ⚠️ | No app to block on this image | skipped the pause checks |"
fi

# --- unlocking the settings: PIN, then for how long ---
sh am start -a android.settings.SETTINGS > /dev/null
wait_front LockActivity
digits $PIN
shot 16-unlock-duration
has_text "Unlock the settings for how long?"; result "After the PIN, the screen asks for how long" $?
key DPAD_CENTER
sleep 3
front | grep -q -e LockActivity -e "$PKG"; [ $? != 0 ]; result "Settings open after choosing 15 minutes" $? "$(front | tail -1 | sed 's/^ *//')"
shot 17-settings-open
leave

# --- the screens at another density: a TV whose interface has more room (1280x720 dp) ---
sh wm density 240
sleep 3
open_app
digits $PIN
shot 20-dense-today
n=1
for section in schedule apps report settings; do
    key DPAD_DOWN
    sleep 1.5
    shot "2$n-dense-$section"
    n=$((n + 1))
done
leave
sh wm density reset
sleep 3

# --- forgotten PIN: the recovery code ---
open_app
if tap_text "Forgot the PIN?"; then
    shot 30-recovery-entry
    digits "$CODE"
    has_text "Code accepted"; result "Recovery code accepted" $?
    shot 31-new-pin
    digits $NEW_PIN
    digits $NEW_PIN
    shot 32-new-recovery-code
    key DPAD_CENTER
    wait_front "$PKG/.MainActivity"; has_text "Today"; result "In with a new PIN" $?
else
    result "Forgot the PIN? button on the gate" 1
fi
leave

# --- five wrong PINs make the next try wait ---
open_app
for i in 1 2 3 4 5; do digits 0000; done
has_text "Too many tries"; result "Five wrong PINs make the next try wait" $?
shot 40-wait
leave

echo
echo "$INFO: $PASS passed, $FAIL failed"
{ echo; echo "**$INFO**: $PASS passed, $FAIL failed"; } >> "$REPORT"
[ "$FAIL" = 0 ]
