# Dot-sourced by the other QA scripts: $adb, adb's path ($env:ADB, else adb on PATH, else the
# Android SDK's), and Get-Serial, a test device's adb serial by name (or a serial as it is).
#
# Device locks: sessions share the test devices, so each takes one by creating <device>.lock in the
# shared lock folder ($env:QA_LOCKS, default ~\device-locks) saying who has it, and deletes only its
# own. Get-Serial refuses a named device whose lock doesn't start with $env:QA_LOCK_OWNER
# (tools/qa/dev.sh lock / unlock take and give back a device).
$adb = if ($env:ADB) { $env:ADB }
    elseif (Get-Command adb -ErrorAction SilentlyContinue) { (Get-Command adb).Source }
    else { Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }

$QaDevices = @{
    shield = '192.168.12.101:5555' # Shield TV, arm64, Android 11
    onn    = '192.168.12.206:5555' # onn 4K Pro, 32-bit ARM, Google TV 14
    zen8   = 'M8AIB760J108BV4'     # ZenFone 8, Android 13
    pixel  = '27091JEGR04854'      # Pixel 6a, Android 16+
}
$QaLocks = if ($env:QA_LOCKS) { $env:QA_LOCKS } else { Join-Path $HOME 'device-locks' }

function Get-Serial([string] $Device) {
    if (-not $QaDevices.ContainsKey($Device)) { return $Device }
    $lock = Join-Path $QaLocks "$Device.lock"
    if (-not (Test-Path $lock)) { throw "$Device isn't locked: take it first (tools/qa/dev.sh lock), and set QA_LOCK_OWNER" }
    $holder = (Get-Content $lock -TotalCount 1)
    if (-not $env:QA_LOCK_OWNER -or -not $holder.StartsWith($env:QA_LOCK_OWNER)) { throw "$Device is held: $holder" }
    $QaDevices[$Device]
}
