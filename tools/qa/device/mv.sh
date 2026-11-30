# Device side (TV): sends virtual-controller commands one by one (vpad running with -file
# /data/local/tmp/pad.cmd) and prints the picker's focused view after each.
#
#   sh /data/local/tmp/mv.sh "hat R" "stick L" "btn 304" ...
#
# P=<package> for another package (default: com.commercialbreakbreak.app).
P=${P:-com.commercialbreakbreak.app}
D=/data/local/tmp
fc() { dumpsys activity top | sed -n "/ACTIVITY $P\/[a-zA-Z.]*PickerActivity/,\$p" | grep -E 'VFE\.\.\.C\.\. \.F' | head -1 | sed -E 's/^ +//' | cut -c1-150; }
echo "start: $(fc)"
for c in "$@"; do
    echo "$c" >> $D/pad.cmd
    sleep 1
    echo "$c -> $(fc)"
done
