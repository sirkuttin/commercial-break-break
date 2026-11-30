param([Parameter(Mandatory)] [string] $Device)
# Prints the focused view on screen: its description or text, and its bounds (uiautomator dump).
#   tools/qa/focus.ps1 shield
. "$PSScriptRoot\adb.ps1"
$serial = Get-Serial $Device
& $adb -s $serial shell uiautomator dump /sdcard/cb2ui.xml | Out-Null
$xml = [xml](& $adb -s $serial shell cat /sdcard/cb2ui.xml)
& $adb -s $serial shell rm /sdcard/cb2ui.xml
$node = $xml.SelectNodes('//node[@focused="true"]') | Select-Object -Last 1
if (-not $node) { 'focused: none'; return }
$label = if ($node.'content-desc') { $node.'content-desc' } else { $node.text }
if (-not $label) { $label = ($node.SelectNodes('.//node[@text!=""]') | Select-Object -First 1).text }
"focused: $label $($node.bounds)"
