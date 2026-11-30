# Device side (TV): the picker-freeze probe (QA PK-8). Opens a service, goes Home (or holds Back),
# opens the picker again and presses Right, Left, Right at once, printing which view has the focus
# after each and whether Android reported "no window focus" (the freeze: keys went nowhere).
#
#   sh /data/local/tmp/fz.sh <ServiceActivity> <key|pad> <run number> [home|fresh|holdback]
#
# key: the remote's keys (input keyevent); pad: a gamepad's (input gamepad keyevent). The real
# controller's D-pad arrives as joystick motion instead, which input can't send: use the virtual
# controller and pk.sh for that. P=<package> for another package (default: com.commercialbreakbreak.app).
S=$1
MODE=$2
N=$3
ROUTE=${4:-home}
P=${P:-com.commercialbreakbreak.app}
C=com.commercialbreakbreak.app
fc() { dumpsys activity top | sed -n "/ACTIVITY $P\/[a-zA-Z.]*PickerActivity/,\$p" | grep -oE 'VFE\.\.\.C\.\. \.F[^ ]* [0-9]+,' | head -1 | grep -oE '[0-9]+,$'; }
key() { if [ "$MODE" = pad ]; then input gamepad keyevent $1; else input keyevent $1; fi; }
input keyevent KEYCODE_WAKEUP
if [ "$ROUTE" = fresh ]; then am start -n $P/$C.PickerActivity >/dev/null 2>&1; sleep 1; input keyevent KEYCODE_BACK; sleep 1; fi
am start -n $P/$C.$S >/dev/null 2>&1
sleep 8
if [ "$ROUTE" = holdback ]; then
    logcat -c
    input keyevent --longpress KEYCODE_BACK
else
    input keyevent KEYCODE_HOME
    sleep 2
    logcat -c
    am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -f 0x10000000 -n $P/$C.PickerActivity >/dev/null 2>&1
fi
key KEYCODE_DPAD_RIGHT
F0=$(dumpsys window | grep mCurrentFocus | grep -oE '[A-Za-z]+Activity' | head -1)
A=$(fc)
key KEYCODE_DPAD_LEFT
B=$(fc)
sleep 1
key KEYCODE_DPAD_RIGHT
C2=$(fc)
F1=$(dumpsys window | grep mCurrentFocus | grep -oE '[A-Za-z]+Activity' | head -1)
NC=$(logcat -d | grep -c 'no window focus')
echo "run=$N svc=$S mode=$MODE route=$ROUTE focus0=$F0 afterR=$A afterL=$B after1s_R=$C2 focus1=$F1 noWinFocus=$NC"
logcat -d | grep -E 'no window focus|InputDispatcher|ActivityTaskManager: (START|Displayed)' | cut -c1-200 | tail -6
