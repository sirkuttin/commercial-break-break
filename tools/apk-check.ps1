# Dot-sourced by tools/release.ps1 and tools/qa/precheck.ps1: the release APK's checks.
#   $ReleaseCert, $Package    the release certificate's SHA-256 and the app's package
#   Sdk, BuildTool <name>     the Android SDK, and a build tool (aapt2, apksigner) from its newest build-tools
#   Assert-ReleaseApk <apk> <versionCode> <versionName>
#                             throws unless the APK is the app at that version, signed with the release key alone
# The caller sets $repo (the repository root) first.

# The release certificate's SHA-256 (docs/development.md, Signing). Every release is signed with it.
$ReleaseCert = '8bf1b4095e4fa98f1930c6786a1559b192737b8784a5576d8bd0f084929ea9a3'
$Package = 'com.commercialbreakbreak.app'

# The Android SDK: local.properties' sdk.dir, else ANDROID_HOME / ANDROID_SDK_ROOT, else the default.
function Sdk {
    $props = Join-Path $repo 'local.properties'
    if (Test-Path $props) {
        $line = Get-Content $props | Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($line) { return ($line -replace '^\s*sdk\.dir\s*=\s*', '' -replace '\\:', ':' -replace '\\\\', '\').Trim() }
    }
    foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    throw 'no Android SDK found (sdk.dir in local.properties, or ANDROID_HOME)'
}

function BuildTool([string] $name) {
    $dir = Get-ChildItem (Join-Path (Sdk) 'build-tools') -Directory |
        Sort-Object { [version]($_.Name -replace '[^0-9.].*$', '') } | Select-Object -Last 1
    if (-not $dir) { throw 'no build-tools in the Android SDK' }
    foreach ($candidate in @("$name.bat", "$name.exe", $name)) {
        $path = Join-Path $dir.FullName $candidate
        if (Test-Path $path) { return $path }
    }
    throw "no $name in $($dir.FullName)"
}

# The versionCode and versionName in app/build.gradle.kts.
function Get-AppVersion {
    $text = Get-Content -Raw (Join-Path $repo 'app\build.gradle.kts')
    [pscustomobject]@{
        Code = [int]([regex]::Match($text, '(?m)^\s*versionCode\s*=\s*(\d+)').Groups[1].Value)
        Name = [regex]::Match($text, '(?m)^\s*versionName\s*=\s*"([^"]+)"').Groups[1].Value
    }
}

function Assert-ReleaseApk([string] $apk, [int] $code, [string] $name) {
    if (-not (Test-Path $apk)) { throw "no APK at $apk" }
    $badging = & (BuildTool 'aapt2') dump badging $apk | Select-Object -First 1
    $expected = "package: name='$Package' versionCode='$code' versionName='$name'"
    if (-not "$badging".StartsWith($expected)) { throw "the APK says`n  $badging`nnot`n  $expected" }
    Write-Host $expected

    $certs = & (BuildTool 'apksigner') verify --print-certs $apk
    if ($LASTEXITCODE -ne 0) { throw "apksigner couldn't verify the APK:`n$($certs -join "`n")" }
    $digests = @($certs | Select-String 'certificate SHA-256 digest: ([0-9a-f]+)' | ForEach-Object { $_.Matches[0].Groups[1].Value })
    if ($digests.Count -ne 1 -or $digests[0] -ne $ReleaseCert) {
        throw ("the APK isn't signed with the release key alone. Its certificates: $($digests -join ', '). " +
            'Set cb2.storeFile and the passwords in local.properties (docs/development.md, Signing).')
    }
    Write-Host "signed with the release key ($($ReleaseCert.Substring(0, 8))...$($ReleaseCert.Substring(56)))"
}
