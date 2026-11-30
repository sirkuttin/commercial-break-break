param(
    [Parameter(Mandatory)] [string] $Device,
    # Comma-separated service ids (youtube,tubi,pluto,paramount), or "backup" or "restore".
    [Parameter(Mandatory)] [string] $Services,
    [string] $Package = 'com.commercialbreakbreak.app'
)
# Sets the TV picker's chosen services in the app's preferences (shared_prefs/picker.xml), with the
# app stopped. Needs a debuggable build (run-as), so not on a device with sign-ins to keep. "backup" saves
# the current file to /data/local/tmp/cb2-picker.bak, "restore" puts it back.
#   tools/qa/choose.ps1 shield backup
#   tools/qa/choose.ps1 shield youtube,pluto
#   tools/qa/choose.ps1 shield restore
. "$PSScriptRoot\adb.ps1"
$serial = Get-Serial $Device
& $adb -s $serial shell am force-stop $Package
if ($Services -eq 'backup') { & $adb -s $serial shell "run-as $Package cat shared_prefs/picker.xml > /data/local/tmp/cb2-picker.bak"; return }
if ($Services -eq 'restore') {
    & $adb -s $serial shell "cat /data/local/tmp/cb2-picker.bak | run-as $Package sh -c 'cat > shared_prefs/picker.xml'"
    & $adb -s $serial shell rm /data/local/tmp/cb2-picker.bak
    return
}
$ids = $Services -split ','
$items = ($ids | ForEach-Object { "        <string>$_</string>" }) -join "`n"
$xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>`n<map>`n    <string name=`"last`">$($ids[0])</string>`n" +
    "    <boolean name=`"set_up`" value=`"true`" />`n    <set name=`"services`">`n$items`n    </set>`n</map>`n"
$tmp = Join-Path $env:TEMP 'cb2-picker.xml'
[IO.File]::WriteAllText($tmp, $xml)
& $adb -s $serial push $tmp /data/local/tmp/cb2-picker.xml | Out-Null
& $adb -s $serial shell "cat /data/local/tmp/cb2-picker.xml | run-as $Package sh -c 'cat > shared_prefs/picker.xml'"
& $adb -s $serial shell rm /data/local/tmp/cb2-picker.xml
Remove-Item $tmp
