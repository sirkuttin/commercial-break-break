# Installs Commercial Break 2 (CB2) on an Android TV, Google TV or Fire TV over the home network.
# Runs on Windows PowerShell 5.1 (built into Windows), so it avoids PowerShell 7-only syntax.
# Usage: double-click Install.bat, or run .\install.ps1 [-Address 192.168.1.50]
param([string]$Address)

$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$adb = Join-Path $here 'platform-tools\adb.exe'
$package = 'com.commercialbreakbreak.app'

function Done($code) {
    Write-Host ''
    Read-Host 'Press Enter to close'
    exit $code
}

function Fail($text) {
    Write-Host ''
    Write-Host $text -ForegroundColor Red
    Done 1
}

function Adb {
    # adb writes normal messages to stderr; collect both as plain text.
    $out = & $adb @args 2>&1 | ForEach-Object { "$_" }
    ($out -join "`n").Trim()
}

Write-Host 'Commercial Break 2 - TV installer' -ForegroundColor Cyan
Write-Host '---------------------------------'

if (-not (Test-Path $adb)) { Fail "adb.exe is missing. Keep the platform-tools folder next to this script." }
$apk = Get-ChildItem -Path $here -Filter '*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { Fail 'No .apk file found next to this script.' }
Write-Host "App file: $($apk.Name)"

Adb start-server | Out-Null

if (-not $Address) {
    Write-Host ''
    Write-Host 'Before you start, on the TV (see README.txt for the exact steps):'
    Write-Host '  1. Turn on Developer options.'
    Write-Host '  2. Turn on USB debugging / ADB debugging (and Network debugging if the TV has it).'
    Write-Host '  3. Note the TV''s IP address (Settings > Network).'
    Write-Host ''
    Write-Host 'Looking for TVs on the network...'
    $found = @()
    foreach ($line in (Adb mdns services) -split "`n") {
        if ($line -match '^(\S+)\s+_adb(-tls-connect)?\._tcp\s+(\d+\.\d+\.\d+\.\d+:\d+)') {
            $found += [pscustomobject]@{ Name = $Matches[1]; Address = $Matches[3] }
        }
    }
    if ($found.Count -gt 0) {
        for ($i = 0; $i -lt $found.Count; $i++) { Write-Host ("  [{0}] {1}  ({2})" -f ($i + 1), $found[$i].Address, $found[$i].Name) }
        Write-Host 'Type a number from the list, or type the TV''s IP address.'
    } else {
        Write-Host '  None found automatically (that is normal for many TVs).'
    }
    Write-Host 'If the TV only offers "Wireless debugging" with a pairing code, type: pair'
    $answer = (Read-Host 'TV').Trim()
    if ($answer -match '^\d+$' -and [int]$answer -ge 1 -and [int]$answer -le $found.Count) {
        $Address = $found[[int]$answer - 1].Address
    } elseif ($answer -eq 'pair') {
        Write-Host ''
        Write-Host 'On the TV: Developer options > Wireless debugging > Pair device with pairing code.'
        $pairAt = (Read-Host 'IP address and port shown under the pairing code (for example 192.168.1.50:37123)').Trim()
        $code = (Read-Host 'Pairing code').Trim()
        $result = Adb pair $pairAt $code
        Write-Host $result
        if ($result -notmatch 'Successfully paired') { Fail 'Pairing failed. Check the code and address and try again.' }
        Write-Host ''
        Write-Host 'Now use the address shown on the Wireless debugging screen itself (not the pairing one).'
        $Address = (Read-Host 'IP address and port (for example 192.168.1.50:41235)').Trim()
    } else {
        $Address = $answer
    }
}

if (-not $Address) { Fail 'No TV address given.' }
if ($Address -notmatch ':\d+$') { $Address = "${Address}:5555" }

Write-Host ''
Write-Host "Connecting to $Address ..."
$result = Adb connect $Address
Write-Host $result
if ($result -match 'cannot|failed|refused|timed out|unable') {
    Fail "Could not reach the TV. Check that it is on, on the same network as this PC, that debugging is on, and that the address is right."
}

# The first connection shows an "Allow debugging?" question on the TV.
$asked = $false
$deadline = (Get-Date).AddSeconds(90)
while ($true) {
    $state = Adb -s $Address get-state
    if ($state -eq 'device') { break }
    if ((Get-Date) -gt $deadline) { Fail 'The TV did not allow the connection in time. Run the installer again.' }
    if (-not $asked) {
        Write-Host ''
        Write-Host 'Look at the TV: a question "Allow debugging?" should appear.' -ForegroundColor Yellow
        Write-Host 'Tick "Always allow from this computer" and choose Allow (or OK).' -ForegroundColor Yellow
        $asked = $true
    }
    Start-Sleep -Seconds 2
    if ($state -match 'offline|not found') { Adb connect $Address | Out-Null }
}

$model = Adb -s $Address shell getprop ro.product.model
$android = Adb -s $Address shell getprop ro.build.version.release
Write-Host ''
Write-Host "Connected: $model (Android $android)" -ForegroundColor Green

$before = Adb -s $Address shell pm path $package
if ($before -match 'package:') { Write-Host 'CB2 is already installed; updating it (sign-ins and settings are kept).' }

Write-Host "Installing $($apk.Name) - this can take a minute..."
$result = Adb -s $Address install -r "$($apk.FullName)"
Write-Host $result
if ($result -notmatch 'Success') {
    if ($result -match 'UPDATE_INCOMPATIBLE') {
        Fail 'A different copy of CB2 is installed on the TV. Uninstall it on the TV (Settings > Apps), then run this again.'
    }
    if ($result -match 'NO_MATCHING_ABIS|OLDER_SDK') { Fail 'This TV is not supported by CB2 (its Android version or processor is too old).' }
    Fail 'The install did not finish. Run the installer again; if it keeps failing, send the text above to whoever gave you this.'
}

Write-Host ''
Write-Host 'Installed. Opening Commercial Break 2 on the TV...' -ForegroundColor Green
Adb -s $Address shell monkey -p $package -c android.intent.category.LEANBACK_LAUNCHER 1 | Out-Null
Adb disconnect $Address | Out-Null

Write-Host ''
Write-Host 'All done. Pick your streaming services on the TV.'
Write-Host 'CB2 updates itself from now on (it asks the first time to be allowed to install updates).'
Write-Host 'You can turn USB/ADB debugging off again in Developer options if you like.'
Done 0
