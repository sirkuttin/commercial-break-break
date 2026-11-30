# Device side: opens one of the app's screens and waits for it to load (tools/qa/precheck.ps1,
# Stage 2). Starts the activity, then about once a second reads the focused window and takes a
# screenshot: loaded is the activity focused, three screenshots in a row about the same size and
# none smaller than MIN bytes (a page still drawing changes size; a blank or splash screen is
# small), or from half the time on, three in a row of MIN bytes or more (a page with a video
# playing behind it, as Pluto TV's guide and Paramount+'s home, never settles); and, with READY=<regex>, a CB2 log line since the start that matches it (on a TV the
# button hints' "CB2hints: screen: Tubi · browsing (browse)" says the page is up); after at least
# 3 s, at most <max> s. Then checks the app's process is alive and no FATAL EXCEPTION of the app
# was logged since the start. Prints key=value lines, the last one `result=pass|fail <reason>`;
# the screenshot is /data/local/tmp/cb2pre-<name>.png. Starts no playback, presses nothing.
#
#   sh /data/local/tmp/open.sh <component> <name> [max seconds (20)] [activity shown]
#   sh /data/local/tmp/open.sh com.commercialbreakbreak.app/.TubiCB2 tubi 20
#   sh /data/local/tmp/open.sh com.commercialbreakbreak.app/.TubiPhone tubi 20 TubiCB2
#
# The activity shown is the one whose window must have the focus: the component's own by default
# (an alias, such as TubiPhone, shows its target, TubiCB2).
# MIN=<bytes> (default 30000), TOL=<percent> the size change still "about the same" (default 3), READY=<regex> (default
# none), P=<package> for another package (default: com.commercialbreakbreak.app).
P=${P:-com.commercialbreakbreak.app}
MIN=${MIN:-30000}
TOL=${TOL:-3}
comp=$1
name=$2
max=${3:-20}
shot=/data/local/tmp/cb2pre-$name.png
activity=${comp#*/}
activity=${activity#.}
activity=${4:-$activity}
# The screen on, unlocked (a phone without a secure lock) and the notification shade closed.
input keyevent KEYCODE_WAKEUP
wm dismiss-keyguard 2>/dev/null
cmd statusbar collapse 2>/dev/null
since=$(date '+%m-%d %H:%M:%S.000')
start=$(date +%s)
out=$(am start -n "$comp" 2>&1)
case "$out" in
    *Error*|*"does not exist"*|*"not exported"*) echo "start=$(echo "$out" | tr '\n' ' ')"; echo "result=fail couldn't start $comp"; exit 1 ;;
esac
prev=0
stable=0
big=0
ready=no
[ -z "$READY" ] && ready=yes
loaded=no
focus=
size=0
while :; do
    t=$(( $(date +%s) - start ))
    focus=$(dumpsys window 2>/dev/null | grep mCurrentFocus | head -1)
    screencap -p "$shot" 2>/dev/null
    size=$(wc -c < "$shot" 2>/dev/null)
    size=${size:-0}
    case "$focus" in
        *"$activity"*)
            diff=$((size - prev)); [ $diff -lt 0 ] && diff=$((-diff))
            if [ "$size" -ge "$MIN" ] && [ $((diff * 100)) -le $((size * TOL)) ]; then stable=$((stable + 1)); else stable=0; fi
            if [ $ready = no ] && logcat -d -v brief -T "$since" 2>/dev/null | grep -E " CB2[A-Za-z]*\( *[0-9]+\): " | grep -qE "$READY"; then ready=yes; fi
            if [ "$size" -ge "$MIN" ]; then big=$((big + 1)); else big=0; fi
            if [ $ready = yes ] && { { [ $t -ge 3 ] && [ $stable -ge 2 ]; } || { [ $((t * 2)) -ge "$max" ] && [ $big -ge 3 ]; }; }; then loaded=yes; break; fi
            ;;
    esac
    prev=$size
    [ $t -ge "$max" ] && break
    sleep 1
done
echo "seconds=$(( $(date +%s) - start ))"
echo "focus=$(echo "$focus" | sed 's/^ *//')"
echo "shot_bytes=$size"
pid=$(pidof "$P")
echo "pid=$pid"
fatal=$(logcat -d -b crash -T "$since" 2>/dev/null | grep -A2 "FATAL EXCEPTION" | grep -c "Process: $P")
echo "fatal=$fatal"
if [ "$fatal" != 0 ]; then echo "result=fail FATAL EXCEPTION in $P"; exit 1; fi
if [ -z "$pid" ]; then echo "result=fail the app's process isn't running"; exit 1; fi
case "$focus" in *"$activity"*) ;; *) echo "result=fail $activity not focused after ${max} s ($(echo "$focus" | sed 's/^ *//'))"; exit 1 ;; esac
if [ $loaded = no ]; then
    [ $ready = no ] && { echo "result=fail no \"$READY\" log line in ${max} s"; exit 1; }
    echo "result=fail the screen didn't settle in ${max} s"; exit 1
fi
echo "result=pass"
