# Buffer - generate version.json for the in-app updater.
#
# The app fetches this one JSON, compares versionCode with its own
# BuildConfig.VERSION_CODE, then downloads and verifies the APK. Every field
# here is what the phone actually enforces, so the APK and the numbers must
# come from the same build.
#
# ASCII only on purpose (Windows PowerShell 5.1 reads BOM-less files as ANSI).
# Output is UTF-8 WITHOUT BOM - org.json on the phone rejects a leading BOM.
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File tools\make-update-manifest.ps1 `
#     -Apk dist\Buffer-4.0.3.apk -VersionName 4.0.3 -VersionCode 45 `
#     -ApkUrl https://github.com/Chenyuuh/Buffer/releases/download/v4.0.3/Buffer-4.0.3.apk `
#     -Notes "water level recolors on manual edit","fix date being covered"

param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [Parameter(Mandatory = $true)][string]$VersionName,
    [Parameter(Mandatory = $true)][int]$VersionCode,
    [Parameter(Mandatory = $true)][string]$ApkUrl,
    [int]$MinSupportedCode = 1,
    [string[]]$Notes = @(),
    [string]$Out = 'version.json',
    [string]$Channel = 'android-debug',
    [string]$ReleaseUrl = ''
)

$ErrorActionPreference = 'Stop'

function Fail([string]$message) {
    Write-Host ''
    Write-Host ('[FAILED] ' + $message)
    Write-Host ''
    exit 1
}

Write-Host ''
Write-Host '=================================================='
Write-Host ' Buffer - build the update manifest'
Write-Host '=================================================='

# --- inputs -------------------------------------------------------------
if (-not (Test-Path -LiteralPath $Apk -PathType Leaf)) {
    Fail ('APK not found: ' + $Apk)
}
if ($VersionName -notmatch '^\d+\.\d+\.\d+$') {
    Fail ('VersionName must look like 4.0.3, got: ' + $VersionName)
}
if ($VersionCode -lt 1) {
    Fail ('VersionCode must be >= 1, got: ' + $VersionCode)
}
if ($MinSupportedCode -lt 1) {
    Fail ('MinSupportedCode must be >= 1, got: ' + $MinSupportedCode)
}
# http:// would let anyone on the network swap the APK mid-download.
if ($ApkUrl -notmatch '^https://') {
    Fail ('ApkUrl must be https://, got: ' + $ApkUrl)
}

$apkItem = Get-Item -LiteralPath $Apk
$size = [int64]$apkItem.Length
$sha = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()

if ($sha.Length -ne 64) {
    Fail 'SHA-256 came back malformed.'
}

# --- json ---------------------------------------------------------------
# A GitHub release asset URL can be trimmed back to the release page; any
# other host cannot be guessed, so the caller passes -ReleaseUrl there.
$release = $ReleaseUrl
if ([string]::IsNullOrEmpty($release)) {
    $release = $ApkUrl -replace '/download/[^/]+/[^/]+$', ''
    if ($release -eq $ApkUrl) { $release = '' }
}

# "a","b" binds as a real array only when called from PowerShell; cmd.exe and
# `-File` flatten it into one string, so ';' splits too. Both reach the phone
# as a plain JSON array either way.
$noteList = @()
foreach ($raw in @($Notes)) {
    foreach ($part in ($raw -split ';')) {
        $note = $part.Trim()
        if ($note.Length -gt 0) { $noteList += $note }
    }
}

# [ordered] keeps the field order stable so the file diffs cleanly between
# releases; org.json does not care, humans do.
$manifest = [ordered]@{
    channel          = $Channel
    versionCode      = [int]$VersionCode
    versionName      = $VersionName
    minSupportedCode = [int]$MinSupportedCode
    apkUrl           = $ApkUrl
    sha256           = $sha
    sizeBytes        = $size
    notes            = @($noteList)
    releaseUrl       = $release
}

$json = ($manifest | ConvertTo-Json -Depth 4) -replace "`r`n", "`n"

$outPath = $Out
if (-not [System.IO.Path]::IsPathRooted($outPath)) {
    $outPath = Join-Path (Get-Location).Path $outPath
}

# UTF8Encoding($false) = no BOM. ConvertTo-Json's own CRLF is normalised to LF
# above, so the file stays identical to the rest of the repo.
$utf8 = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($outPath, $json + "`n", $utf8)

Write-Host (' APK       : ' + $apkItem.FullName)
Write-Host (' Size      : ' + $size + ' bytes')
Write-Host (' SHA-256   : ' + $sha)
Write-Host (' Version   : ' + $VersionName + ' (' + $VersionCode + ')')
Write-Host (' Min code  : ' + $MinSupportedCode)
Write-Host (' Channel   : ' + $Channel)
Write-Host (' Notes     : ' + $noteList.Count + ' item(s)')
Write-Host (' Written   : ' + $outPath)
Write-Host ''
Write-Host 'Upload the APK and this JSON as release assets, keep the URL in the'
Write-Host 'script identical to the asset URL, then let the phone pull it.'
Write-Host ''
