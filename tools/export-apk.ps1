# Buffer - copy the built debug APK onto the Desktop, ready to send to a phone.
#
# The APK itself is built inside the workspace (java.exe is not allowed to write
# anywhere else on this machine), but plain PowerShell can copy it out, so this
# script does the last step: <workspace>\android\app\build\outputs\apk\debug\
# app-debug.apk  ->  %USERPROFILE%\Desktop\Buffer-1.0.0.apk
#
# ASCII only on purpose.

$ErrorActionPreference = 'Stop'

$root    = $PSScriptRoot | Split-Path -Parent
$apk     = Join-Path $root 'android\app\build\outputs\apk\debug\app-debug.apk'
$version = '1.0.0'
$verFile = Join-Path $root 'android\version.properties'
if (Test-Path $verFile) {
    $line = Select-String -Path $verFile -Pattern '^APP_VERSION_NAME=(.+)$' | Select-Object -First 1
    if ($line) { $version = $line.Matches[0].Groups[1].Value.Trim() }
}

$desktop = [Environment]::GetFolderPath('Desktop')
if ([string]::IsNullOrEmpty($desktop) -or -not (Test-Path $desktop)) {
    $desktop = Join-Path $env:USERPROFILE 'Desktop'
}

Write-Host ''
Write-Host '=================================================='
Write-Host ' Buffer - put the APK on the Desktop'
Write-Host '=================================================='
Write-Host (' APK     : ' + $apk)

if (-not (Test-Path $apk)) {
    Write-Host ''
    Write-Host '[FAILED] No APK found. Run build.bat first.'
    Write-Host ''
    Write-Host 'Press any key to continue . . .'
    [void][System.Console]::ReadKey($true)
    exit 1
}

$sizeMb = [math]::Round((Get-Item $apk).Length / 1MB, 2)
$dest = Join-Path $desktop ('Buffer-' + $version + '.apk')

Copy-Item -LiteralPath $apk -Destination $dest -Force

Write-Host (' Desktop : ' + $desktop)
Write-Host (' Copied  : ' + $dest)
Write-Host (' Size    : ' + $sizeMb + ' MB')
Write-Host ''
Write-Host 'Send this file to your phone (WeChat file transfer / USB / cloud drive),'
Write-Host 'then tap it on the phone to install. The phone will ask to allow install'
Write-Host 'from unknown apps the first time.'
Write-Host ''
Write-Host 'Press any key to continue . . .'
[void][System.Console]::ReadKey($true)
