param(
    [Parameter(Mandatory)] [string] $Device,
    [string] $Package = 'com.commercialbreakbreak.app',
    [string] $Shot
)
# The TV picker's D-pad map: opens the picker fresh, then for each tile from the left presses Down
# (which button does it reach?) and Up (back to the same tile?), with the remote's keys. With -Shot
# a screenshot of the picker goes to qa-out\<Shot>.png first.
#   tools/qa/picker-test.ps1 onn
#   tools/qa/picker-test.ps1 shield -Shot picker
. "$PSScriptRoot\adb.ps1"
$serial = Get-Serial $Device
function key($k) { & $adb -s $serial shell input keyevent "KEYCODE_$k"; Start-Sleep -Milliseconds 500 }
function focused { & "$PSScriptRoot\focus.ps1" $Device }
& $adb -s $serial shell am force-stop $Package
& $adb -s $serial shell am start -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER `
    -n "$Package/com.commercialbreakbreak.app.PickerActivity" | Out-Null
Start-Sleep 3
if ($Shot) {
    New-Item -ItemType Directory -Force qa-out | Out-Null
    $out = Join-Path (Resolve-Path qa-out) "$Shot.png"
    & $adb -s $serial shell screencap -p /sdcard/cb2shot.png
    & $adb -s $serial pull /sdcard/cb2shot.png $out | Out-Null
    & $adb -s $serial shell rm /sdcard/cb2shot.png
}
"start: " + (focused)
foreach ($i in 1..6) { key DPAD_LEFT }
$prev = ''
foreach ($i in 1..5) {
    $tile = focused
    if ($tile -eq $prev) { break }
    $prev = $tile
    key DPAD_DOWN; $down = focused
    key DPAD_UP; $up = focused
    "$tile | Down -> $down | Up -> $up"
    key DPAD_RIGHT
}
