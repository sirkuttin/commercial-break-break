param(
    [Parameter(Mandatory)] [string] $Device,
    # A JavaScript expression, or @path to a file holding one (e.g. @tools/qa/probe-testids.js).
    [string] $Expression,
    [string] $Package = 'com.commercialbreakbreak.app',
    [int] $Port = 9224
)
# Runs JavaScript in a service's page through WebView's DevTools, and prints its value. Needs a
# debuggable build (only those open WebView DevTools), so not on a device with sign-ins to keep.
# Without -Expression it lists the app's pages. Leaves the port forwarded (adb forward --remove-all).
#   tools/qa/webview-js.ps1 shield
#   tools/qa/webview-js.ps1 shield -Expression 'location.href'
#   tools/qa/webview-js.ps1 shield -Expression '@tools/qa/probe-testids.js'
. "$PSScriptRoot\adb.ps1"
$serial = Get-Serial $Device
$appPid = ((& $adb -s $serial shell pidof $Package) -as [string]).Trim().Split(' ')[0]
if (-not $appPid) { throw "$Package isn't running" }
& $adb -s $serial forward "tcp:$Port" "localabstract:webview_devtools_remote_$appPid" | Out-Null
$pages = Invoke-RestMethod "http://127.0.0.1:$Port/json"
if (-not $Expression) { $pages | Select-Object type, url, title | Format-List; return }
$page = $pages | Where-Object { $_.type -eq 'page' } | Select-Object -First 1
if ($Expression.StartsWith('@')) { $Expression = Get-Content -Raw $Expression.Substring(1) }

$ws = [System.Net.WebSockets.ClientWebSocket]::new()
$ws.ConnectAsync([Uri]"ws://127.0.0.1:$Port/devtools/page/$($page.id)", [Threading.CancellationToken]::None).Wait()
$msg = @{ id = 1; method = 'Runtime.evaluate'; params = @{ expression = $Expression; returnByValue = $true; awaitPromise = $true } } | ConvertTo-Json -Compress -Depth 4
$bytes = [Text.Encoding]::UTF8.GetBytes($msg)
$ws.SendAsync([ArraySegment[byte]]::new($bytes), 'Text', $true, [Threading.CancellationToken]::None).Wait()
$buf = New-Object byte[] 1048576
while ($true) {
    $sb = [Text.StringBuilder]::new()
    do {
        $r = $ws.ReceiveAsync([ArraySegment[byte]]::new($buf), [Threading.CancellationToken]::None).Result
        [void]$sb.Append([Text.Encoding]::UTF8.GetString($buf, 0, $r.Count))
    } while (-not $r.EndOfMessage)
    $text = $sb.ToString()
    if ($text.StartsWith('{"id":1,')) { break }
}
$ws.Dispose()
$answer = $text | ConvertFrom-Json
if ($answer.result.exceptionDetails) { $answer.result.exceptionDetails.exception.description } else { $answer.result.result.value }
