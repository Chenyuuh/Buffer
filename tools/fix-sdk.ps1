# Buffer - install the extra SDK bits AGP asks for and accept all licences.
#
# Why: the first real Gradle run got past configuration and then stopped with
#   Failed to install the following Android SDK packages as some licences have
#   not been accepted.  build-tools;34.0.0
# AGP wants a build-tools version that was not installed, and the licence for
# it was never accepted. This script accepts every licence and installs the
# two packages AGP may ask for.
#
# ASCII only on purpose.

$ErrorActionPreference = 'Continue'

$root    = $PSScriptRoot | Split-Path -Parent
$jdk     = Join-Path $root 'devtools\jdk-17'
$sdk     = Join-Path $root 'devtools\android-sdk'
$sdkMgr  = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'
$tmpDir  = Join-Path $root '.tmp'
$androidHome = Join-Path $root '.android-home'

function Line { param([string]$t = '') Write-Host $t }

Line '=================================================='
Line ' Buffer - accept SDK licences + install build-tools 34'
Line '=================================================='
Line (" SDK : " + $sdk)
Line ''

if (-not (Test-Path $sdkMgr)) {
    Line ('[FAILED] sdkmanager not found: ' + $sdkMgr)
    Line 'Run tools\install-dev-env.bat first.'
    Line ''
    Line 'Press any key to continue . . .'
    [void][System.Console]::ReadKey($true)
    exit 1
}

if (-not (Test-Path $tmpDir)) { [void](New-Item -ItemType Directory -Force -Path $tmpDir) }
if (-not (Test-Path $androidHome)) { [void](New-Item -ItemType Directory -Force -Path $androidHome) }

# Same workspace-confined environment as build-apk.ps1.
$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:ANDROID_USER_HOME = $androidHome
Remove-Item Env:ANDROID_PREFS_ROOT -ErrorAction SilentlyContinue
Remove-Item Env:ANDROID_SDK_HOME -ErrorAction SilentlyContinue
$env:TEMP = $tmpDir
$env:TMP = $tmpDir
$env:PATH = (Join-Path $jdk 'bin') + ';' + (Join-Path $sdk 'platform-tools') + ';' + $env:PATH

# 1) accept every licence
Line '== 1/2 sdkmanager --licenses'
$yes = (1..200 | ForEach-Object { 'y' }) -join "`n"
$licOut = ($yes | & $sdkMgr --sdk_root=$sdk --licenses 2>&1 | Out-String)
Line $licOut.Trim()
Line ''

# 2) install the packages AGP asked for
Line '== 2/2 install build-tools;34.0.0 + platforms;android-34'
$pkgOut = (& $sdkMgr --sdk_root=$sdk 'build-tools;34.0.0' 'platforms;android-34' 2>&1 | Out-String)
Line $pkgOut.Trim()
Line ''

$bt34 = Join-Path $sdk 'build-tools\34.0.0'
$pf34 = Join-Path $sdk 'platforms\android-34'
Line '== result'
Line ('  build-tools;34.0.0 : ' + $(if (Test-Path $bt34) { 'installed' } else { 'MISSING' }))
Line ('  platforms;android-34 : ' + $(if (Test-Path $pf34) { 'installed' } else { 'MISSING' }))
Line ''

if ((Test-Path $bt34) -or ($pkgOut -match 'already installed')) {
    Line 'Done. Now run build.bat again.'
} else {
    Line 'The package did not install. Check the output above:'
    Line '  - "Failed to download any source lists" -> network/proxy problem'
    Line '  - "Warning: License ... not accepted"    -> run this script again'
}
Line ''
Line 'Press any key to continue . . .'
[void][System.Console]::ReadKey($true)
