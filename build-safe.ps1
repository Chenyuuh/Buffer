# Buffer - build helper that survives a non-ASCII project path.
#
# Why this exists:
#   The javac worker JVM cannot start when the project path contains
#   non-ASCII characters (it fails with
#   "ClassNotFoundException: worker.org.gradle.process.internal.worker.GradleWorkerMain").
#   The project lives in "D:\DSH本地工作区\时间管理软件", so we create a
#   directory junction with a pure ASCII path under %LOCALAPPDATA% and run
#   the real build script through it. A junction is not a copy: the files
#   are the same files, only the path spelling is ASCII.
#
# Usage:
#   Double-click build.bat, or run this file directly.

$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

function Test-AsciiPath([string]$path) {
    if ([string]::IsNullOrEmpty($path)) { return $true }
    foreach ($ch in $path.ToCharArray()) {
        if ([int]$ch -gt 127) { return $false }
    }
    return $true
}

$realRoot = $PSScriptRoot
$linkRoot = Join-Path $env:LOCALAPPDATA 'buffer-work'
$buildRoot = $realRoot

if (-not (Test-AsciiPath $realRoot)) {
    Write-Host ''
    Write-Host 'Project path contains non-ASCII characters - using an ASCII junction.' -ForegroundColor Yellow
    Write-Host ('  real : ' + $realRoot)
    Write-Host ('  link : ' + $linkRoot)

    # Recreate the junction every run: cheap, and it self-heals if the old
    # target moved. 'rmdir' removes only the junction, never the real files.
    if (Test-Path -LiteralPath $linkRoot) {
        cmd /c rmdir "$linkRoot" | Out-Null
    }
    $made = $false
    try {
        New-Item -ItemType Junction -Path $linkRoot -Target $realRoot -ErrorAction Stop | Out-Null
        $made = $true
    } catch {
        # Some locked-down profiles refuse writes to %LOCALAPPDATA%, but always
        # allow the temp directory. Same trick, different home.
        $altLink = Join-Path $env:TEMP 'buffer-work'
        try {
            if (Test-Path -LiteralPath $altLink) { cmd /c rmdir "$altLink" | Out-Null }
            New-Item -ItemType Junction -Path $altLink -Target $realRoot -ErrorAction Stop | Out-Null
            $linkRoot = $altLink
            $made = $true
        } catch { $made = $false }
    }

    if (-not $made) {
        Write-Host ''
        Write-Host 'Could not create a junction. Run this once in an admin PowerShell:' -ForegroundColor Red
        Write-Host ('  mklink /J "' + $linkRoot + '" "' + $realRoot + '"')
        exit 1
    }
    $buildRoot = $linkRoot
}

$buildScript = Join-Path $buildRoot 'build-apk.ps1'
if (-not (Test-Path -LiteralPath $buildScript)) {
    Write-Host ('build-apk.ps1 not found at ' + $buildScript) -ForegroundColor Red
    exit 1
}

$psExe = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
& $psExe -NoProfile -ExecutionPolicy Bypass -File $buildScript
$code = $LASTEXITCODE

if ($code -ne 0) {
    Write-Host ''
    Write-Host ('Build failed (exit ' + $code + '). Logs: ' + (Join-Path $buildRoot 'logs')) -ForegroundColor Red
    exit $code
}

# On success: put a copy on the Desktop so it can be transferred to the phone.
$apk = Join-Path $buildRoot 'android\app\build\outputs\apk\debug\app-debug.apk'
if (-not (Test-Path -LiteralPath $apk)) {
    Write-Host ('Build reported success but the APK is missing: ' + $apk) -ForegroundColor Red
    exit 1
}

$version = '1.0.0'
$versionFile = Join-Path $buildRoot 'android\version.properties'
if (Test-Path -LiteralPath $versionFile) {
    foreach ($line in (Get-Content -LiteralPath $versionFile)) {
        if ($line -match '^\s*APP_VERSION_NAME\s*=\s*(.+?)\s*$') { $version = $Matches[1] }
    }
}

$desktop = [Environment]::GetFolderPath('Desktop')
$dest = Join-Path $desktop ('Buffer-' + $version + '.apk')
$copied = $true
try {
    Copy-Item -LiteralPath $apk -Destination $dest -Force
} catch {
    $copied = $false
}

$sizeMb = [math]::Round((Get-Item -LiteralPath $apk).Length / 1MB, 2)
Write-Host ''
Write-Host ('BUILD OK   ' + $sizeMb + ' MB') -ForegroundColor Green
Write-Host ('  apk     : ' + $apk)
if ($copied) {
    Write-Host ('  desktop : ' + $dest) -ForegroundColor Green
    Write-Host ''
    Write-Host 'Next: transfer that file to the phone and install it. Installing a newer'
    Write-Host 'build over an older one keeps all data (same applicationId + same key).'
} else {
    Write-Host '  desktop : copy failed - grab the apk above, or run tools\export-apk.bat' -ForegroundColor Yellow
}
exit 0
