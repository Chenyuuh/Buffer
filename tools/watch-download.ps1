# Buffer - watch the SDK download while fix-sdk.ps1 is running.
#
# sdkmanager prints its progress bar, but fix-sdk.ps1 captures that output into a
# string, so the console looks frozen. This little window shows the truth: the
# size of the SDK download folders, sampled every 3 seconds.
#
# Double-click tools\watch-download.bat. Close the window (or press Esc / Ctrl+C)
# when you are done looking.

param([int]$Minutes = 10)

$ErrorActionPreference = 'SilentlyContinue'
$root = $PSScriptRoot | Split-Path -Parent
$sdk  = Join-Path $root 'devtools\android-sdk'

function Get-SizeMb {
    param([string]$Path)
    if (-not (Test-Path $Path)) { return 0 }
    $sum = (Get-ChildItem $Path -Recurse -File -ErrorAction SilentlyContinue |
            Measure-Object -Property Length -Sum).Sum
    if (-not $sum) { return 0 }
    return [math]::Round($sum / 1MB, 2)
}

$targets = [ordered]@{
    'sdk total'            = $sdk
    '.temp (downloads)'    = Join-Path $sdk '.temp'
    '.downloadIntermediates' = Join-Path $sdk '.downloadIntermediates'
    'build-tools\34.0.0'   = Join-Path $sdk 'build-tools\34.0.0'
    'platforms\android-34' = Join-Path $sdk 'platforms\android-34'
}

Write-Host ''
Write-Host ' Buffer - SDK download watch (Ctrl+C or close this window to stop)'
Write-Host (' SDK: ' + $sdk)
Write-Host ''

$prev = @{}
$deadline = (Get-Date).AddMinutes($Minutes)

while ((Get-Date) -lt $deadline) {
    if ([Console]::KeyAvailable) {
        $k = [Console]::ReadKey($true)
        if ($k.Key -eq 'Escape') { break }
    }

    $stamp = (Get-Date).ToString('HH:mm:ss')
    Write-Host ('--- ' + $stamp + '  ' + ('-' * 40))

    $totalGrowth = 0
    foreach ($name in $targets.Keys) {
        $p = $targets[$name]
        $mb = Get-SizeMb $p
        $delta = $mb - ($prev[$name])
        $prev[$name] = $mb
        if ($name -eq 'sdk total') { $totalGrowth = $delta }
        $mark = ''
        if ($delta -gt 0.05) { $mark = ('  +' + [math]::Round($delta, 2) + ' MB') }
        $flag = ''
        if ($name -like 'build-tools*' -or $name -like 'platforms*') {
            if ($mb -gt 0) { $flag = '  [appearing]' }
        }
        Write-Host ("  " + $name.PadRight(26) + $mb.ToString().PadLeft(9) + ' MB' + $mark + $flag)
    }

    if ($totalGrowth -gt 0.05) {
        Write-Host '  => DOWNLOADING right now.'
    } else {
        Write-Host '  => no growth in the last 3s (unpacking, computing, or stalled).'
    }
    Write-Host ''

    Start-Sleep -Seconds 3
}

Write-Host 'Stopped.'
