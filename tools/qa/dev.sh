#!/bin/bash
# One device, by name or serial, for QA by hand or from scripts (Git Bash on Windows, or any bash).
#
#   D=<device> tools/qa/dev.sh <command> [args]
#
# Devices: D=shield | onn | zen | pixel (the test devices' adb serials below; change them in
# DEVICES), or D=<any adb serial>. Commands:
#   sh "<shell cmd>"       run a shell command on the device
#   shot <name>            screenshot to $QA_OUT/<device>-<name>.png
#   ui [n]                 the first n (80) texts and descriptions on screen, with their bounds
#   focus                  the focused views of the top activity
#   top                    the focused window
#   key <code>...          remote keys (input keyevent), e.g. key DPAD_DOWN BACK
#   push                   copies the virtual controller (tools/qa/vpad, built for this device's
#                          ABI, see README) and the device scripts (tools/qa/device) to /data/local/tmp
#   pad [name vendor product]  starts the virtual controller (a Shield pad unless given), reading
#                          commands from /data/local/tmp/pad.cmd
#   p "<pad cmd>"...       sends controller commands, e.g. p "hat R" "btn 304" "stick D 400"
#   padstop                removes the virtual controller
#   raw <adb args>         any other adb command for this device
#
# Environment: ADB (adb's path; default: adb on PATH, else the Android SDK's), QA_OUT (screenshot
# folder; default qa-out in the current folder), PKG (the app's package, for `focus`; default the
# app, com.commercialbreakbreak.app, which release and debug builds share).
export MSYS_NO_PATHCONV=1
here="$(cd "$(dirname "$0")" && pwd)"

declare -A DEVICES=(
    [shield]=192.168.12.101:5555 # Shield TV, arm64, Android 11
    [onn]=192.168.12.206:5555    # onn 4K Pro, 32-bit ARM, Google TV 14
    [zen]=M8AIB760J108BV4        # ZenFone 8, Android 13
    [pixel]=27091JEGR04854       # Pixel 6a, Android 16+
)
name="${D:?set D=shield|onn|zen|pixel or D=<adb serial>}"
serial="${DEVICES[$name]:-$name}"

if [ -z "$ADB" ]; then
    if command -v adb >/dev/null 2>&1; then ADB=adb
    elif [ -x "$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" ]; then ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
    else ADB="$HOME/Android/Sdk/platform-tools/adb"; fi
fi
adb() { "$ADB" -s "$serial" "$@"; }
OUT="${QA_OUT:-qa-out}"
PKG="${PKG:-com.commercialbreakbreak.app}"

# The virtual controller's binary for the device: 32-bit ARM or arm64.
vpad_bin() {
    case "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" in
        arm64*) echo vpad-arm64 ;;
        *) echo vpad-arm ;;
    esac
}

cmd="$1"
shift
case "$cmd" in
    sh) adb shell "$@" ;;
    shot)
        mkdir -p "$OUT"
        adb exec-out screencap -p > "$OUT/$name-$1.png" && echo "$OUT/$name-$1.png"
        ;;
    ui)
        adb shell uiautomator dump /sdcard/cb2ui.xml >/dev/null 2>&1
        adb shell cat /sdcard/cb2ui.xml | tr '>' '\n' | grep -oE '(text|content-desc)="[^"]+"[^/]*bounds="[^"]+"' |
            sed -E 's/ (resource-id|class|package|checkable|checked|clickable|enabled|focusable|focused|scrollable|long-clickable|password|selected)="[^"]*"//g' |
            head -"${1:-80}"
        adb shell rm /sdcard/cb2ui.xml
        ;;
    focus) adb shell "dumpsys activity top | sed -n '/ACTIVITY $PKG\//,\$p' | grep -E 'V[F.]E[D.]\.\.C\.\. \.F' | sed -E 's/^ +//' | cut -c1-140 | head -4" ;;
    top) adb shell "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'" ;;
    key) for k in "$@"; do adb shell input keyevent "KEYCODE_${k#KEYCODE_}"; sleep 0.6; done ;;
    push)
        bin="$(vpad_bin)"
        if [ -f "$here/vpad/$bin" ]; then
            adb push "$here/vpad/$bin" /data/local/tmp/vpad >/dev/null && adb shell chmod 755 /data/local/tmp/vpad && echo "pushed $bin"
        else
            echo "no $here/vpad/$bin: build it first (see tools/qa/README.md)" >&2
        fi
        for f in "$here"/device/*.sh; do adb push "$f" /data/local/tmp/ >/dev/null && echo "pushed $(basename "$f")"; done
        ;;
    pad)
        flags=""
        [ -n "$1" ] && flags="-name '$1' -vendor $2 -product $3"
        adb shell "pkill -x vpad; sleep 0.5; cd /data/local/tmp; nohup ./vpad $flags -file /data/local/tmp/pad.cmd > /data/local/tmp/vpad.log 2>&1 &"
        sleep 2
        adb shell cat /data/local/tmp/vpad.log
        ;;
    p) for c in "$@"; do adb shell "echo '$c' >> /data/local/tmp/pad.cmd"; sleep 0.5; done ;;
    padstop) adb shell "echo q >> /data/local/tmp/pad.cmd; sleep 0.5; pkill -x vpad" ;;
    raw) adb "$@" ;;
    *) sed -n '2,27p' "$0" ;;
esac
