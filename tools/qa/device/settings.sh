# Device side: opens a service's Settings the way a user does (tools/qa/precheck.ps1, Stage 3),
# screenshots it and goes Back. Settings (ModsActivity) isn't exported, so it can't be started
# from adb directly.
#   TV:    opens the picker, presses Right <n> times to reach the service's tile (0: the tile the
#          picker opens on, the service opened last), holds OK for the tile's sheet and picks its
#          first item, Settings.
#   Phone: opens the hub, taps "Settings", then the service's name if a list of services is shown.
#
#   sh /data/local/tmp/settings.sh tv <rights>          sh settings.sh tv 0
#   sh /data/local/tmp/settings.sh phone "<label>"      sh settings.sh phone "Pluto TV"
#
# result=pass when Settings has the focus. SHOT=<file> (default /data/local/tmp/cb2pre-settings.png).
# Changes no setting. P=<package> for another package (default: com.commercialbreakbreak.app).
P=${P:-com.commercialbreakbreak.app}
SHOT=${SHOT:-/data/local/tmp/cb2pre-settings.png}
kind=$1
arg=$2
focus() { dumpsys window 2>/dev/null | grep mCurrentFocus | head -1; }
# Taps the centre of the first element whose text or description is exactly $1.
tap_text() {
    uiautomator dump /data/local/tmp/cb2pre-ui.xml >/dev/null 2>&1
    b=$(tr '>' '\n' < /data/local/tmp/cb2pre-ui.xml | grep -E "(text|content-desc)=\"$1\"" | head -1 | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+')
    [ -z "$b" ] && return 1
    set -- $b
    input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
input keyevent KEYCODE_WAKEUP
cmd statusbar collapse 2>/dev/null
if [ "$kind" = tv ]; then
    am start -n "$P/.PickerActivity" >/dev/null 2>&1
    sleep 4
    n=0
    while [ $n -lt "${arg:-0}" ]; do input keyevent KEYCODE_DPAD_RIGHT; sleep 0.7; n=$((n + 1)); done
    input keyevent --longpress KEYCODE_DPAD_CENTER
    sleep 2
    input keyevent KEYCODE_DPAD_CENTER
else
    am start -n "$P/.HubPhone" >/dev/null 2>&1
    sleep 4
    tap_text "Settings" || { echo "result=fail no Settings on the hub"; exit 1; }
    sleep 3
    case "$(focus)" in *ModsActivity*) ;; *) [ -n "$arg" ] && tap_text "$arg" && sleep 3 ;; esac
fi
i=0
while [ $i -lt 10 ]; do
    case "$(focus)" in *ModsActivity*) break ;; esac
    sleep 1
    i=$((i + 1))
done
f=$(focus)
echo "focus=$(echo "$f" | sed 's/^ *//')"
screencap -p "$SHOT"
input keyevent KEYCODE_BACK
case "$f" in
    *ModsActivity*) echo "result=pass" ;;
    *) echo "result=fail Settings didn't open"; exit 1 ;;
esac
