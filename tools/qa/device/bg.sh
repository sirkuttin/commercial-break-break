# Device side (phone): background play (QA BG-1, BG-2). With a video or song playing in a service,
# goes Home, reads the media session and the notification, turns the screen off, reads the session
# again and wakes the phone. "state=3" is playing; the position should go on between the lines.
#
#   sh /data/local/tmp/bg.sh <tag>
#
# P=<package prefix> for another package (default: com.commercialbreakbreak).
P=${P:-com.commercialbreakbreak}
ms() { dumpsys media_session | grep -E "package=$P|state=PlaybackState" | grep -oE 'package=[a-z.]+|state=[0-9], position=[0-9]+' | tr '\n' ' '; echo; }
echo "$1 playing:  $(ms)"
input keyevent KEYCODE_HOME
sleep 5
echo "$1 home+5s:  $(ms)"
dumpsys notification --noredact | grep -A40 "pkg=$P" | grep -E 'android.title=|android.text=' | head -2
input keyevent KEYCODE_SLEEP
sleep 10
echo "$1 off+10s:  $(ms)"
input keyevent KEYCODE_WAKEUP
