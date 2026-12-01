#Requires -Version 5.1
<#
  Buffer - local dev environment installer (JDK 17 + Android SDK + Gradle 8.9)

  Everything goes INSIDE this workspace, under .\devtools\ :
      devtools\jdk-17              Temurin JDK 17 (AGP 8.7 requires 17)
      devtools\android-sdk         Android SDK root (cmdline-tools + platform 35)
      devtools\gradle-8.9          Gradle, used once to generate gradlew
      devtools\downloads           cached zip files (safe to delete)

  It also:
      - writes android\local.properties (sdk.dir, \uXXXX-escaped for non-ASCII paths)
      - appends org.gradle.java.home to android\gradle.properties
      - generates gradlew / gradlew.bat / gradle\wrapper\gradle-wrapper.jar
      - sets user-level JAVA_HOME / ANDROID_HOME / ANDROID_SDK_ROOT and PATH entries

  SDK packages are installed with sdkmanager. If sdkmanager cannot reach Google's
  package index (very common when the machine reaches the internet ONLY through a
  system proxy - Java ignores the Windows proxy settings that .NET honours), this
  script falls back to downloading the exact same official zips from Google's
  repository index and unpacking them into the SDK layout. Same packages, no
  sdkmanager involved.

  Usage:
      powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-dev-env.ps1
      ... -InstallRoot "D:\android-env"     # install to an ASCII path instead
      ... -ProxyHost 127.0.0.1 -ProxyPort 7890
      ... -SkipUserEnv                      # do not touch user environment variables
      ... -SkipGradleWrapper                # skip gradlew generation
      ... -Verify                           # only report what is installed

  All messages are ASCII: Windows PowerShell 5.1 reads a BOM-less .ps1 as ANSI.
#>
[CmdletBinding()]
param(
    [string]$InstallRoot = '',
    [string]$ProxyHost = '',
    [int]$ProxyPort = 0,
    [switch]$SkipUserEnv,
    [switch]$SkipGradleWrapper,
    [switch]$Force,
    [switch]$Verify
)

$ErrorActionPreference = 'Stop'
try { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12 } catch { }

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$workspace = Split-Path -Parent $scriptDir
if ([string]::IsNullOrWhiteSpace($InstallRoot)) { $InstallRoot = Join-Path $workspace 'devtools' }

$jdkDir     = Join-Path $InstallRoot 'jdk-17'
$sdkDir     = Join-Path $InstallRoot 'android-sdk'
$gradleDir  = Join-Path $InstallRoot 'gradle-8.9'
$cacheDir   = Join-Path $InstallRoot 'downloads'
$androidDir = Join-Path $workspace 'android'

$jdkZipName    = 'OpenJDK17U-jdk_x64_windows_hotspot.zip'
$toolsZipName  = 'commandlinetools-win-latest.zip'
$gradleZipName = 'gradle-8.9-bin.zip'

$wantPackages = @('platform-tools', 'platforms;android-35', 'build-tools;35.0.0')

# ------------------------------------------------------------------ helpers
function Write-Step { param([string]$T) Write-Host ''; Write-Host "== $T" -ForegroundColor Cyan }
function Write-Info { param([string]$T) Write-Host "   $T" }
function Ensure-Dir { param([string]$P) if (-not (Test-Path -LiteralPath $P)) { New-Item -ItemType Directory -Path $P -Force | Out-Null } }
function Now-Text { return ([DateTime]::Now).ToString('HH:mm:ss') }

# java.util.Properties (Gradle + AGP local.properties) is read as ISO-8859-1,
# so non-ASCII install paths must be written as \uXXXX escapes.
function ConvertTo-PropertyValue {
    param([string]$Value)
    $sb = New-Object System.Text.StringBuilder
    foreach ($ch in $Value.ToCharArray()) {
        $code = [int]$ch
        if ($ch -eq '\') { [void]$sb.Append('\\') }
        elseif ($code -lt 32 -or $code -gt 126) { [void]$sb.Append(('\u{0:x4}' -f $code)) }
        else { [void]$sb.Append($ch) }
    }
    return $sb.ToString()
}

function Test-ZipUsable {
    # a download killed halfway leaves a plausible-looking file behind: verify it
    # really is a readable zip before trusting the cache.
    param([string]$Path)
    try {
        Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction Stop
        $zip = [System.IO.Compression.ZipFile]::OpenRead($Path)
        $count = $zip.Entries.Count
        $zip.Dispose()
        return ($count -gt 5)
    } catch {
        return $false
    }
}

function Download-WithProgress {
    param([string]$Url, [string]$Target)
    $part = "$Target.part"
    if (Test-Path -LiteralPath $part) { Remove-Item -LiteralPath $part -Force -ErrorAction SilentlyContinue }

    $request = [System.Net.HttpWebRequest]::Create($Url)
    $request.UserAgent = 'buffer-dev-setup/1.0'
    $request.Timeout = 60000
    $request.ReadWriteTimeout = 600000
    $request.AllowAutoRedirect = $true
    $response = $request.GetResponse()
    try {
        $total = [long]$response.ContentLength
        $inStream = $response.GetResponseStream()
        $outStream = [System.IO.File]::Open($part, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write)
        try {
            $buffer = New-Object byte[] 262144
            $done = 0L
            $started = [DateTime]::Now
            $lastTick = $started
            while (($n = $inStream.Read($buffer, 0, $buffer.Length)) -gt 0) {
                $outStream.Write($buffer, 0, $n)
                $done += $n
                $now = [DateTime]::Now
                if (($now - $lastTick).TotalSeconds -ge 1) {
                    $lastTick = $now
                    $elapsed = [math]::Max(0.001, ($now - $started).TotalSeconds)
                    $speed = $done / $elapsed / 1MB
                    if ($total -gt 0) {
                        $pct = [math]::Round($done * 100.0 / $total, 1)
                        $line = '      {0,5:N1}%   {1,7:N1} / {2,7:N1} MB   {3,5:N1} MB/s' -f $pct, ($done / 1MB), ($total / 1MB), $speed
                    } else {
                        $line = '      {0,7:N1} MB downloaded   {1,5:N1} MB/s' -f ($done / 1MB), $speed
                    }
                    Write-Host ("`r" + $line) -NoNewline
                }
            }
        } finally {
            $outStream.Close()
            $inStream.Close()
        }
    } finally {
        $response.Close()
    }
    Write-Host ''
    if ((Get-Item -LiteralPath $part).Length -lt 1MB) { throw 'downloaded file is unexpectedly small' }
    Move-Item -LiteralPath $part -Destination $Target -Force
}

function Get-RemoteFile {
    param([string[]]$Urls, [string]$Target, [string]$Label)
    if ((Test-Path -LiteralPath $Target) -and -not $Force) {
        $size = (Get-Item -LiteralPath $Target).Length
        if ($size -gt 1MB -and (Test-ZipUsable -Path $Target)) {
            Write-Info ("{0} already cached ({1:N1} MB) - skipping download" -f (Split-Path -Leaf $Target), ($size / 1MB))
            return
        }
        Write-Warning 'cached file looks incomplete or corrupt - downloading again'
        Remove-Item -LiteralPath $Target -Force -ErrorAction SilentlyContinue
    }
    Ensure-Dir (Split-Path -Parent $Target)
    $errors = @()
    foreach ($url in ($Urls | Where-Object { $_ })) {
        try {
            Write-Info "downloading $Label"
            Write-Info "  from $url"
            Download-WithProgress -Url $url -Target $Target
            Write-Info ("  done ({0:N1} MB)" -f ((Get-Item -LiteralPath $Target).Length / 1MB))
            return
        } catch {
            $message = $_.Exception.Message
            Write-Warning "  failed: $message"
            $errors += "$url -> $message"
            if (Test-Path -LiteralPath "$Target.part") { Remove-Item -LiteralPath "$Target.part" -Force -ErrorAction SilentlyContinue }
        }
    }
    Write-Host ''
    Write-Warning "could not download $Label from any mirror."
    Write-Warning 'manual fix: download it in a browser and save it as:'
    Write-Warning "  $Target"
    Write-Warning 'then run this script again (it reuses the cached file).'
    throw ($errors -join [Environment]::NewLine)
}

function Expand-ZipTo {
    param([string]$Zip, [string]$Destination)
    if (Test-Path -LiteralPath $Destination) { Remove-Item -LiteralPath $Destination -Recurse -Force }
    Ensure-Dir $Destination
    $ok = $false
    try {
        Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction Stop
        [System.IO.Compression.ZipFile]::ExtractToDirectory($Zip, $Destination)
        $ok = $true
    } catch {
        if ((Get-ChildItem -LiteralPath $Destination -ErrorAction SilentlyContinue | Measure-Object).Count -eq 0) {
            Write-Info '  (using Expand-Archive instead)'
        }
    }
    if (-not $ok) {
        Remove-Item -LiteralPath $Destination -Recurse -Force -ErrorAction SilentlyContinue
        Ensure-Dir $Destination
        Expand-Archive -LiteralPath $Zip -DestinationPath $Destination -Force
    }
}

function Expand-ZipClean {
    param([string]$Zip, [string]$Destination, [switch]$StripTopDirectory)
    $tmp = "$Destination.__tmp"
    if (Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp -Recurse -Force }
    Write-Info "extracting $(Split-Path -Leaf $Zip) ($([math]::Round((Get-Item -LiteralPath $Zip).Length / 1MB, 1)) MB)"
    Expand-ZipTo -Zip $Zip -Destination $tmp
    if (Test-Path -LiteralPath $Destination) { Remove-Item -LiteralPath $Destination -Recurse -Force }
    Ensure-Dir (Split-Path -Parent $Destination)
    if ($StripTopDirectory) {
        $inner = Get-ChildItem -LiteralPath $tmp -Directory | Select-Object -First 1
        if (-not $inner) { throw "unexpected archive layout: $Zip" }
        Move-Item -LiteralPath $inner.FullName -Destination $Destination
        Remove-Item -LiteralPath $tmp -Recurse -Force
    } else {
        Move-Item -LiteralPath $tmp -Destination $Destination
    }
}

function Get-SystemProxy {
    # Windows "Internet Options" proxy. .NET uses it automatically, Java does not.
    try {
        $props = Get-ItemProperty -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Internet Settings' -ErrorAction Stop
        if ([int]$props.ProxyEnable -eq 1 -and $props.ProxyServer) {
            $server = [string]$props.ProxyServer
            if ($server -match '=') {
                $map = @{}
                foreach ($piece in ($server -split ';')) {
                    $kv = $piece -split '=', 2
                    if ($kv.Count -eq 2) { $map[$kv[0].Trim().ToLower()] = $kv[1].Trim() }
                }
                if ($map.ContainsKey('https')) { $server = $map['https'] }
                elseif ($map.ContainsKey('http')) { $server = $map['http'] }
            }
            $server = $server -replace '^https?://', ''
            if ($server -match '^(?<h>[^:]+):(?<p>\d+)$') {
                return @{ Host = $Matches['h']; Port = [int]$Matches['p'] }
            }
        }
    } catch { }
    foreach ($name in @('HTTPS_PROXY', 'https_proxy', 'HTTP_PROXY', 'http_proxy')) {
        $value = [Environment]::GetEnvironmentVariable($name)
        if ($value -and $value -match '^(?:https?://)?(?<h>[^:/]+):(?<p>\d+)') {
            return @{ Host = $Matches['h']; Port = [int]$Matches['p'] }
        }
    }
    return $null
}

function Get-TunaJdkUrl {
    try {
        $index = 'https://mirrors.tuna.tsinghua.edu.cn/Adoptium/17/jdk/x64/windows/'
        $response = Invoke-WebRequest -Uri $index -UseBasicParsing -TimeoutSec 25
        $found = [regex]::Matches($response.Content, 'href="(OpenJDK17U-jdk_x64_windows_hotspot_[0-9._]+\.zip)"')
        if ($found.Count -gt 0) {
            return ($index + $found[$found.Count - 1].Groups[1].Value)
        }
    } catch {
        Write-Verbose "tuna index unavailable: $($_.Exception.Message)"
    }
    return $null
}

# --------------------------------------------------- sdkmanager plumbing
function Invoke-SdkManager {
    param([string[]]$Arguments, [switch]$FeedYes, [switch]$Quiet)
    $lines = New-Object System.Collections.Generic.List[string]
    $converter = {
        param($item)
        $line = [string]$item
        $lines.Add($line)
        if (-not $Quiet) { Write-Host ("      " + $line) }
    }
    if ($FeedYes) {
        $answers = 1..80 | ForEach-Object { 'y' }
        $answers | & $sdkmanager @Arguments 2>&1 | ForEach-Object { & $converter $_ }
    } else {
        & $sdkmanager @Arguments 2>&1 | ForEach-Object { & $converter $_ }
    }
    return [pscustomobject]@{ Code = $LASTEXITCODE; Output = ($lines -join "`n") }
}

function Test-SdkPackages {
    return ((Test-Path -LiteralPath (Join-Path $sdkDir 'platform-tools\adb.exe')) -and
            (Test-Path -LiteralPath (Join-Path $sdkDir 'platforms\android-35')) -and
            (Test-Path -LiteralPath (Join-Path $sdkDir 'build-tools\35.0.0')))
}

function Install-SdkPackages {
    param([hashtable]$Proxy)

    $strategies = New-Object System.Collections.Generic.List[object]
    $strategies.Add([pscustomobject]@{ Name = 'direct'; Extra = @(); Env = @{} })
    $strategies.Add([pscustomobject]@{ Name = 'system proxy (java.net.useSystemProxies)'; Extra = @(); Env = @{ JAVA_TOOL_OPTIONS = '-Djava.net.useSystemProxies=true' } })
    if ($Proxy) {
        $strategies.Add([pscustomobject]@{
            Name  = ("explicit proxy {0}:{1}" -f $Proxy.Host, $Proxy.Port)
            Extra = @('--proxy=http', ("--proxy_host=" + $Proxy.Host), ("--proxy_port=" + $Proxy.Port))
            Env   = @{}
        })
    }

    foreach ($strategy in $strategies) {
        Write-Info ("trying sdkmanager with: " + $strategy.Name)
        $savedEnv = @{}
        foreach ($key in $strategy.Env.Keys) {
            $savedEnv[$key] = [Environment]::GetEnvironmentVariable($key)
            [Environment]::SetEnvironmentVariable($key, $strategy.Env[$key])
        }
        try {
            $licenseArgs = @('--sdk_root=' + $sdkDir, '--licenses') + $strategy.Extra
            $null = Invoke-SdkManager -Arguments $licenseArgs -FeedYes -Quiet
            $installArgs = @('--sdk_root=' + $sdkDir) + $wantPackages + $strategy.Extra
            $result = Invoke-SdkManager -Arguments $installArgs
            if (-not (Test-SdkPackages)) {
                Write-Warning ("  sdkmanager did not install everything (exit {0})" -f $result.Code)
                if ($result.Output -match 'Failed to download any source lists') {
                    Write-Warning '  -> sdkmanager cannot reach the package index (network / proxy)'
                }
            } else {
                Write-Info 'all SDK packages installed'
                return $true
            }
        } finally {
            foreach ($key in $savedEnv.Keys) {
                [Environment]::SetEnvironmentVariable($key, $savedEnv[$key])
            }
        }
    }
    return $false
}

# ------------------------------------------- offline fallback: official zips
function Get-RepositoryZipName {
    param([string]$IndexText, [string]$PackagePath)
    $pattern = '<remotePackage path="' + [regex]::Escape($PackagePath) + '"(?<body>.*?)</remotePackage>'
    $options = [System.Text.RegularExpressions.RegexOptions]::Singleline
    $match = [regex]::Match($IndexText, $pattern, $options)
    if (-not $match.Success) { return $null }
    $body = $match.Groups['body'].Value
    $archives = [regex]::Matches($body, '<archive>(?<a>.*?)</archive>', $options)
    $fallback = $null
    foreach ($archive in $archives) {
        $text = $archive.Groups['a'].Value
        $osMatch = [regex]::Match($text, '<host-os>([^<]+)</host-os>')
        if ($osMatch.Success -and $osMatch.Groups[1].Value -ne 'windows') { continue }
        $urlMatch = [regex]::Match($text, '<url>([^<]+)</url>')
        if (-not $urlMatch.Success) { continue }
        if (-not $osMatch.Success) { return $urlMatch.Groups[1].Value }
        if (-not $fallback) { $fallback = $urlMatch.Groups[1].Value }
    }
    return $fallback
}

function Get-RepositoryIndex {
    $candidates = @(
        'https://dl.google.com/android/repository/repository2-3.xml',
        'https://dl.google.com/android/repository/repository2-2.xml',
        'https://dl.google.com/android/repository/repository2-1.xml'
    )
    foreach ($url in $candidates) {
        try {
            Write-Info "fetching package index: $url"
            $client = New-Object System.Net.WebClient
            $client.Headers.Add('User-Agent', 'buffer-dev-setup/1.0')
            $client.Encoding = [System.Text.Encoding]::UTF8
            $text = $client.DownloadString($url)
            $client.Dispose()
            if ($text -and $text.Length -gt 10000) { return $text }
        } catch {
            Write-Warning "  index unavailable: $($_.Exception.Message)"
        }
    }
    return $null
}

function Install-PackagesFromRepository {
    $indexText = Get-RepositoryIndex
    if (-not $indexText) {
        Write-Warning 'cannot reach Google package index from this machine at all'
        return $false
    }

    $targets = @(
        [pscustomobject]@{ Id = 'platform-tools';       Dir = (Join-Path $sdkDir 'platform-tools');      Cache = 'platform-tools.zip' },
        [pscustomobject]@{ Id = 'platforms;android-35'; Dir = (Join-Path $sdkDir 'platforms\android-35'); Cache = 'platform-35.zip' },
        [pscustomobject]@{ Id = 'build-tools;35.0.0';   Dir = (Join-Path $sdkDir 'build-tools\35.0.0');   Cache = 'build-tools-35.zip' }
    )

    foreach ($target in $targets) {
        if (Test-Path -LiteralPath $target.Dir) {
            $hasContent = (Get-ChildItem -LiteralPath $target.Dir -Force -ErrorAction SilentlyContinue | Measure-Object).Count -gt 0
            if ($hasContent) {
                Write-Info ("{0} already present - skipping" -f $target.Id)
                continue
            }
        }
        $zipName = Get-RepositoryZipName -IndexText $indexText -PackagePath $target.Id
        if (-not $zipName) {
            Write-Warning ("cannot find {0} in the package index" -f $target.Id)
            continue
        }
        Write-Info ("{0} -> {1}" -f $target.Id, $zipName)
        $zipPath = Join-Path $cacheDir $target.Cache
        try {
            Get-RemoteFile -Urls @('https://dl.google.com/android/repository/' + $zipName) -Target $zipPath -Label $target.Id
        } catch {
            Write-Warning ("  could not download {0}: {1}" -f $target.Id, $_.Exception.Message)
            continue
        }

        $tmp = Join-Path $InstallRoot ('_tmp_pkg_' + ($target.Id -replace '[;:]', '_'))
        Expand-ZipTo -Zip $zipPath -Destination $tmp
        $inner = Get-ChildItem -LiteralPath $tmp -Directory | Select-Object -First 1
        if (-not $inner) {
            Write-Warning ("unexpected archive layout for {0}" -f $target.Id)
            Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue
            continue
        }
        Ensure-Dir (Split-Path -Parent $target.Dir)
        if (Test-Path -LiteralPath $target.Dir) { Remove-Item -LiteralPath $target.Dir -Recurse -Force }
        Move-Item -LiteralPath $inner.FullName -Destination $target.Dir
        Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue
        Write-Info ("installed {0}" -f $target.Id)
    }

    return (Test-SdkPackages)
}

function Test-Installed {
    return [pscustomobject]@{
        Jdk        = Test-Path -LiteralPath (Join-Path $jdkDir 'bin\java.exe')
        SdkTool    = Test-Path -LiteralPath (Join-Path $sdkDir 'cmdline-tools\latest\bin\sdkmanager.bat')
        Adb        = Test-Path -LiteralPath (Join-Path $sdkDir 'platform-tools\adb.exe')
        Platform   = Test-Path -LiteralPath (Join-Path $sdkDir 'platforms\android-35')
        BuildTools = Test-Path -LiteralPath (Join-Path $sdkDir 'build-tools\35.0.0')
        Gradlew    = Test-Path -LiteralPath (Join-Path $androidDir 'gradlew.bat')
    }
}

function Show-State {
    $state = Test-Installed
    $fmt = { param($b) if ($b) { 'yes' } else { 'NO ' } }
    Write-Host ''
    Write-Host '  Current state' -ForegroundColor Cyan
    Write-Host ("    JDK 17             : {0}  {1}" -f (& $fmt $state.Jdk), $jdkDir)
    Write-Host ("    cmdline-tools      : {0}  {1}" -f (& $fmt $state.SdkTool), $sdkDir)
    Write-Host ("    platform-tools     : {0}" -f (& $fmt $state.Adb))
    Write-Host ("    platforms;35       : {0}" -f (& $fmt $state.Platform))
    Write-Host ("    build-tools;35.0.0 : {0}" -f (& $fmt $state.BuildTools))
    Write-Host ("    android\gradlew    : {0}" -f (& $fmt $state.Gradlew))
    if ($state.Jdk) {
        try { Write-Host ("    java -version      : {0}" -f ((& (Join-Path $jdkDir 'bin\java.exe') -version 2>&1 | Select-Object -First 1))) } catch { }
    }
    if ($state.Adb) {
        try { Write-Host ("    adb version        : {0}" -f ((& (Join-Path $sdkDir 'platform-tools\adb.exe') version 2>&1 | Select-Object -First 1))) } catch { }
    }
}

# ------------------------------------------------------------------ verify
if ($Verify) {
    Show-State
    return
}

# ------------------------------------------------------------------ preflight
$overallStart = [DateTime]::Now
Write-Host ''
Write-Host 'Buffer - local Android dev environment' -ForegroundColor Green
Write-Host "  workspace  : $workspace"
Write-Host "  install to : $InstallRoot"
Write-Host '  Expected: ~1.2 GB downloaded, ~3 GB on disk, 5-15 minutes.'

$hasNonAscii = ($InstallRoot.ToCharArray() | Where-Object { [int]$_ -gt 126 } | Select-Object -First 1)
if ($hasNonAscii) {
    Write-Warning 'install path has non-ASCII characters (Chinese) - handled via \uXXXX escapes'
    Write-Warning 'if a tool misbehaves later: -InstallRoot "D:\android-env"'
}

Ensure-Dir $InstallRoot
Ensure-Dir $cacheDir

$proxy = $null
if ($ProxyHost -and $ProxyPort -gt 0) {
    $proxy = @{ Host = $ProxyHost; Port = $ProxyPort }
    Write-Info ("using proxy from arguments: {0}:{1}" -f $ProxyHost, $ProxyPort)
} else {
    $proxy = Get-SystemProxy
    if ($proxy) { Write-Info ("detected system proxy: {0}:{1}" -f $proxy.Host, $proxy.Port) }
    else { Write-Info 'no system proxy detected' }
}

# ------------------------------------------------------------------ 1/5 JDK
Write-Step ("1/5  JDK 17 (Temurin LTS)   [{0}]" -f (Now-Text))
if (Test-Path -LiteralPath (Join-Path $jdkDir 'bin\java.exe')) {
    Write-Info 'already installed - skipping'
} else {
    $jdkUrls = @()
    $tunaUrl = Get-TunaJdkUrl
    if ($tunaUrl) { $jdkUrls += $tunaUrl }
    $jdkUrls += 'https://mirrors.tuna.tsinghua.edu.cn/Adoptium/17/jdk/x64/windows/OpenJDK17U-jdk_x64_windows_hotspot_17.0.21.1_2.zip'
    $jdkUrls += 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk'
    Get-RemoteFile -Urls $jdkUrls -Target (Join-Path $cacheDir $jdkZipName) -Label 'JDK 17 (~182 MB)'
    Expand-ZipClean -Zip (Join-Path $cacheDir $jdkZipName) -Destination $jdkDir -StripTopDirectory

    if (-not (Test-Path -LiteralPath (Join-Path $jdkDir 'bin\java.exe'))) {
        $inner = Get-ChildItem -LiteralPath $jdkDir -Directory -ErrorAction SilentlyContinue |
                 Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\java.exe') } |
                 Select-Object -First 1
        if ($inner) {
            Get-ChildItem -LiteralPath $inner.FullName -Force | Move-Item -Destination $jdkDir -Force
            Remove-Item -LiteralPath $inner.FullName -Recurse -Force
        }
    }
    if (-not (Test-Path -LiteralPath (Join-Path $jdkDir 'bin\java.exe'))) {
        throw "JDK layout unexpected: $jdkDir\bin\java.exe not found"
    }
    Write-Info 'JDK installed'
}

# ---------------------------------------------------- 2/5 cmdline-tools
Write-Step ("2/5  Android command-line tools   [{0}]" -f (Now-Text))
$sdkmanager = Join-Path $sdkDir 'cmdline-tools\latest\bin\sdkmanager.bat'
if (Test-Path -LiteralPath $sdkmanager) {
    Write-Info 'already installed - skipping'
} else {
    Get-RemoteFile -Target (Join-Path $cacheDir $toolsZipName) -Label 'Android command-line tools (~150 MB)' -Urls @(
        'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip',
        'https://dl.google.com/android/repository/commandlinetools-win-13114758_latest.zip'
    )
    $tmpTools = Join-Path $InstallRoot '_tmp_cmdline'
    Expand-ZipTo -Zip (Join-Path $cacheDir $toolsZipName) -Destination $tmpTools
    Ensure-Dir (Join-Path $sdkDir 'cmdline-tools')
    $latest = Join-Path $sdkDir 'cmdline-tools\latest'
    if (Test-Path -LiteralPath $latest) { Remove-Item -LiteralPath $latest -Recurse -Force }
    Move-Item -LiteralPath (Join-Path $tmpTools 'cmdline-tools') -Destination $latest
    Remove-Item -LiteralPath $tmpTools -Recurse -Force
    Write-Info 'command-line tools installed'
}

# ---------------------------------------------------- 3/5 SDK packages
Write-Step ("3/5  SDK packages: {0}   [{1}]" -f ($wantPackages -join ', '), (Now-Text))
$env:JAVA_HOME = $jdkDir
$env:ANDROID_HOME = $sdkDir
$env:ANDROID_SDK_ROOT = $sdkDir
$env:Path = "$jdkDir\bin;$sdkDir\platform-tools;$sdkDir\cmdline-tools\latest\bin;$env:Path"

$sdkReady = $false
if (Test-SdkPackages) {
    Write-Info 'all packages already installed - skipping'
    $sdkReady = $true
} else {
    try {
        $sdkReady = Install-SdkPackages -Proxy $proxy
    } catch {
        Write-Warning ("sdkmanager could not run: {0}" -f $_.Exception.Message)
        $sdkReady = $false
    }
    if (-not $sdkReady) {
        Write-Host ''
        Write-Warning 'sdkmanager could not install the packages.'
        Write-Info 'falling back to the official Google zips (the exact same files sdkmanager uses)'
        $sdkReady = Install-PackagesFromRepository
    }
}

if (-not $sdkReady) {
    Write-Host ''
    Write-Warning 'SDK packages could not be installed automatically.'
    Write-Warning 'Options, easiest first:'
    Write-Warning '  1) connect the machine to the internet through a proxy that Java can see:'
    Write-Warning '     rerun with  -ProxyHost 127.0.0.1 -ProxyPort 7890   (use your real port)'
    Write-Warning '  2) install Android Studio once - it downloads the same SDK with its own'
    Write-Warning '     proxy handling, then point this project at it:'
    Write-Warning '     android\local.properties  ->  sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk'
    Write-Warning '  3) copy an SDK folder from another machine into:'
    Write-Warning ("     $sdkDir")
} else {
    Write-Info 'SDK packages ready'
}

# --------------------------------------- 4/5 project wiring
Write-Step ("4/5  project wiring (local.properties, gradlew)   [{0}]" -f (Now-Text))

if (Test-Path -LiteralPath $androidDir) {
    $localProps = Join-Path $androidDir 'local.properties'
    $sdkValue = ConvertTo-PropertyValue -Value $sdkDir
    Set-Content -LiteralPath $localProps -Value "sdk.dir=$sdkValue" -Encoding ASCII
    Write-Info "android\local.properties -> sdk.dir=$sdkDir"

    $gradleProps = Join-Path $androidDir 'gradle.properties'
    $javaHomeLine = 'org.gradle.java.home=' + (ConvertTo-PropertyValue -Value ($jdkDir -replace '\\', '/'))
    $existing = ''
    if (Test-Path -LiteralPath $gradleProps) { $existing = Get-Content -LiteralPath $gradleProps -Raw }
    if ($existing -notmatch '(?m)^\s*org\.gradle\.java\.home=') {
        Add-Content -LiteralPath $gradleProps -Value "`r`n# added by tools/install-dev-env.ps1`r`n$javaHomeLine`r`n" -Encoding ASCII
        Write-Info "android\gradle.properties -> org.gradle.java.home=$jdkDir"
    } else {
        Write-Info 'android\gradle.properties already pins org.gradle.java.home'
    }
} else {
    Write-Warning "android\ folder not found under $workspace - skipped"
}

if ($SkipGradleWrapper) {
    Write-Info 'gradlew generation skipped (-SkipGradleWrapper)'
} elseif (Test-Path -LiteralPath (Join-Path $androidDir 'gradlew.bat')) {
    Write-Info 'android\gradlew.bat already exists - skipping'
} else {
    if (-not (Test-Path -LiteralPath (Join-Path $gradleDir 'bin\gradle.bat'))) {
        Get-RemoteFile -Target (Join-Path $cacheDir $gradleZipName) -Label 'Gradle 8.9 (~130 MB)' -Urls @(
            'https://services.gradle.org/distributions/gradle-8.9-bin.zip',
            'https://downloads.gradle.org/distributions/gradle-8.9-bin.zip'
        )
        Expand-ZipClean -Zip (Join-Path $cacheDir $gradleZipName) -Destination $gradleDir -StripTopDirectory
    }
    # generate the wrapper in a scratch project: running it inside android\ would
    # make Gradle resolve AGP and need the network before we can build at all.
    $scratch = Join-Path $InstallRoot '_tmp_wrapper'
    if (Test-Path -LiteralPath $scratch) { Remove-Item -LiteralPath $scratch -Recurse -Force }
    Ensure-Dir $scratch
    Set-Content -LiteralPath (Join-Path $scratch 'settings.gradle') -Value "rootProject.name = 'wrapper'" -Encoding ASCII
    Push-Location $scratch
    try {
        & (Join-Path $gradleDir 'bin\gradle.bat') wrapper --gradle-version 8.9 --distribution-type bin --no-daemon
    } finally {
        Pop-Location
    }
    if (Test-Path -LiteralPath (Join-Path $scratch 'gradlew.bat')) {
        Copy-Item -LiteralPath (Join-Path $scratch 'gradlew') -Destination $androidDir -Force
        Copy-Item -LiteralPath (Join-Path $scratch 'gradlew.bat') -Destination $androidDir -Force
        $targetWrapper = Join-Path $androidDir 'gradle\wrapper'
        Ensure-Dir $targetWrapper
        Copy-Item -LiteralPath (Join-Path $scratch 'gradle\wrapper\gradle-wrapper.jar') -Destination $targetWrapper -Force
        Copy-Item -LiteralPath (Join-Path $scratch 'gradle\wrapper\gradle-wrapper.properties') -Destination $targetWrapper -Force
        Write-Info 'generated android\gradlew, gradlew.bat, gradle\wrapper\gradle-wrapper.jar'
    }
    Remove-Item -LiteralPath $scratch -Recurse -Force -ErrorAction SilentlyContinue
}

# ---------------------------------------------------- 5/5 env vars
Write-Step ("5/5  user environment variables   [{0}]" -f (Now-Text))
if ($SkipUserEnv) {
    Write-Info 'skipped (-SkipUserEnv)'
} else {
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $jdkDir, 'User')
    [Environment]::SetEnvironmentVariable('ANDROID_HOME', $sdkDir, 'User')
    [Environment]::SetEnvironmentVariable('ANDROID_SDK_ROOT', $sdkDir, 'User')

    $needed = @(
        (Join-Path $jdkDir 'bin'),
        (Join-Path $sdkDir 'platform-tools'),
        (Join-Path $sdkDir 'cmdline-tools\latest\bin')
    )
    $userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
    $entries = @()
    if ($userPath) { $entries = @($userPath -split ';' | Where-Object { $_ -ne '' }) }
    foreach ($entry in $needed) {
        $hit = $entries | Where-Object { $_.TrimEnd('\') -ieq $entry.TrimEnd('\') } | Select-Object -First 1
        if (-not $hit) { $entries += $entry }
    }
    [Environment]::SetEnvironmentVariable('Path', ($entries -join ';'), 'User')
    Write-Info 'JAVA_HOME / ANDROID_HOME / ANDROID_SDK_ROOT set (user scope)'
    Write-Info 'PATH += jdk-17\bin, platform-tools, cmdline-tools\latest\bin  (open a NEW terminal)'
}

# ---------------------------------------------------- summary
Show-State
Write-Host ''
Write-Host ("Finished in {0:N0} min.   [{1}]" -f ((([DateTime]::Now) - $overallStart).TotalMinutes), (Now-Text)) -ForegroundColor Green
Write-Host ''
if ($sdkReady) {
    Write-Host '  Build the app:' -ForegroundColor Cyan
    Write-Host '    cd android'
    Write-Host '    gradlew.bat assembleDebug'
    Write-Host '    apk -> android\app\build\outputs\apk\debug\app-debug.apk'
} else {
    Write-Host '  SDK packages are missing: fix step 3 above, then run this script again.' -ForegroundColor Yellow
}
Write-Host ''
Write-Host '  Or open the android\ folder in Android Studio (it reuses this SDK).'
Write-Host '  Re-run any time: finished steps are skipped.'
