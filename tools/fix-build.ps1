# Kept for backwards compatibility: this file used to try several fixes.
# The real answer turned out to be "keep every JVM write inside the project
# folder", which is what build-apk.ps1 now does. This just forwards to it.
#
# ASCII only on purpose.

$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Write-Host 'This script now just runs build-apk.ps1 (same as build.bat).'
Write-Host ''
& (Join-Path $root 'build-apk.ps1')
exit $LASTEXITCODE
