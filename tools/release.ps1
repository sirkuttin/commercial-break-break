<#
.SYNOPSIS
Prepares a release: raises the version, runs the tests, builds and checks the release APK, and
collects the files to publish.

.DESCRIPTION
  tools/release.ps1 -Version 0.9.1                 # prepare v0.9.1; prints the commands to publish it
  tools/release.ps1 -Version 0.9.1 -Prerelease     # the same, as a GitHub pre-release (beta)
  tools/release.ps1 -Version 0.9.1 -Publish        # and publish: commit, push, gh release create
  tools/release.ps1 -NoBump                        # rebuild and check the current version only

Steps (see docs/development.md, Releasing):
 1. Checks the working tree is clean, the new version is later than the current one, and the
    release keystore is set up as the build reads it (cb2.storeFile, cb2.storePassword,
    cb2.keyAlias and cb2.keyPassword in local.properties, else the CB2_* environment variables):
    the file exists, opens with its password, and its key has the release certificate.
 2. Raises versionCode by one and sets versionName in app/build.gradle.kts (not with -NoBump).
 3. Runs the unit tests (gradlew testDebugUnitTest) and the page-script tests (node
    tools/test-pages.mjs, when Node is installed).
 4. Builds the release (gradlew assembleRelease) and checks the APK: its package, versionCode and
    versionName, and that it is signed with the release key alone (certificate SHA-256
    8b:f1:b4:09...9e:a9:a3). Without the release keystore the build is signed with the debug key
    and this step stops.
 5. Copies the APK and R8's mapping to build/release/v<tag>/ under the names the app and the docs
    expect (commercial-break-break-v<tag>.apk, mapping-v<tag>.txt).
 6. Prints the git and gh commands that publish it. Nothing is committed, pushed or published
    unless -Publish is given; then it commits the version change, pushes the branch and creates
    the GitHub release (tag v<tag>, on that commit) with both files attached.

If a step fails, the version change is undone. Run it from anywhere; it works in the repo it is in.
Release notes: -Notes <file> (Markdown), else gh asks for them (or use --generate-notes).
#>
param(
    # The new versionName, as two or three numbers (0.9 or 0.9.1); the tag is always three (v0.9.0).
    [string] $Version,
    # Publish it as a GitHub pre-release (the beta channel: /releases/latest, which the app's
    # update check reads, skips pre-releases).
    [switch] $Prerelease,
    # Commit the version change, push the current branch and create the GitHub release.
    [switch] $Publish,
    # Leave the version as it is: rebuild and check the current one.
    [switch] $NoBump,
    # Release notes (a Markdown file) for gh release create.
    [string] $Notes
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

# The release certificate's SHA-256 (docs/development.md, Signing). Every release is signed with it.
$ReleaseCert = '8bf1b4095e4fa98f1930c6786a1559b192737b8784a5576d8bd0f084929ea9a3'
$Package = 'com.commercialbreakbreak.app'

$repo = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $repo 'app\build.gradle.kts'
$gradlew = Join-Path $repo $(if ($IsWindows -or $env:OS -eq 'Windows_NT') { 'gradlew.bat' } else { 'gradlew' })

function Step([string] $text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Fail([string] $text) { throw "release: $text" }

function Run([string] $exe, [string[]] $arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { Fail "$(Split-Path -Leaf $exe) $($arguments -join ' ') failed (exit $LASTEXITCODE)" }
}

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
    Fail 'no Android SDK found (sdk.dir in local.properties, or ANDROID_HOME)'
}

function BuildTool([string] $name) {
    $dir = Get-ChildItem (Join-Path (Sdk) 'build-tools') -Directory |
        Sort-Object { [version]($_.Name -replace '[^0-9.].*$', '') } | Select-Object -Last 1
    if (-not $dir) { Fail 'no build-tools in the Android SDK' }
    foreach ($candidate in @("$name.bat", "$name.exe", $name)) {
        $path = Join-Path $dir.FullName $candidate
        if (Test-Path $path) { return $path }
    }
    Fail "no $name in $($dir.FullName)"
}

# A release signing setting as the build reads it (app/build.gradle.kts, releaseSigning):
# cb2.<name> in local.properties, else the CB2_<NAME> environment variable.
function Signing([string] $name) {
    $props = Join-Path $repo 'local.properties'
    if (Test-Path $props) {
        $line = Get-Content $props | Where-Object { $_ -match "^\s*cb2\.$name\s*[=:]" } | Select-Object -First 1
        if ($line) { return ($line -replace "^\s*cb2\.$name\s*[=:]\s*", '' -replace '\\:', ':' -replace '\\\\', '\').Trim() }
    }
    $envName = 'CB2_' + ($name -creplace '([A-Z])', '_$1').ToUpper()
    return [Environment]::GetEnvironmentVariable($envName)
}

# Before building: the release keystore the build will use exists, opens with its passwords, and
# holds the release certificate. Otherwise the build would quietly sign with the debug key.
function CheckSigning {
    $settings = @{}
    foreach ($name in 'storeFile', 'storePassword', 'keyAlias', 'keyPassword') {
        $settings[$name] = Signing $name
        if (-not $settings[$name]) { Fail "no cb2.$name in local.properties (or CB2_* variable): see docs/development.md, Signing" }
    }
    $store = $settings.storeFile
    if (-not [IO.Path]::IsPathRooted($store)) { $store = Join-Path $repo "app\$store" } # file() in app/build.gradle.kts
    if (-not (Test-Path $store)) { Fail "the release keystore isn't at $store (cb2.storeFile)" }
    $keytool = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\keytool.exe'))) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
    # The password goes to keytool in an environment variable, not on its command line.
    $env:CB2_RELEASE_CHECK_PASS = $settings.storePassword
    try {
        $listing = & $keytool -list -v -keystore $store -alias $settings.keyAlias -storepass:env CB2_RELEASE_CHECK_PASS 2>&1
        $ok = $LASTEXITCODE -eq 0
    } finally {
        Remove-Item Env:CB2_RELEASE_CHECK_PASS
    }
    if (-not $ok) { Fail "keytool couldn't open $store with cb2.storePassword and cb2.keyAlias:`n$($listing -join "`n")" }
    $digest = ($listing | Select-String 'SHA256:\s*([0-9A-F:]+)' | Select-Object -First 1).Matches[0].Groups[1].Value.Replace(':', '').ToLower()
    if ($digest -ne $ReleaseCert) { Fail "the key '$($settings.keyAlias)' in $store isn't the release key (its certificate's SHA-256 is $digest)" }
    Write-Host "release keystore: $store (alias $($settings.keyAlias), the release certificate)"
}

function Numbers([string] $v) {
    $parts = $v.TrimStart('v').Split('.')
    if ($parts.Count -lt 2 -or $parts.Count -gt 3 -or ($parts | Where-Object { $_ -notmatch '^\d+$' })) { return $null }
    $n = @($parts | ForEach-Object { [int]$_ })
    while ($n.Count -lt 3) { $n += 0 }
    return , $n
}

function Later([int[]] $a, [int[]] $b) {
    for ($i = 0; $i -lt 3; $i++) { if ($a[$i] -ne $b[$i]) { return $a[$i] -gt $b[$i] } }
    return $false
}

# ---- 1. Checks -------------------------------------------------------------------------------

Push-Location $repo
$original = Get-Content -Raw $gradleFile
$bumped = $false
try {
    Step 'Checking'
    $dirty = git status --porcelain
    if ($LASTEXITCODE -ne 0) { Fail 'not a git repository' }
    if ($dirty) { Fail "the working tree has changes; commit or set them aside first:`n$($dirty -join "`n")" }
    CheckSigning

    $code = [int]([regex]::Match($original, '(?m)^\s*versionCode\s*=\s*(\d+)').Groups[1].Value)
    $name = [regex]::Match($original, '(?m)^\s*versionName\s*=\s*"([^"]+)"').Groups[1].Value
    if (-not $code -or -not $name) { Fail "couldn't read versionCode and versionName from $gradleFile" }
    Write-Host "current: versionName $name, versionCode $code"

    if ($NoBump) {
        if ($Version -and $Version -ne $name) { Fail "-NoBump builds the current version ($name), not $Version" }
        $Version = $name
    } else {
        if (-not $Version) { Fail 'give the new version: -Version 0.9.1 (or -NoBump to rebuild this one)' }
        $new = Numbers $Version
        if (-not $new) { Fail "-Version must be two or three numbers (0.9 or 0.9.1), not '$Version'" }
        $now = Numbers $name
        if ($now -and -not (Later $new $now)) { Fail "$Version isn't later than the current ${name}: the app only offers later versions" }
        $code++
    }
    $tagNumbers = Numbers $Version
    if (-not $tagNumbers) { Fail "versionName '$Version' isn't two or three numbers" }
    $tag = 'v' + ($tagNumbers -join '.')
    Write-Host "release:  versionName $Version, versionCode $code, tag $tag"
    # A released version can be rebuilt (-NoBump) but not released again.
    $remoteTag = git ls-remote --tags origin "refs/tags/$tag" 2>$null
    if ($LASTEXITCODE -ne 0) { Write-Warning "couldn't ask origin for its tags; checking local tags only" }
    if ((git tag --list $tag) -or $remoteTag) {
        if (-not $NoBump) { Fail "tag $tag already exists" }
        if ($Publish) { Fail "$tag is already released; -NoBump -Publish would release it again" }
        Write-Warning "$tag is already released: this only rebuilds and checks it"
    }

    # ---- 2. Version --------------------------------------------------------------------------

    if (-not $NoBump) {
        Step "Setting versionCode $code, versionName $Version"
        $text = $original -replace '(?m)^(\s*versionCode\s*=\s*)\d+', "`${1}$code"
        $text = $text -replace '(?m)^(\s*versionName\s*=\s*)"[^"]+"', "`${1}`"$Version`""
        [IO.File]::WriteAllText($gradleFile, $text)
        $bumped = $true
    }

    # ---- 3. Tests ----------------------------------------------------------------------------

    Step 'Unit tests'
    Run $gradlew @('-q', 'testDebugUnitTest')
    Write-Host 'unit tests passed'
    if (Get-Command node -ErrorAction SilentlyContinue) {
        Step 'Page-script tests'
        Run 'node' @((Join-Path $repo 'tools\test-pages.mjs'))
    } else {
        Write-Warning 'Node not installed: page-script tests (tools/test-pages.mjs) skipped'
    }

    # ---- 4. Build and check ------------------------------------------------------------------

    Step 'Building the release'
    Run $gradlew @('-q', 'assembleRelease')
    $apk = Join-Path $repo 'app\build\outputs\apk\release\app-release.apk'
    $mapping = Join-Path $repo 'app\build\outputs\mapping\release\mapping.txt'
    if (-not (Test-Path $apk)) { Fail "no APK at $apk" }
    if (-not (Test-Path $mapping)) { Fail "no R8 mapping at $mapping" }

    Step 'Checking the APK'
    $badging = & (BuildTool 'aapt2') dump badging $apk | Select-Object -First 1
    $expected = "package: name='$Package' versionCode='$code' versionName='$Version'"
    if (-not $badging.StartsWith($expected)) { Fail "the APK says`n  $badging`nnot`n  $expected" }
    Write-Host $expected

    $certs = & (BuildTool 'apksigner') verify --print-certs $apk
    if ($LASTEXITCODE -ne 0) { Fail "apksigner couldn't verify the APK:`n$($certs -join "`n")" }
    $digests = @($certs | Select-String 'certificate SHA-256 digest: ([0-9a-f]+)' | ForEach-Object { $_.Matches[0].Groups[1].Value })
    if ($digests.Count -ne 1 -or $digests[0] -ne $ReleaseCert) {
        Fail ("the APK isn't signed with the release key alone. Its certificates: $($digests -join ', '). " +
            'Set cb2.storeFile and the passwords in local.properties (docs/development.md, Signing).')
    }
    Write-Host "signed with the release key ($($ReleaseCert.Substring(0, 8))...$($ReleaseCert.Substring(56)))"

    # ---- 5. Files ----------------------------------------------------------------------------

    $out = Join-Path $repo "build\release\$tag"
    New-Item -ItemType Directory -Force $out | Out-Null
    $apkOut = Join-Path $out "commercial-break-break-$tag.apk"
    $mappingOut = Join-Path $out "mapping-$tag.txt"
    Copy-Item $apk $apkOut -Force
    Copy-Item $mapping $mappingOut -Force
    $sha = (Get-FileHash $apkOut -Algorithm SHA256).Hash.ToLower()
    Step 'Release files'
    Write-Host $apkOut
    Write-Host $mappingOut
    Write-Host "APK SHA-256: $sha"

    # ---- 6. Publish --------------------------------------------------------------------------

    $releaseArgs = @('release', 'create', $tag, $apkOut, $mappingOut, '--title', $tag)
    if ($Prerelease) { $releaseArgs += '--prerelease' }
    if ($Notes) { $releaseArgs += @('--notes-file', (Resolve-Path $Notes).Path) }
    $quoted = ($releaseArgs | ForEach-Object { if ($_ -match '[\s"]') { "`"$_`"" } else { $_ } }) -join ' '
    $branch = (git rev-parse --abbrev-ref HEAD).Trim()

    if (-not $Publish) {
        Step 'To publish'
        if (-not $NoBump) {
            Write-Host "git commit -am `"Release $tag`""
        }
        Write-Host "git push origin $branch"
        Write-Host "gh $quoted --target $branch"
        Write-Host "`n(Nothing was committed, pushed or published.$(if (-not $NoBump) { ' The version change is in app/build.gradle.kts.' }))"
        $bumped = $false # keep it: the release is ready to commit
        return
    }

    Step "Publishing $tag"
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { Fail 'gh (GitHub CLI) is not installed' }
    if (-not $NoBump) {
        Run 'git' @('commit', '-q', '-am', "Release $tag")
    }
    $bumped = $false
    Run 'git' @('push', 'origin', $branch)
    $commit = (git rev-parse HEAD).Trim()
    Run 'gh' ($releaseArgs + @('--target', $commit))
    Write-Host "published $tag ($commit)"
} catch {
    if ($bumped) {
        [IO.File]::WriteAllText($gradleFile, $original)
        Write-Host 'the version change was undone' -ForegroundColor Yellow
    }
    throw
} finally {
    Pop-Location
}
