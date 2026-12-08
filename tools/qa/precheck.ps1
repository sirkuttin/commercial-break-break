<#
.SYNOPSIS
The pre-release check: tests and the release build on the PC, then a scripted smoke test on every
selected device at once, then optional targeted steps. About 10 minutes; each device is held about 5.

.DESCRIPTION
  tools/qa/precheck.ps1                                  # build the release, check onn, pixel, zen10
  tools/qa/precheck.ps1 -Apk cb2.apk                     # test this candidate (no build; tests still run)
  tools/qa/precheck.ps1 -Devices onn,shield -Targeted docs/precheck-v0.9.1.txt
  tools/qa/precheck.ps1 -Apk cb2.apk -SkipTests -Restore # devices only; put each one's build back afterwards

Stage 1 (PC, about 3 min): gradlew testDebugUnitTest, node tools/test-pages.mjs, gradlew
  assembleRelease, and the APK's package, version (app/build.gradle.kts) and release signature
  (tools/apk-check.ps1, as tools/release.ps1 checks it). With -Apk the given APK is checked instead
  of building one (its version may differ from the source's; its signature may not).
Stage 2 (devices, in parallel, about 5 min): for each device, at the same time: takes its lock in
  the shared lock folder (a device locked by someone else is skipped), installs the candidate over
  the app (adb install -r; skipped when that exact APK is already installed), then on a TV opens the
  picker and Tubi, YouTube, Pluto TV and Paramount+, on a phone the hub and every service icon the
  phone shows. Each screen: started by its activity, loaded when it has the focus and its
  screenshots settle (tools/qa/device/open.sh, at most -LoadSeconds), screenshotted, checked for a
  FATAL EXCEPTION and a live process, then Back. Then force-stop, Home, and the lock is given back.
  No sign-out, no data cleared, nothing uninstalled, nothing played, YouTube's profile picker
  untouched.
Stage 3 (optional, -Targeted <file>): extra steps, one per line, run after Stage 2 on each device
  of their kind: on the onn first, the other TVs after it; phones at once.
      # kind | timeout s | device script and its arguments | what it checks
      tv    | 120 | play.sh PlutoCB2 "DPAD_DOWN DPAD_CENTER wait:4 DPAD_CENTER" 30 | Pluto plays in the HD player at 1080p
      phone | 60  | settings.sh phone "Pluto TV" | Pluto's Settings open from the hub
  kind is tv, phone or any. The script is one of tools/qa/device (copied to the device), run with
  SHOT=<a screenshot file> set; its last `result=pass|fail <reason>` line (else its exit code)
  is the step's result.

Every adb step has a time limit (-StepTimeout, 90 s); a device that fails or hangs doesn't hold up
the others. The whole run stops at -MaxMinutes (20): the jobs left are stopped, their devices put
back (force-stop, Home), their locks given back and the results written.

Results: a folder (-Out; default the review folder, precheck-<time>) with results.md (each device
and step: pass, fail, skipped or timeout, with the reason and its screenshot), <device>-<step>.png,
and <device>-logcat.txt (the app's CB2 lines and crashes during the run). Exit code 0 only if every
step that ran passed.
#>
param(
    # The candidate APK. Without it Stage 1 builds the release (gradlew assembleRelease).
    [string] $Apk,
    # Devices by name (onn, pixel, zen10, shield, zen8) or adb serial. The Shield and the ZenFone 8
    # are only used when named.
    [string[]] $Devices = @('onn', 'pixel', 'zen10'),
    # Stage 3: a file of targeted steps (see above).
    [string] $Targeted,
    # The whole run's limit, in minutes.
    [int] $MaxMinutes = 20,
    # Each adb step's limit, in seconds.
    [int] $StepTimeout = 90,
    # How long a screen may take to load, in seconds.
    [int] $LoadSeconds = 20,
    # Skip the unit and page-script tests in Stage 1.
    [switch] $SkipTests,
    # Skip Stage 2 and 3 (the PC checks only).
    [switch] $NoDevices,
    # Put back the build each device had before (saved from the device first) when it differs from
    # the candidate. Without it the devices are left on the candidate.
    [switch] $Restore,
    # The results folder.
    [string] $Out,
    # Who holds the locks (the text the lock files start with); default precheck-<time>.
    [string] $Owner
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
. (Join-Path $repo 'tools\apk-check.ps1')
$runStart = Get-Date
$deadline = $runStart.AddMinutes($MaxMinutes)
$stamp = $runStart.ToString('yyyyMMdd-HHmmss')
if (-not $Out) { $Out = Join-Path $env:LOCALAPPDATA "AIB\review\bravetv-1f30632458e0\precheck-$stamp" }
if (-not $Owner) { $Owner = "precheck-$stamp" }
New-Item -ItemType Directory -Force $Out | Out-Null
$Out = (Resolve-Path $Out).Path
$adb = if ($env:ADB) { $env:ADB }
    elseif (Get-Command adb -ErrorAction SilentlyContinue) { (Get-Command adb).Source }
    else { Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
$locks = if ($env:QA_LOCKS) { $env:QA_LOCKS } else { Join-Path $HOME 'device-locks' }

# The test devices: kind, and adb serials in order of preference (USB first, then Wi-Fi).
$known = [ordered]@{
    onn    = @{ Kind = 'tv'; Serials = @('192.168.12.169:5555'); What = 'onn 4K Pro' }
    pixel  = @{ Kind = 'phone'; Serials = @('27091JEGR04854', '192.168.12.188:5555'); What = 'Pixel 6a' }
    zen10  = @{ Kind = 'phone'; Serials = @('R8AIB700R436Y57', '192.168.12.126:5555'); What = 'ZenFone 10' }
    shield = @{ Kind = 'tv'; Serials = @('192.168.12.101:5555'); What = 'Shield TV' }
    zen8   = @{ Kind = 'phone'; Serials = @('M8AIB760J108BV4', '192.168.12.194:5555'); What = 'ZenFone 8' }
}

$results = [System.Collections.Generic.List[object]]::new()
function Add-Result($device, $step, $status, $reason, $shot = '', $seconds = 0) {
    $results.Add([pscustomobject]@{ Device = $device; Step = $step; Status = $status; Reason = $reason; Shot = $shot; Seconds = $seconds })
}
function Step([string] $text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Minutes([datetime] $from) { '{0:0.0} min' -f ((Get-Date) - $from).TotalMinutes }

# ---- Announce -----------------------------------------------------------------------------------

$devices = @($Devices | ForEach-Object { $_ -split ',' } | Where-Object { $_ } | ForEach-Object { $_.Trim() })
$targetedSteps = @()
if ($Targeted) {
    $n = 0
    foreach ($line in Get-Content $Targeted) {
        if ($line -match '^\s*(#|$)') { continue }
        $parts = $line -split '\|', 4 | ForEach-Object { $_.Trim() }
        if ($parts.Count -lt 3 -or $parts[0] -notin 'tv', 'phone', 'any' -or $parts[1] -notmatch '^\d+$') {
            throw "precheck: a targeted step should be 'kind | timeout | script args | description': $line"
        }
        $n++
        $targetedSteps += [pscustomobject]@{ Id = "t$n"; Kind = $parts[0]; Timeout = [int]$parts[1]; Command = $parts[2]; What = $(if ($parts.Count -gt 3) { $parts[3] } else { $parts[2] }) }
    }
}
Write-Host "Pre-release check, results in $Out" -ForegroundColor Cyan
if (-not $NoDevices) {
    $held = 5 + 2 * $targetedSteps.Count
    Write-Host "Devices it will hold, at the same time, for about $held minutes each (at most $MaxMinutes in all), after Stage 1 (about 3 min):"
    foreach ($d in $devices) { Write-Host "  $d$(if ($known.Contains($d)) { " ($($known[$d].What), $($known[$d].Kind))" })" }
    Write-Host 'Unlock the phones (a phone locked with a PIN is skipped after a minute) and leave the devices alone until it is done.'
}

# ---- Stage 1: PC ------------------------------------------------------------------------------

$stage1Start = Get-Date
$gradlew = Join-Path $repo $(if ($IsWindows -or $env:OS -eq 'Windows_NT') { 'gradlew.bat' } else { 'gradlew' })
$stage1Ok = $true
function Stage1([string] $step, [scriptblock] $body) {
    $t = Get-Date
    try {
        & $body
        Add-Result 'pc' $step 'pass' '' '' ((Get-Date) - $t).TotalSeconds
    } catch {
        Add-Result 'pc' $step 'fail' $_.Exception.Message.Split("`n")[0] '' ((Get-Date) - $t).TotalSeconds
        Write-Host "FAIL $step`: $($_.Exception.Message)" -ForegroundColor Red
        $script:stage1Ok = $false
    }
}
Push-Location $repo
try {
    if (-not $SkipTests) {
        Step 'Stage 1: unit tests'
        Stage1 'unit-tests' { & $gradlew -q testDebugUnitTest; if ($LASTEXITCODE -ne 0) { throw "gradlew testDebugUnitTest failed (exit $LASTEXITCODE)" } }
        Step 'Stage 1: page-script tests'
        if (Get-Command node -ErrorAction SilentlyContinue) {
            Stage1 'page-tests' { & node (Join-Path $repo 'tools\test-pages.mjs') | Select-Object -Last 3 | Out-Host; if ($LASTEXITCODE -ne 0) { throw "node tools/test-pages.mjs failed (exit $LASTEXITCODE)" } }
        } else { Add-Result 'pc' 'page-tests' 'skipped' 'Node not installed' }
    } else {
        Add-Result 'pc' 'unit-tests' 'skipped' '-SkipTests'
        Add-Result 'pc' 'page-tests' 'skipped' '-SkipTests'
    }
    $version = Get-AppVersion
    if (-not $Apk) {
        Step 'Stage 1: building the release'
        Stage1 'build' { & $gradlew -q assembleRelease; if ($LASTEXITCODE -ne 0) { throw "gradlew assembleRelease failed (exit $LASTEXITCODE)" } }
        $Apk = Join-Path $repo 'app\build\outputs\apk\release\app-release.apk'
        Step 'Stage 1: checking the APK'
        Stage1 'apk' { Assert-ReleaseApk $Apk $version.Code $version.Name }
    } else {
        $Apk = (Resolve-Path $Apk).Path
        Step "Stage 1: checking the APK $Apk"
        Stage1 'apk' {
            $badging = & (BuildTool 'aapt2') dump badging $Apk | Select-Object -First 1
            if ("$badging" -notmatch "versionCode='(\d+)' versionName='([^']+)'") { throw "aapt2 can't read $Apk" }
            if ($Matches[1] -ne "$($version.Code)" -or $Matches[2] -ne $version.Name) {
                Write-Warning "the APK is version $($Matches[2]) ($($Matches[1])); the source is $($version.Name) ($($version.Code))"
            }
            Assert-ReleaseApk $Apk ([int]$Matches[1]) $Matches[2]
        }
    }
} finally { Pop-Location }
$stage1Time = Minutes $stage1Start
Write-Host "Stage 1: $stage1Time"

# ---- Stage 2 and 3: devices ---------------------------------------------------------------------

# One device's run, in its own thread: writes its results to <out>\<device>.jsonl as it goes,
# <device>.done when it has put the device back and given its lock back.
$deviceJob = {
    param($d, $info, $cfg)
    $ErrorActionPreference = 'Stop'
    $adb = $cfg.Adb; $out = $cfg.Out; $pkg = $cfg.Package
    $jsonl = Join-Path $out "$d.jsonl"
    $script:serial = $null
    function Result($step, $status, $reason, $shot = '', $seconds = 0) {
        $line = [pscustomobject]@{ Device = $d; Step = $step; Status = $status; Reason = "$reason"; Shot = $shot; Seconds = [math]::Round($seconds) } | ConvertTo-Json -Compress
        Add-Content -Path $jsonl -Value $line
    }
    # adb with a time limit; returns Out (stdout and stderr), Code, TimedOut.
    function Adb([string[]] $arguments, [int] $timeout = $cfg.StepTimeout, [string] $serial = $script:serial) {
        $psi = [Diagnostics.ProcessStartInfo]::new($adb)
        if ($serial) { $psi.ArgumentList.Add('-s'); $psi.ArgumentList.Add($serial) }
        foreach ($a in $arguments) { $psi.ArgumentList.Add($a) }
        $psi.RedirectStandardOutput = $true; $psi.RedirectStandardError = $true; $psi.UseShellExecute = $false
        $p = [Diagnostics.Process]::Start($psi)
        $o = $p.StandardOutput.ReadToEndAsync(); $e = $p.StandardError.ReadToEndAsync()
        if (-not $p.WaitForExit($timeout * 1000)) {
            try { $p.Kill($true) } catch {}
            return [pscustomobject]@{ TimedOut = $true; Code = -1; Out = '' }
        }
        $p.WaitForExit()
        [pscustomobject]@{ TimedOut = $false; Code = $p.ExitCode; Out = ($o.Result + $e.Result) }
    }
    function Sh([string] $command, [int] $timeout = $cfg.StepTimeout) { Adb @('shell', $command) $timeout }
    function Last([string] $text) { (($text -split "`r?`n") | Where-Object { $_ -match '^result=' } | Select-Object -Last 1) -replace '^result=', '' }

    # Opens a screen with open.sh, pulls its screenshot, goes Back.
    # A service's page is loaded at 100 KB of screenshot (a splash screen, as Paramount+'s, is less).
    function Screen([string] $step, [string] $component, [int] $min = 100000) {
        $t = Get-Date
        $r = Sh "MIN=$min timeout $($cfg.StepTimeout - 5) sh /data/local/tmp/open.sh $component $step $($cfg.LoadSeconds)"
        $shot = "$d-$step.png"
        if ($r.TimedOut) { Result $step 'timeout' "no answer in $($cfg.StepTimeout) s" '' ((Get-Date) - $t).TotalSeconds; return }
        $pull = Adb @('pull', "/data/local/tmp/cb2pre-$step.png", (Join-Path $out $shot)) 60
        if ($pull.Code -ne 0) { $shot = '' }
        $res = Last $r.Out
        $secs = if ($r.Out -match 'seconds=(\d+)') { " (loaded in $($Matches[1]) s)" } else { '' }
        if ($res -like 'pass*') { Result $step 'pass' "ok$secs" $shot ((Get-Date) - $t).TotalSeconds }
        else { Result $step 'fail' $(if ($res) { $res -replace '^fail ', '' } else { "open.sh: $($r.Out.Trim())" }) $shot ((Get-Date) - $t).TotalSeconds }
        Sh 'input keyevent KEYCODE_BACK' 20 | Out-Null
    }

    $lock = Join-Path $cfg.Locks "$d.lock"
    $tookLock = $false
    $since = $null
    $used = $false # set once the device is ours and unlocked: only then is it put back afterwards
    try {
        # The serial: the first one adb sees.
        $state = Adb @('devices') 20 ''
        foreach ($s in $info.Serials) {
            if ($state.Out -match "(?m)^$([regex]::Escape($s))\s+device\b") { $script:serial = $s; break }
        }
        if (-not $script:serial) { Result 'device' 'skipped' "not connected ($($info.Serials -join ', '))"; return }

        # The lock: created only if there is none (atomic), else the device is someone else's.
        if ($cfg.Named) {
            try {
                New-Item -ItemType Directory -Force $cfg.Locks | Out-Null
                $fs = [IO.File]::Open($lock, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
                $w = [IO.StreamWriter]::new($fs); $w.WriteLine("$($cfg.Owner) (pre-release check, tools/qa/precheck.ps1), since $((Get-Date).ToString('yyyy-MM-dd HH:mm'))"); $w.Close()
                $tookLock = $true
            } catch [IO.IOException] {
                $holder = (Get-Content $lock -TotalCount 1 -ErrorAction SilentlyContinue)
                if (-not "$holder".StartsWith($cfg.Owner)) { Result 'device' 'skipped' "locked by $holder"; return }
            }
        }
        $since = (Sh "date '+%m-%d %H:%M:%S.000'" 20).Out.Trim()

        # The screen on and unlocked: a phone with a PIN or pattern can't be unlocked from here, so
        # it gets a minute for someone to unlock it, else it is skipped.
        $locked = $false
        for ($i = 0; $i -lt 30; $i++) {
            $k = Sh 'input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; cmd statusbar collapse; sleep 1; dumpsys window 2>/dev/null | grep -c isKeyguardShowing=true' 20
            $locked = ($k.Out.Trim() -split "`r?`n")[-1] -ne '0'
            if (-not $locked) { break }
            if ($i -eq 0) { Add-Content (Join-Path $out "$d.state") 'locked=yes' }
            Start-Sleep 1
        }
        if ($locked) { Result 'device' 'skipped' "the screen is locked (PIN or pattern): unlock it and run again"; return }
        $used = $true
        Result 'device' 'pass' "$($script:serial)"

        # The device scripts.
        foreach ($f in $cfg.Scripts) { Adb @('push', $f, '/data/local/tmp/') 60 | Out-Null }

        # Install, unless that APK is installed already. With -Restore, the build it had is saved first.
        $t = Get-Date
        $path = ((Sh "pm path $pkg" 20).Out -split "`r?`n" | Where-Object { $_ -like 'package:*base.apk' } | Select-Object -First 1) -replace '^package:', ''
        $installed = if ($path) { ((Sh "sha256sum $path" 30).Out -split '\s')[0] } else { '' }
        $dump = if ($path) { (Sh "dumpsys package $pkg 2>/dev/null | grep -E 'versionCode=|versionName=' | head -2" 20).Out } else { '' }
        $hadCode = if ($dump -match 'versionCode=(\d+)') { [int]$Matches[1] } else { 0 }
        $had = if ($dump -match 'versionName=(\S+)') { "$($Matches[1]) ($hadCode)" } else { 'not installed' }
        Add-Content (Join-Path $out "$d.state") "had=$had"
        if ($cfg.Restore -and $path -and $installed -ne $cfg.ApkSha -and $hadCode -lt $cfg.ApkCode) {
            Result 'install' 'skipped' "has $had, older than the candidate: -Restore couldn't put it back (no downgrades without uninstalling)"
            return
        }
        if ($installed -eq $cfg.ApkSha) {
            Result 'install' 'pass' "the candidate was installed already (had $had)" '' ((Get-Date) - $t).TotalSeconds
        } else {
            if ($cfg.Restore -and $path) {
                $saved = Join-Path $out "$d-original.apk"
                $r = Adb @('pull', $path, $saved) 120
                if ($r.Code -eq 0) { Add-Content (Join-Path $out "$d.state") "original=$saved" }
            }
            $r = Adb @('install', '-r', $cfg.Apk) $cfg.StepTimeout
            if ($r.TimedOut -or $r.Code -ne 0 -or $r.Out -notmatch 'Success') {
                Result 'install' $(if ($r.TimedOut) { 'timeout' } else { 'fail' }) "adb install -r: $(($r.Out.Trim() -split "`n")[-1])" '' ((Get-Date) - $t).TotalSeconds
                return
            }
            Result 'install' 'pass' "installed over $had" '' ((Get-Date) - $t).TotalSeconds
        }

        # Stage 2.
        if ($info.Kind -eq 'tv') {
            Screen 'picker' "$pkg/.PickerActivity" 30000
            foreach ($s in 'Tubi', 'YouTube', 'Pluto', 'Paramount') { Screen $s.ToLower() "$pkg/.$($s)CB2" }
        } else {
            Screen 'hub' "$pkg/.HubPhone" 30000
            # The service icons this phone shows (the chosen services).
            $q = Sh "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $pkg" 30
            $aliases = @([regex]::Matches($q.Out, "$([regex]::Escape($pkg))/\.(\w+)Phone") | ForEach-Object { $_.Groups[1].Value } | Where-Object { $_ -ne 'Hub' } | Select-Object -Unique)
            if (-not $aliases) { $aliases = @('Tubi', 'YouTube', 'Pluto', 'Paramount') }
            foreach ($s in $aliases) { Screen $s.ToLower() "$pkg/.$($s)Phone" }
        }

        # Stage 3: on the onn first, the other TVs once it is done.
        $steps = @($cfg.Targeted | Where-Object { $_.Kind -eq 'any' -or $_.Kind -eq $info.Kind })
        if ($steps) {
            if ($info.Kind -eq 'tv' -and $d -ne 'onn' -and $cfg.OnnFirst) {
                $flag = Join-Path $out 'onn.done'
                while (-not (Test-Path $flag) -and (Get-Date) -lt $cfg.Deadline) { Start-Sleep 2 }
            }
            foreach ($s in $steps) {
                $t = Get-Date
                $shotDevice = "/data/local/tmp/cb2pre-$($s.Id).png"
                Sh "rm -f $shotDevice" 20 | Out-Null
                $r = Sh "cd /data/local/tmp && SHOT=$shotDevice timeout $($s.Timeout) sh $($s.Command)" ($s.Timeout + 15)
                Set-Content (Join-Path $out "$d-$($s.Id).txt") "$($s.What)`n$($s.Command)`n`n$($r.Out)"
                $shot = "$d-$($s.Id).png"
                if ((Adb @('pull', $shotDevice, (Join-Path $out $shot)) 60).Code -ne 0) { $shot = '' }
                $res = Last $r.Out
                $status = if ($r.TimedOut -or $r.Code -eq 124 -or $r.Code -eq 143) { 'timeout' }
                    elseif ($res) { if ($res -like 'pass*') { 'pass' } else { 'fail' } }
                    elseif ($r.Code -eq 0) { 'pass' } else { 'fail' }
                $why = if ($status -eq 'timeout') { "over $($s.Timeout) s" } elseif ($res) { $res -replace '^(pass|fail) ?', '' } else { "exit $($r.Code)" }
                Result $s.Id $status "$($s.What)$(if ($why) { ": $why" }) (log: $d-$($s.Id).txt)" $shot ((Get-Date) - $t).TotalSeconds
            }
        }
    } catch {
        Result 'error' 'fail' $_.Exception.Message
    } finally {
        if ($used) {
            Sh "am force-stop $pkg; input keyevent KEYCODE_HOME" 30 | Out-Null
            if ($since) {
                $tags = 'CB2:V CB2Console:V CB2hints:V CB2picker:V CB2player:V CB2Update:V CB2paramount:V CB2pluto:V CB2config:V CB2report:V CB2sync:V AndroidRuntime:E *:S'
                $log = Sh "logcat -d -b main,system,crash -v threadtime -T '$since' $tags" 60
                Set-Content (Join-Path $out "$d-logcat.txt") $log.Out
            }
        }
        if ($d -eq 'onn') { Set-Content (Join-Path $out 'onn.done') 'done' }
        if ($tookLock) { Remove-Item $lock -ErrorAction SilentlyContinue }
        Set-Content (Join-Path $out "$d.done") 'done'
    }
}

$stage2Start = Get-Date
# adb from this thread, with a time limit: its output, or "timed out".
function AdbTimed([string[]] $arguments, [int] $seconds) {
    $psi = [Diagnostics.ProcessStartInfo]::new($adb)
    foreach ($a in $arguments) { $psi.ArgumentList.Add($a) }
    $psi.RedirectStandardOutput = $true; $psi.RedirectStandardError = $true; $psi.UseShellExecute = $false
    $p = [Diagnostics.Process]::Start($psi)
    $o = $p.StandardOutput.ReadToEndAsync(); $e = $p.StandardError.ReadToEndAsync()
    if (-not $p.WaitForExit($seconds * 1000)) { try { $p.Kill($true) } catch {}; return 'timed out' }
    $p.WaitForExit()
    $o.Result + $e.Result
}
$jobs = @{}
if ($NoDevices) {
    Write-Host 'Stage 2: skipped (-NoDevices)'
} elseif (-not $stage1Ok) {
    Write-Host 'Stage 2: not run, Stage 1 failed' -ForegroundColor Red
    foreach ($d in $devices) { Add-Result $d 'device' 'skipped' 'Stage 1 failed' }
} else {
    Step "Stage 2$(if ($targetedSteps) { ' and 3' }): $($devices -join ', ') in parallel"
    $apkSha = (Get-FileHash $Apk -Algorithm SHA256).Hash.ToLower()
    $apkCode = if ("$(& (BuildTool 'aapt2') dump badging $Apk | Select-Object -First 1)" -match "versionCode='(\d+)'") { [int]$Matches[1] } else { 0 }
    $scripts = @(Get-ChildItem (Join-Path $PSScriptRoot 'device') -Filter *.sh | ForEach-Object FullName)
    foreach ($d in $devices) {
        $info = if ($known.Contains($d)) { $known[$d] } else {
            # A raw serial: its kind from the system's TV feature.
            $tv = (& $adb -s $d shell pm list features 2>$null) -match 'android.software.leanback'
            @{ Kind = $(if ($tv) { 'tv' } else { 'phone' }); Serials = @($d); What = $d }
        }
        $cfg = @{
            Adb = $adb; Out = $Out; Package = $Package; Apk = $Apk; ApkSha = $apkSha; ApkCode = $apkCode; Scripts = $scripts
            StepTimeout = $StepTimeout; LoadSeconds = $LoadSeconds; Locks = $locks; Owner = $Owner
            Named = $known.Contains($d); Restore = [bool]$Restore; Targeted = $targetedSteps
            OnnFirst = $devices -contains 'onn'; Deadline = $deadline
        }
        $jobs[$d] = Start-ThreadJob -Name "precheck-$d" -ScriptBlock $deviceJob -ArgumentList $d, $info, $cfg
    }
    # Wait for them, printing each one's steps as they come, until the overall limit.
    $shown = @{}
    while ($true) {
        foreach ($d in $devices) {
            $file = Join-Path $Out "$d.jsonl"
            if (-not (Test-Path $file)) { continue }
            $lines = @(Get-Content $file)
            for ($i = [int]$shown[$d]; $i -lt $lines.Count; $i++) {
                $r = $lines[$i] | ConvertFrom-Json
                $color = switch ($r.Status) { 'pass' { 'Green' } 'skipped' { 'Yellow' } default { 'Red' } }
                Write-Host ("  {0,-7} {1,-12} {2,-8} {3}" -f $d, $r.Step, $r.Status, $r.Reason) -ForegroundColor $color
            }
            $shown[$d] = $lines.Count
        }
        if (-not ($jobs.Values | Where-Object { $_.State -eq 'Running' -or $_.State -eq 'NotStarted' })) { break }
        if ((Get-Date) -ge $deadline) { break }
        Start-Sleep 1
    }
    foreach ($d in $devices) {
        $job = $jobs[$d]
        $overLimit = $job.State -eq 'Running' -or $job.State -eq 'NotStarted'
        if ($overLimit) {
            Write-Host "  $d`: over the $MaxMinutes min limit, stopping it" -ForegroundColor Red
            Stop-Job $job
        }
        $job | Receive-Job -ErrorAction SilentlyContinue | Out-Host
        Remove-Job $job -Force
        $file = Join-Path $Out "$d.jsonl"
        if (Test-Path $file) { Get-Content $file | ForEach-Object { $results.Add(($_ | ConvertFrom-Json)) } }
        if ($overLimit) { Add-Result $d 'limit' 'timeout' "stopped at the $MaxMinutes min limit; the steps after it didn't run" }
        # A job stopped before its own clean-up: put the device back and give its lock back here.
        if (-not (Test-Path (Join-Path $Out "$d.done"))) {
            $serial = ($results | Where-Object { $_.Device -eq $d -and $_.Step -eq 'device' -and $_.Status -eq 'pass' } | Select-Object -First 1).Reason
            if ($serial) {
                AdbTimed @('-s', $serial, 'shell', "am force-stop $Package; input keyevent KEYCODE_HOME") 30 | Out-Null
            }
            $lock = Join-Path $locks "$d.lock"
            if ((Test-Path $lock) -and "$(Get-Content $lock -TotalCount 1)".StartsWith($Owner)) { Remove-Item $lock }
        }
        # -Restore: the build it had, back.
        $stateFile = Join-Path $Out "$d.state"
        $original = if (Test-Path $stateFile) { (Get-Content $stateFile | Where-Object { $_ -like 'original=*' }) -replace '^original=', '' } else { $null }
        if ($original -and (Test-Path $original)) {
            $serial = ($results | Where-Object { $_.Device -eq $d -and $_.Step -eq 'device' } | Select-Object -First 1).Reason
            Write-Host "  $d`: putting back the build it had"
            $r = AdbTimed @('-s', $serial, 'install', '-r', '-d', $original) $StepTimeout
            Add-Result $d 'restore' $(if ("$r" -match 'Success') { 'pass' } else { 'fail' }) "$((Get-Content $stateFile | Where-Object { $_ -like 'had=*' }) -replace '^had=', ''): $(("$r".Trim() -split "`n")[-1])"
            Remove-Item $original
        }
        Remove-Item (Join-Path $Out "$d.*") -Include *.jsonl, *.done, *.state -ErrorAction SilentlyContinue
    }
    Remove-Item (Join-Path $Out 'onn.done') -ErrorAction SilentlyContinue
}
$stage2Time = Minutes $stage2Start

# ---- Results ------------------------------------------------------------------------------------

$total = Minutes $runStart
$md = [System.Text.StringBuilder]::new()
[void]$md.AppendLine("# Pre-release check, $($runStart.ToString('yyyy-MM-dd HH:mm'))")
[void]$md.AppendLine()
$apkNote = if ($Apk -and (Test-Path $Apk)) { " (SHA-256 $((Get-FileHash $Apk -Algorithm SHA256).Hash.ToLower().Substring(0, 16))...)" } else { '' }
$targetNote = if ($Targeted) { "; targeted steps: $Targeted" } else { '' }
[void]$md.AppendLine("APK: $Apk$apkNote  ")
[void]$md.AppendLine("Devices: $($devices -join ', ')$targetNote  ")
[void]$md.AppendLine("Time: Stage 1 $stage1Time, Stage 2$(if ($targetedSteps) { '+3' }) $stage2Time, in all $total (limit $MaxMinutes min)")
[void]$md.AppendLine()
[void]$md.AppendLine('| Device | Step | Result | Reason | Seconds | Screenshot |')
[void]$md.AppendLine('|---|---|---|---|---|---|')
foreach ($r in $results) {
    $shot = if ($r.Shot) { "[$($r.Shot)]($($r.Shot))" } else { '' }
    [void]$md.AppendLine("| $($r.Device) | $($r.Step) | $($r.Status) | $("$($r.Reason)".Replace('|', '\|')) | $([math]::Round([double]$r.Seconds)) | $shot |")
}
$logs = @(Get-ChildItem $Out -Filter '*-logcat.txt' | ForEach-Object Name)
if ($logs) {
    [void]$md.AppendLine()
    [void]$md.AppendLine("Logs (the app's CB2 lines and crashes during the run): $(($logs | ForEach-Object { "[$_]($_)" }) -join ', ')")
}
Set-Content (Join-Path $Out 'results.md') $md.ToString()

$tested = @($results | Where-Object { $_.Device -ne 'pc' -and $_.Step -notin 'device', 'install', 'restore' -and $_.Status -ne 'skipped' })
if (-not $NoDevices -and $stage1Ok -and -not $tested) { Add-Result 'all' 'devices' 'fail' 'no device was tested' }
$failed = @($results | Where-Object { $_.Status -in 'fail', 'timeout' })
$passed = @($results | Where-Object { $_.Status -eq 'pass' })
$skipped = @($results | Where-Object { $_.Status -eq 'skipped' })
Step 'Summary'
Write-Host "Stage 1 $stage1Time, Stage 2$(if ($targetedSteps) { '+3' }) $stage2Time, in all $total"
Write-Host "$($passed.Count) passed, $($failed.Count) failed or timed out, $($skipped.Count) skipped"
foreach ($r in $skipped) { Write-Host "  skipped: $($r.Device) $($r.Step): $($r.Reason)" -ForegroundColor Yellow }
foreach ($r in $failed) { Write-Host "  $($r.Status): $($r.Device) $($r.Step): $($r.Reason)" -ForegroundColor Red }
Write-Host "Results: $(Join-Path $Out 'results.md')"
exit $(if ($failed.Count -eq 0) { 0 } else { 1 })
