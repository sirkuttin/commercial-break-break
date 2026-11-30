# Device side (TV): the controller's corner prompt (QA GC-4). Optionally sends one virtual-controller
# command first, then waits up to <seconds> (default 40) for a new "CB2hints: prompt:" log line and
# takes a screenshot as it shows, to /data/local/tmp/prompt.png.
#
#   sh /data/local/tmp/prompt.sh [seconds] ["<pad cmd>"]      e.g. sh prompt.sh 20 "btn 304"
D=/data/local/tmp
n0=$(logcat -d -s CB2hints:I | grep -c ' prompt: ')
[ -n "$2" ] && echo "$2" >> $D/pad.cmd
i=0
while [ $i -lt $((${1:-40} * 5)) ]; do
    n=$(logcat -d -s CB2hints:I | grep -c ' prompt: ')
    if [ "$n" -gt "$n0" ]; then
        sleep 0.5
        screencap -p $D/prompt.png
        logcat -d -s CB2hints:I | grep ' prompt: ' | tail -1
        exit 0
    fi
    sleep 0.2
    i=$((i + 1))
done
echo "no prompt within ${1:-40}s"
