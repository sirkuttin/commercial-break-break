# Device side (TV): YouTube's cold start. Stops the app, opens YouTube CB², takes a screenshot every
# 1.5 s for about 22 s (/data/local/tmp/yt0.png ... yt14.png) and saves the CB2 log lines to
# /data/local/tmp/ytlog.txt: how long the signed-in home takes, and what was blocked on the way.
#
#   sh /data/local/tmp/yt.sh
#
# P=<package> for another package (default: com.commercialbreakbreak.app). Pull the files with adb pull.
P=${P:-com.commercialbreakbreak.app}
C=com.commercialbreakbreak.app
input keyevent KEYCODE_WAKEUP
am force-stop $P
logcat -c
T0=$(date +%s)
am start -n $P/$C.YouTubeCB2 >/dev/null 2>&1
i=0
while [ $i -lt 15 ]; do
    sleep 1.5
    screencap -p /data/local/tmp/yt$i.png
    echo "shot $i t=$(($(date +%s) - T0))s"
    i=$((i + 1))
done
logcat -d -v time | grep -E 'CB2|chromium.*(cookie|Cookie)|Displayed' | grep -vE 'Content Security|preload' | cut -c1-220 > /data/local/tmp/ytlog.txt
wc -l /data/local/tmp/ytlog.txt
