$ErrorActionPreference = 'Stop'
$dir = 'C:\Users\Cheny\Documents\xwechat_files\wxid_asogsxq4aykj11_62dd\msg\file\2026-12'
$f = Get-ChildItem -LiteralPath $dir -Filter '*last-crash*' | Select-Object -First 1
if (-not $f) { throw 'file not found' }

$t = Get-Content -LiteralPath $f.FullName -Raw -Encoding UTF8
$used = 'UTF8'
if ($t.Contains([char]0xFFFD)) {
  $t = Get-Content -LiteralPath $f.FullName -Raw -Encoding Default
  $used = 'Default(OEM/GBK)'
}

$t2 = $t -replace "`r`n", "`n"
$lines = $t2 -split "`n"
$trailing = ''
if ($t2.EndsWith("`n")) { $trailing = 'yes' } else { $trailing = 'no' }
if ($t2 -match "`r") { $cr = 'yes' } else { $cr = 'no' }

$b0 = [System.IO.File]::ReadAllBytes($f.FullName)
if ($b0.Length -ge 3 -and $b0[0] -eq 0xEF -and $b0[1] -eq 0xBB -and $b0[2] -eq 0xBF) { $bom = 'UTF8-BOM' } else { $bom = 'none' }

$utf8 = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText((Join-Path (Get-Location) 'crash_raw.txt'), $t2, $utf8)

$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine("FILE: " + $f.FullName)
[void]$sb.AppendLine("BYTES: " + $f.Length)
[void]$sb.AppendLine("ENCODING_USED: " + $used)
[void]$sb.AppendLine("HAS_BOM: " + $bom)
[void]$sb.AppendLine("LINE_SPLIT_COUNT: " + $lines.Count)
[void]$sb.AppendLine("ENDS_WITH_NEWLINE: " + $trailing)
[void]$sb.AppendLine("HAS_CR: " + $cr)
[void]$sb.AppendLine("---- BEGIN NUMBERED ----")
for ($i = 0; $i -lt $lines.Count; $i++) {
  [void]$sb.AppendLine(("{0,4}: {1}" -f ($i + 1), $lines[$i]))
}
[void]$sb.AppendLine("---- END NUMBERED ----")
[System.IO.File]::WriteAllText((Join-Path (Get-Location) 'crash_numbered.txt'), $sb.ToString(), $utf8)
Write-Output ("bytes=" + $f.Length + " enc=" + $used + " lines=" + $lines.Count + " hasCR=" + $cr + " endsNL=" + $trailing)
