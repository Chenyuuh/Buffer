# Buffer - install debug APK to a connected phone (keeps app data)
# Run by double-clicking install.bat
# ASCII only on purpose.

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

$sdk = Join-Path $root 'devtools\android-sdk'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$apk = Join-Path $root 'android\app\build\outputs\apk\debug\app-debug.apk'

# java.exe / adb are confined to this folder on this machine: keep their temp
# and user-android state inside it too.
$tmpDir = Join-Path $root '.tmp'
$androidHome = Join-Path $root '.android-home'
foreach ($d in @($tmpDir, $androidHome)) { New-Item -ItemType Directory -Force -Path $d | Out-Null }
$env:TEMP = $tmpDir
$env:TMP = $tmpDir
$env:ANDROID_USER_HOME = $androidHome
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk

function Line { param([string]$t = '') Write-Host $t }

Line '=================================================='
Line ' Buffer - install to phone (replace, data kept)'
Line '=================================================='
Line

if (-not (Test-Path $adb)) {
    Write-Host "[ERROR] adb not found: $adb" -ForegroundColor Red
    Write-Host '        Run tools\install-dev-env.bat first.'
    exit 1
}
if (-not (Test-Path $apk)) {
    Write-Host "[ERROR] APK not found: $apk" -ForegroundColor Red
    Write-Host '        Double-click build.bat first.'
    exit 1
}

Line '[1/3] connected devices:'
& $adb devices
Line

Line '[2/3] installing (replace, keeps data):'
& $adb install -r $apk
$code = $LASTEXITCODE

Line
if ($code -ne 0) {
    Write-Host "[FAILED] adb install exited with code $code." -ForegroundColor Red
    Write-Host '  Common causes:'
    Write-Host '    - INSTALL_FAILED_UPDATE_INCOMPATIBLE: previous build signed with another key.'
    Write-Host '      Uninstall once, then install again.'
    Write-Host '    - INSTALL_FAILED_VERSION_DOWNGRADE: raise APP_VERSION_CODE in android\version.properties'
    Write-Host '    - no device / unauthorized: enable USB debugging, tap Allow on the phone.'
    exit $code
}

Line '[3/3] launching:'
& $adb shell monkey -p com.buffer.timemanager -c android.intent.category.LAUNCHER 1 | Out-Null
Write-Host '      done.' -ForegroundColor Green
exit 0
