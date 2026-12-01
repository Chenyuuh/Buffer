$ErrorActionPreference = 'Stop'
$l = Get-Content -LiteralPath 'crash_raw.txt' -Encoding UTF8
$n = 0
foreach ($x in $l) { if ($x.StartsWith([char]9)) { $n++ } }
"linesStartingWithTab=$n"
"totalLines=$($l.Count)"
"line5escaped=" + ($l[4] -replace [char]9, '<TAB>')
"line6escaped=" + ($l[5] -replace [char]9, '<TAB>')
"line99=[" + $l[98] + "]"
"line99len=" + $l[98].Length
$raw = Get-Content -LiteralPath 'crash_raw.txt' -Raw
"endsWithNewline=" + $raw.EndsWith([char]10)
"newlineCount=" + (($raw.ToCharArray() | Where-Object { $_ -eq [char]10 }).Count)
