# Device side (TV): one picker run with the virtual controller (vpad running with -file
# /data/local/tmp/pad.cmd, see dev.sh pad). Opens YouTube, goes Home with the controller's Home
# button, opens the picker (from the launcher, or with A on the CB² tile: "real"), then moves with the
# HAT D-pad and the stick and prints the focused tile's position after each move.
#
#   sh /data/local/tmp/pk.sh <tag> [home|direct|real]
#
# A move that leaves the position unchanged is a dropped input; one that moves two tiles, a double
# move (HAT and key both handled). CB2picker log lines go to /data/local/tmp/pk-<tag>.log.
# P=<package> for another package (default: com.commercialbreakbreak.app).
P=${P:-com.commercialbreakbreak.app}
C=com.commercialbreakbreak.app
D=/data/local/tmp
c() { echo "$*" >> $D/pad.cmd; }
fc() { dumpsys activity top | sed -n "/ACTIVITY $P\/[a-zA-Z.]*PickerActivity/,\$p" | grep -oE 'VFE\.\.\.C\.\. \.F[^ ]* [0-9]+,[0-9]+' | head -1 | grep -oE '[0-9]+,[0-9]+$'; }
ROUTE=${2:-home}
if [ "$ROUTE" = home ] || [ "$ROUTE" = real ]; then
    am start -n $P/$C.YouTubeCB2 >/dev/null 2>&1
    sleep 9
    c btn 172 # the controller's Home
    sleep 3
fi
TOP0=$(dumpsys window | grep mCurrentFocus | grep -oE '[a-zA-Z.]+/[a-zA-Z.]+' | head -1)
logcat -c
if [ "$ROUTE" = real ]; then
    c btn 304 # A, on the launcher's CB² tile
else
    am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -f 0x10200000 -n $P/$C.PickerActivity >/dev/null 2>&1
fi
sleep 2.5
F0=$(fc)
c hat R; sleep 0.8; F1=$(fc)
c hat R; sleep 0.8; F2=$(fc)
c hat L; sleep 0.8; F3=$(fc)
c stick R; sleep 0.9; F4=$(fc)
c stick L; sleep 0.9; F5=$(fc)
c hat D; sleep 0.8; F6=$(fc)
c hat U; sleep 0.8; F7=$(fc)
TOP=$(dumpsys window | grep mCurrentFocus | grep -oE '[a-zA-Z.]+/[a-zA-Z.]+' | head -1)
echo "RUN $1 route=$ROUTE before=$TOP0 focus=$TOP start=$F0 R=$F1 R=$F2 L=$F3 stickR=$F4 stickL=$F5 D=$F6 U=$F7"
logcat -d -s CB2picker:* | grep -v '^-' | cut -c19-200 > $D/pk-$1.log
echo "  CB2picker lines: $(wc -l < $D/pk-$1.log)"
