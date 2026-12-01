# Buffer - build the debug APK.
#
# Why this script looks like this:
#   On this machine java.exe may only write INSIDE this workspace folder.
#   Everything the JVM normally keeps elsewhere (GRADLE_USER_HOME, TEMP,
#   ANDROID_USER_HOME, java.io.tmpdir) is redirected into the folder below,
#   otherwise Gradle cannot unpack native-platform.dll and dies on startup.
#
# ASCII only on purpose (PowerShell 5.1 reads .ps1 with the OEM code page).

$ErrorActionPreference = 'Continue'

$root        = $PSScriptRoot
$proj        = Join-Path $root 'android'
$jdk         = Join-Path $root 'devtools\jdk-17'
$sdk         = Join-Path $root 'devtools\android-sdk'
$gradleBat   = Join-Path $root 'devtools\gradle-8.9\bin\gradle.bat'
$gradlewBat  = Join-Path $proj 'gradlew.bat'
$homeDir     = Join-Path $root '.buildhome'
$tmpDir      = Join-Path $root '.tmp'
$androidHome = Join-Path $root '.android-home'
$logDir      = Join-Path $root 'logs'
$apk         = Join-Path $proj 'app\build\outputs\apk\debug\app-debug.apk'

function Line {
    param([string]$text = '')
    Write-Host $text
}

function Fail {
    param([string]$text)
    Line ''
    Line ('[FAILED] ' + $text)
    Line ''
    Line 'Press any key to continue . . .'
    [void][System.Console]::ReadKey($true)
    exit 1
}

Line '=================================================='
Line ' Buffer - build debug APK (workspace-confined)'
Line '=================================================='
Line (" workspace : " + $root)
Line (" JDK       : " + $jdk)
Line (" SDK       : " + $sdk)

$javaExe = Join-Path $jdk 'bin\java.exe'
if (-not (Test-Path $javaExe)) {
    Fail "JDK missing: $jdk - run tools\install-dev-env.bat first"
}
if (-not (Test-Path (Join-Path $sdk 'platforms\android-35'))) {
    Fail "Android SDK platform 35 missing: $sdk - run tools\install-dev-env.bat first"
}

$gradleCmd = $null
if (Test-Path $gradleBat) {
    $gradleCmd = $gradleBat
    Line (" gradle    : " + $gradleBat)
} elseif (Test-Path $gradlewBat) {
    $gradleCmd = $gradlewBat
    Line (" gradle    : " + $gradlewBat + "  (wrapper)")
} else {
    Fail 'Neither devtools\gradle-8.9\bin\gradle.bat nor android\gradlew.bat was found.'
}
Line ''

foreach ($d in @($homeDir, $tmpDir, $androidHome, $logDir, (Join-Path $root '.android'))) {
    if (-not (Test-Path $d)) { [void](New-Item -ItemType Directory -Force -Path $d) }
}

# --- environment: keep every JVM write inside the workspace -----------------
$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:GRADLE_USER_HOME = $homeDir
$env:TEMP = $tmpDir
$env:TMP = $tmpDir
# ANDROID_USER_HOME is the ONLY way to point AGP at the preferences folder.
# ANDROID_PREFS_ROOT / ANDROID_SDK_HOME must stay unset: if two of them differ,
# AGP aborts with AndroidLocationsException ("different paths to the Android
# Preferences folder"). Hence they are cleared below instead of being set.
$env:ANDROID_USER_HOME = $androidHome
Remove-Item Env:ANDROID_PREFS_ROOT -ErrorAction SilentlyContinue
Remove-Item Env:ANDROID_SDK_HOME -ErrorAction SilentlyContinue
# Heap now lives in android/gradle.properties (org.gradle.jvmargs), which makes
# Gradle fork a single-use daemon. That fork keeps only ENVIRONMENT variables:
#   GRADLE_USER_HOME / TEMP / TMP / ANDROID_HOME / ANDROID_USER_HOME
# The -D flags below now only size the launcher JVM. -Duser.home being dropped
# is fine: AGP resolves its preferences folder through ANDROID_USER_HOME, and
# the debug signing key is the committed android/app/debug.keystore.
$env:GRADLE_OPTS = "-Xmx3072m -Dfile.encoding=UTF-8 -Duser.home=$homeDir -Djava.io.tmpdir=$tmpDir"

$pathParts = @(
    (Join-Path $jdk 'bin'),
    (Join-Path $sdk 'platform-tools')
)
$env:PATH = ($pathParts -join ';') + ';' + $env:PATH

# --- local.properties -------------------------------------------------------
# Java properties files are read as ISO-8859-1, so the sdk.dir path is written
# with \uXXXX escapes for anything above 127 (the workspace name is Chinese).
function Write-SdkProps {
    $sb = New-Object System.Text.StringBuilder
    [void]$sb.Append('sdk.dir=')
    foreach ($ch in $sdk.ToCharArray()) {
        $code = [int]$ch
        if ($code -gt 127 -or $ch -eq '\') {
            [void]$sb.Append(('\u{0:X4}' -f $code))
        } else {
            [void]$sb.Append($ch)
        }
    }
    [void]$sb.Append("`r`n")
    $lp = Join-Path $proj 'local.properties'
    [System.IO.File]::WriteAllText($lp, $sb.ToString(), (New-Object System.Text.UTF8Encoding($false)))
    Line (" local.properties -> sdk.dir = " + $sdk)
}
Write-SdkProps

# --- build ------------------------------------------------------------------
function Build {
    param([string[]]$Extra, [string]$Log)

    $argv = @('assembleDebug', '--no-daemon', '--console=plain', '--stacktrace', '-p', $proj) + $Extra
    Line ''
    Line ('> gradle ' + ($argv -join ' '))
    Line '  first build downloads dependencies, this can take several minutes'
    Line '  -------------------------------------------------------------'

    $all = New-Object System.Collections.ArrayList
    # stderr is folded into the pipeline so nothing is lost, and EAP is kept at
    # Continue so a stderr line does not abort the run.
    $saved = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & $gradleCmd @argv 2>&1 | ForEach-Object {
        $line = $_.ToString()
        # PowerShell wraps every stderr line in an ErrorRecord; printing that
        # type name adds nothing but noise.
        if ($line -eq 'System.Management.Automation.RemoteException') { return }
        [void]$all.Add($line)
        Write-Host ('  ' + $line)
    }
    $code = $LASTEXITCODE
    $ErrorActionPreference = $saved

    Line '  -------------------------------------------------------------'
    try {
        [System.IO.File]::WriteAllLines($Log, [string[]]$all.ToArray(), (New-Object System.Text.UTF8Encoding($false)))
    } catch {
        Line ('  (could not write log: ' + $_.Exception.Message + ')')
    }
    return @{ Code = $code; Text = ($all -join "`n") }
}

Line ''
Line '== 1/2 gradle assembleDebug'
$r = Build -Extra @() -Log (Join-Path $logDir 'build-1.log')

if ($r.Code -ne 0) {
    Line ''
    Line '== 2/2 retry with native services disabled'
    $r = Build -Extra @('-Dorg.gradle.native=false') -Log (Join-Path $logDir 'build-2.log')
}

# --- verdict ----------------------------------------------------------------
if ($r.Code -eq 0 -and (Test-Path $apk)) {
    $sizeMb = [math]::Round((Get-Item $apk).Length / 1MB, 2)
    Line ''
    Line '**************************************************'
    Line ('  BUILD OK   ' + $apk)
    Line ('  size: ' + $sizeMb + ' MB')
    Line '**************************************************'
    Line ''
    # Archive this build: dist\Buffer-<version>.apk, keep the newest 10.
    $versionFile = Join-Path $proj 'version.properties'
    $version = 'unknown'
    if (Test-Path $versionFile) {
        $vline = Get-Content $versionFile |
            Where-Object { $_ -match '^\s*APP_VERSION_NAME\s*=' } |
            Select-Object -First 1
        if ($vline) { $version = ($vline -split '=', 2)[1].Trim() }
    }
    $dist = Join-Path $root 'dist'
    [void][System.IO.Directory]::CreateDirectory($dist)
    $archive = Join-Path $dist ('Buffer-' + $version + '.apk')
    Copy-Item $apk $archive -Force
    Get-ChildItem $dist -Filter 'Buffer-*.apk' |
        Sort-Object LastWriteTime -Descending |
        Select-Object -Skip 10 |
        Remove-Item -Force
    Line ('  archived: ' + $archive)
    Line ''
    Line 'Next: double-click install.bat to install it on the phone.'
    Line ''
    Line 'Press any key to continue . . .'
    [void][System.Console]::ReadKey($true)
    exit 0
}

Line ''
Line '[FAILED] gradle exited with an error.'
Line ('  Logs: ' + (Join-Path $logDir 'build-1.log') + ', ' + (Join-Path $logDir 'build-2.log'))
Line ''

# The interesting part of an AGP service failure is the Caused by chain, which
# Gradle only prints with --stacktrace (now always passed).
if ($r.Text -match 'Could not create (provider|service)') {
    Line '  --- cause chain (the real exception is at the bottom) ---'
    $lines = $r.Text -split "`n"
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match 'Caused by:') {
            Line ('  ' + $lines[$i].Trim())
            if ($i + 1 -lt $lines.Count) {
                $next = $lines[$i + 1].Trim()
                if ($next.StartsWith('at ')) { Line ('    ' + $next) }
            }
        }
    }
    Line '  ----------------------------------------------------------'
}

if ($r.Text -match 'Could not resolve|Could not download|Failed to download|Could not GET') {
    Line '  The build cannot reach the Maven repositories (network / proxy).'
    Line '  Ask for the mirror setup: aliyun maven + systemProp proxy.'
} elseif ($r.Text -match 'AccessDenied|Failed to create (parent )?directory|系统找不到|No such file') {
    Line '  Something is still writing outside the workspace.'
    Line '  Send logs\build-2.log and it can be redirected.'
} elseif ($r.Text -match 'Unresolved reference|Type mismatch|Expected |None of the following') {
    Line '  These are Kotlin compile errors - the first "e: " line is the one to fix.'
} else {
    Line '  Read logs\build-2.log, the first line starting with "e: " is the
  first Kotlin error; other failures are configuration ones.'
}
Line ''
Line 'Press any key to continue . . .'
[void][System.Console]::ReadKey($true)
exit 1
