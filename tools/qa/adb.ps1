# Dot-sourced by the other QA scripts: $adb, adb's path ($env:ADB, else adb on PATH, else the
# Android SDK's), and Get-Serial, a test device's adb serial by name (or a serial as it is).
$adb = if ($env:ADB) { $env:ADB }
    elseif (Get-Command adb -ErrorAction SilentlyContinue) { (Get-Command adb).Source }
    else { Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }

$QaDevices = @{
    shield = '192.168.12.101:5555' # Shield TV, arm64, Android 11
    onn    = '192.168.12.206:5555' # onn 4K Pro, 32-bit ARM, Google TV 14
    zen    = 'M8AIB760J108BV4'     # ZenFone 8, Android 13
    pixel  = '27091JEGR04854'      # Pixel 6a, Android 16+
}

function Get-Serial([string] $Device) {
    if ($QaDevices.ContainsKey($Device)) { $QaDevices[$Device] } else { $Device }
}
