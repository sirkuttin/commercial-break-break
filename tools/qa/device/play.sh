# Device side (TV or phone): plays an on-demand title in the app's own player and reports what it
# played (tools/qa/precheck.ps1, Stage 3). Opens the service (open.sh), presses the given keys to
# reach and start a title, waits up to 30 s for the player (NativePlayerActivity), lets it play
# <seconds>, screenshots it and prints the CB2player lines since the start: the resolution ("best
# version ...p", "on screen WxH", "video ...") and any fallback to the page ("didn't start
# natively", "can't play better than the page", "player error", "hand-back"). Then Back.
#
#   sh /data/local/tmp/play.sh <service activity> "<keys>" [seconds (30)]
#   sh /data/local/tmp/play.sh PlutoCB2 "DPAD_DOWN DPAD_DOWN DPAD_CENTER wait:4 DPAD_CENTER" 30
#
# Keys are input keyevent names (DPAD_CENTER, DPAD_DOWN, ...), `wait:<s>` waits, `tap:<x>,<y>`
# taps (phones). result=fail if the player never shows, the app crashed, or the player fell back to
# the page. SHOT=<file> sets the screenshot (default /data/local/tmp/cb2pre-play.png).
# P=<package> for another package (default: com.commercialbreakbreak.app). Keep signed-in
# playback under a minute; prefer Pluto TV and Tubi.
P=${P:-com.commercialbreakbreak.app}
here=$(dirname "$0")
activity=$1
keys=$2
seconds=${3:-30}
SHOT=${SHOT:-/data/local/tmp/cb2pre-play.png}
since=$(date '+%m-%d %H:%M:%S.000')
sh "$here/open.sh" "$P/.$activity" play-open 20 | grep -E '^(seconds|result)='
for k in $keys; do
    case "$k" in
        wait:*) sleep "${k#wait:}" ;;
        tap:*) xy=${k#tap:}; input tap "${xy%,*}" "${xy#*,}"; sleep 1.5 ;;
        *) input keyevent "KEYCODE_${k#KEYCODE_}"; sleep 1.5 ;;
    esac
done
player=no
i=0
while [ $i -lt 30 ]; do
    case "$(dumpsys window 2>/dev/null | grep mCurrentFocus | head -1)" in
        *NativePlayerActivity*) player=yes; break ;;
    esac
    sleep 1
    i=$((i + 1))
done
echo "player=$player after ${i} s"
[ $player = yes ] && sleep "$seconds"
screencap -p "$SHOT"
lines=$(logcat -d -v time -T "$since" -s CB2player:V 2>/dev/null)
echo "$lines" | grep -E "best version|on screen|video |playing |didn't start natively|can't play better|player error|hand-back|hand-over|Widevine" | head -40
fatal=$(logcat -d -b crash -T "$since" 2>/dev/null | grep -A2 "FATAL EXCEPTION" | grep -c "Process: $P")
echo "fatal=$fatal"
input keyevent KEYCODE_BACK
if [ "$fatal" != 0 ]; then echo "result=fail FATAL EXCEPTION in $P"; exit 1; fi
if [ $player = no ]; then echo "result=fail the player didn't open"; exit 1; fi
if echo "$lines" | grep -qE "didn't start natively|can't play better|player error|hand-back"; then
    echo "result=fail the player fell back or failed: $(echo "$lines" | grep -E "didn't start natively|can't play better|player error|hand-back" | head -1 | sed 's/^.*CB2player[^:]*: //')"
    exit 1
fi
res=$(echo "$lines" | grep -oE "on screen [0-9]+x[0-9]+" | tail -1)
echo "result=pass ${res:-played}"
