param(
    [Parameter(Position = 0)] [string] $Command = 'help',
    [Parameter(Position = 1)] [string] $Name,
    [Parameter(Position = 2)] [string] $Value,
    [string] $Message = '',
    [string] $KeyDir = (Join-Path $HOME 'keys\commercial-break-break'),
    [string] $File,
    [string] $Repo = 'sirkuttin/commercial-break-break',
    [string] $Branch = 'config',
    [switch] $Published
)
# Edits, signs and publishes the app's remote config (see docs/development.md, "Remote config").
# PowerShell 7 (.NET's ECDsa); publishing also needs the GitHub CLI (gh), signed in.
#
# The config is data only: settings forced off, a minimum app version, and a few named strings
# (user agents, endpoints, Paramount+'s and Pluto's identity strings). The app never runs anything
# from it. It is a JSON payload signed with ECDSA P-256 / SHA-256; the app has the public key built in
# (RemoteConfig.KEYS) and ignores a config whose signature doesn't check out.
#
# Files, all in -KeyDir (outside the repo; never commit them):
#   config-signing-key.pem  the private key (made once by new-key; back it up with the release key)
#   config.json             the config being edited (the payload, plain JSON)
#   cb2-config.json         the signed file, as published
#
# Commands:
#   new-key                 make the signing key pair (once); prints the line for RemoteConfig.KEYS
#   pull                    fetch the published config, check its signature, and make it config.json
#   show                    print config.json
#   off <id> [-Message m]   force a setting off: a mod id (pluto.nativePlayer), one service's
#                           (pluto|pluto.nativePlayer) or one option (youtube.sponsorblock.intro)
#   on <id>                 lift a force-off
#   min <version> [-Message m]   ask every older version to update ("min none" to stop)
#   set <key> <value>       set a data value (see $Values below); unset <key> removes it
#   sign                    check config.json, raise its serial and sign it into cb2-config.json
#   verify [-File f] [-Published]   check a signed file (default: cb2-config.json), or the live one
#   publish                 sign (serial above the live one's) and upload to the config branch
#
# Example: turn Pluto's HD player off for everyone, with a note in its Settings row:
#   tools\config.ps1 pull
#   tools\config.ps1 off pluto.nativePlayer -Message "Pluto changed something. Back soon."
#   tools\config.ps1 publish

$ErrorActionPreference = 'Stop'
$Format = 'cb2-config-1'
$App = 'commercial-break-break'
$KeyFile = Join-Path $KeyDir 'config-signing-key.pem'
$EditFile = Join-Path $KeyDir 'config.json'
$SignedFile = Join-Path $KeyDir 'cb2-config.json'
$Path = 'cb2-config.json'
$RawUrl = "https://raw.githubusercontent.com/$Repo/$Branch/$Path"

# The data values the app knows, and what each must look like (kept in step with RemoteConfig.VALUES;
# the app drops a value that doesn't match, and ignores names it doesn't know).
$Ua = '^[\x20-\x7E]{1,512}$'
$Values = [ordered]@{
    'ua.youtube'           = $Ua                                  # YouTube's TV page (Service.kt)
    'ua.pluto'             = $Ua                                  # Pluto TV's TV page
    'ua.paramount'         = $Ua                                  # Paramount+'s TV page
    'paramount.appUserAgent' = $Ua                                # Paramount+ apps API requests
    'paramount.api'        = '^https://([a-z0-9-]+\.)*paramountplus\.com(/[\x21-\x7E]*)?$'
    'paramount.platform'   = '^[a-z0-9_-]{1,32}$'                 # androidtv
    'paramount.salt'       = '^[0-9a-fA-F]{64}$'                  # the app token's AES-256 key
    'paramount.prefix'     = '^[\x20-\x7E]{1,64}$'
    'paramount.secret'     = '^[\x20-\x7E]{1,64}$'
    'pluto.appName'        = '^[a-z0-9_-]{1,32}$'                 # androidtv
    'pluto.stitcher'       = '^https://([a-z0-9-]+\.)*pluto\.tv(/[\x21-\x7E]*)?$'
    'reportRelay'          = '^(https://[\x21-\x7E]{1,500})?$'    # Report a problem's relay; empty: off
}
$IdPattern = '^[A-Za-z0-9_.|-]{1,100}$'

function Fail([string] $text) { Write-Host $text -ForegroundColor Red; exit 1 }

function Utf8 { [System.Text.UTF8Encoding]::new($false) }

function Load-Key {
    if (-not (Test-Path $KeyFile)) { Fail "No signing key at $KeyFile (tools\config.ps1 new-key makes one)." }
    $ec = [System.Security.Cryptography.ECDsa]::Create()
    $ec.ImportFromPem((Get-Content $KeyFile -Raw))
    $ec
}

function Key-Id([byte[]] $spki) {
    $hash = [System.Security.Cryptography.SHA256]::HashData($spki)
    -join ($hash[0..3] | ForEach-Object { $_.ToString('x2') })
}

function New-Payload {
    [ordered]@{ app = $App; serial = 0; issued = ''; minVersion = $null; off = [ordered]@{}; values = [ordered]@{} }
}

function Read-Edit {
    if (-not (Test-Path $EditFile)) { Fail "No $EditFile yet: tools\config.ps1 pull (or set/off to start an empty one)." }
    Get-Content $EditFile -Raw | ConvertFrom-Json -AsHashtable
}

function Read-EditOrNew { if (Test-Path $EditFile) { Read-Edit } else { New-Payload } }

function Write-Edit($config, [switch] $Quiet) {
    New-Item -ItemType Directory -Force $KeyDir | Out-Null
    [System.IO.File]::WriteAllText($EditFile, ($config | ConvertTo-Json -Depth 6), (Utf8))
    if (-not $Quiet) { Write-Host "Saved $EditFile (not published yet: tools\config.ps1 publish)." }
}

function Check-Config($config) {
    $problems = @()
    if ($config.app -ne $App) { $problems += "app must be '$App'" }
    foreach ($id in @($config.off.Keys)) {
        if ($id -notmatch $IdPattern) { $problems += "off: '$id' isn't a setting id" }
        if ($config.off[$id] -isnot [string]) { $problems += "off: '$id' needs a message (may be empty)" }
    }
    foreach ($key in @($config.values.Keys)) {
        $v = $config.values[$key]
        if (-not $Values.Contains($key)) { Write-Host "Warning: values.$key isn't a name the app knows; it will be ignored." -ForegroundColor Yellow }
        elseif ($v -isnot [string] -or $v -cnotmatch $Values[$key]) { $problems += "values.${key}: not a valid value" }
    }
    if ($config.minVersion) {
        if ($config.minVersion.version -notmatch '^\d+(\.\d+)*$') { $problems += 'minVersion.version must be like 0.9.0' }
    }
    if ($problems) { Fail ("config.json has problems:`n  " + ($problems -join "`n  ")) }
}

# The signed file: the payload's exact bytes (base64) and their signature, so nothing depends on how
# JSON is written.
function Sign-Config($config) {
    Check-Config $config
    $ec = Load-Key
    $payload = (Utf8).GetBytes(($config | ConvertTo-Json -Depth 6 -Compress))
    $signature = $ec.SignData($payload, [System.Security.Cryptography.HashAlgorithmName]::SHA256,
        [System.Security.Cryptography.DSASignatureFormat]::Rfc3279DerSequence)
    $envelope = [ordered]@{
        format = $Format
        key = Key-Id $ec.ExportSubjectPublicKeyInfo()
        payload = [Convert]::ToBase64String($payload)
        signature = [Convert]::ToBase64String($signature)
    }
    $text = $envelope | ConvertTo-Json -Compress
    [System.IO.File]::WriteAllText($SignedFile, $text, (Utf8))
    $text
}

# Checks a signed file against the public key of the local private key; returns the payload.
function Verify-Text([string] $text) {
    $envelope = $text | ConvertFrom-Json -AsHashtable
    if ($envelope.format -ne $Format) { Fail "Not a $Format file." }
    $ec = Load-Key
    $id = Key-Id $ec.ExportSubjectPublicKeyInfo()
    if ($envelope.key -ne $id) { Fail "Signed with key '$($envelope.key)', not this key ('$id')." }
    $payload = [Convert]::FromBase64String($envelope.payload)
    $ok = $ec.VerifyData($payload, [Convert]::FromBase64String($envelope.signature),
        [System.Security.Cryptography.HashAlgorithmName]::SHA256,
        [System.Security.Cryptography.DSASignatureFormat]::Rfc3279DerSequence)
    if (-not $ok) { Fail 'The signature does not match: the app would ignore this file.' }
    (Utf8).GetString($payload) | ConvertFrom-Json -AsHashtable
}

function Gh-Json([string] $method, [string] $endpoint, $body) {
    $tmp = New-TemporaryFile
    try {
        [System.IO.File]::WriteAllText($tmp, ($body | ConvertTo-Json -Depth 6 -Compress), (Utf8))
        $out = gh api -X $method "repos/$Repo/$endpoint" --input $tmp
        if ($LASTEXITCODE -ne 0) { Fail "gh api $method $endpoint failed." }
        $out | ConvertFrom-Json -AsHashtable
    } finally { Remove-Item $tmp }
}

# The live file, read through the API (raw.githubusercontent.com caches for a few minutes); null if
# the branch or file doesn't exist yet.
function Published-Text {
    $out = gh api "repos/$Repo/contents/${Path}?ref=$Branch" --jq .content 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $out) { return $null }
    (Utf8).GetString([Convert]::FromBase64String(($out -join '')))
}

$BranchReadme = @"
# Commercial Break² remote config

This branch holds only the app's signed remote config, ``$Path``. The app reads it from
$RawUrl
once a day, with its update check, and ignores it unless its signature checks out with the public key
built into the app. It is data only (settings forced off, a minimum version, a few strings); it never
carries code.

Don't edit it here: use ``tools/config.ps1`` on main (see docs/development.md, "Remote config").
"@

function Publish([string] $text) {
    $author = @{ name = 'sirkuttin'; email = '907051+sirkuttin@users.noreply.github.com' }
    $blob = Gh-Json POST 'git/blobs' @{ content = [Convert]::ToBase64String((Utf8).GetBytes($text)); encoding = 'base64' }
    $head = gh api "repos/$Repo/git/ref/heads/$Branch" --jq .object.sha 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $head) {
        # First publish: a branch with no history shared with main.
        $readme = Gh-Json POST 'git/blobs' @{ content = [Convert]::ToBase64String((Utf8).GetBytes($BranchReadme)); encoding = 'base64' }
        $tree = Gh-Json POST 'git/trees' @{ tree = @(
            @{ path = $Path; mode = '100644'; type = 'blob'; sha = $blob.sha },
            @{ path = 'README.md'; mode = '100644'; type = 'blob'; sha = $readme.sha }) }
        $commit = Gh-Json POST 'git/commits' @{ message = 'Remote config'; tree = $tree.sha; parents = @(); author = $author; committer = $author }
        Gh-Json POST 'git/refs' @{ ref = "refs/heads/$Branch"; sha = $commit.sha } | Out-Null
    } else {
        $base = (gh api "repos/$Repo/git/commits/$head" --jq .tree.sha)
        $tree = Gh-Json POST 'git/trees' @{ base_tree = $base; tree = @(@{ path = $Path; mode = '100644'; type = 'blob'; sha = $blob.sha }) }
        $commit = Gh-Json POST 'git/commits' @{ message = 'Remote config'; tree = $tree.sha; parents = @($head); author = $author; committer = $author }
        Gh-Json PATCH "git/refs/heads/$Branch" @{ sha = $commit.sha; force = $false } | Out-Null
    }
    Write-Host "Published to $Repo, branch $Branch ($($commit.sha.Substring(0, 7)))."
    Write-Host "Live at $RawUrl (GitHub's cache may take a few minutes); apps pick it up with their next daily check or Check for updates."
}

switch ($Command) {
    'new-key' {
        if (Test-Path $KeyFile) { Fail "$KeyFile already exists; a new key needs an app release with its public key." }
        New-Item -ItemType Directory -Force $KeyDir | Out-Null
        $ec = [System.Security.Cryptography.ECDsa]::Create([System.Security.Cryptography.ECCurve+NamedCurves]::nistP256)
        [System.IO.File]::WriteAllText($KeyFile, $ec.ExportPkcs8PrivateKeyPem(), (Utf8))
        $spki = $ec.ExportSubjectPublicKeyInfo()
        Write-Host "Private key: $KeyFile (keep it outside the repo; back it up with the release key)."
        Write-Host 'For RemoteConfig.KEYS:'
        Write-Host "    `"$(Key-Id $spki)`" to `"$([Convert]::ToBase64String($spki))`","
    }
    'pull' {
        $text = Published-Text
        if (-not $text) { $text = (Invoke-WebRequest $RawUrl -UseBasicParsing).Content }
        $config = Verify-Text $text
        Write-Edit $config
        Write-Host "Serial $($config.serial), issued $($config.issued)."
    }
    'show' { Get-Content $EditFile -Raw }
    'off' {
        if ($Name -notmatch $IdPattern) { Fail 'off <setting id> [-Message text]' }
        $config = Read-EditOrNew
        $config.off[$Name] = $Message
        Write-Edit $config
    }
    'on' {
        $config = Read-Edit
        $config.off.Remove($Name)
        Write-Edit $config
    }
    'min' {
        $config = Read-EditOrNew
        if ($Name -eq 'none') { $config.minVersion = $null }
        elseif ($Name -match '^\d+(\.\d+)*$') { $config.minVersion = [ordered]@{ version = $Name; message = $Message } }
        else { Fail 'min <version>|none [-Message text]' }
        Write-Edit $config
    }
    'set' {
        if (-not $Values.Contains($Name)) { Fail "Unknown value name '$Name'. Known: $($Values.Keys -join ', ')" }
        if ($Value -cnotmatch $Values[$Name]) { Fail "Not a valid value for $Name." }
        $config = Read-EditOrNew
        $config.values[$Name] = $Value
        Write-Edit $config
    }
    'unset' {
        $config = Read-Edit
        $config.values.Remove($Name)
        Write-Edit $config
    }
    'sign' {
        $config = Read-Edit
        $config.serial = [long]$config.serial + 1
        $config.issued = [DateTime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ssZ')
        Sign-Config $config | Out-Null
        Write-Edit $config
        Write-Host "Signed serial $($config.serial) into $SignedFile."
    }
    'verify' {
        $text = if ($Published) { Published-Text } else { Get-Content ($File ? $File : $SignedFile) -Raw }
        if (-not $text) { Fail 'Nothing published yet.' }
        $config = Verify-Text $text
        Write-Host 'Signature OK.' -ForegroundColor Green
        $config | ConvertTo-Json -Depth 6
    }
    'publish' {
        $config = Read-Edit
        $live = Published-Text
        $liveSerial = if ($live) { [long](Verify-Text $live).serial } else { 0 }
        # The app refuses a config older than the one it has: always go above the live one.
        $config.serial = [Math]::Max([long]$config.serial, $liveSerial) + 1
        $config.issued = [DateTime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ssZ')
        $text = Sign-Config $config
        Verify-Text $text | Out-Null
        Write-Edit $config -Quiet
        Publish $text
    }
    default {
        Get-Content $PSCommandPath | Select-Object -Skip 11 | ForEach-Object -Begin { $on = $true } -Process {
            if ($on -and $_ -like '#*') { $_ -replace '^# ?', '' } else { $on = $false }
        }
    }
}
