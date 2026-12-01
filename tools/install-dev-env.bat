@echo off
setlocal
chcp 65001 >nul 2>nul
cd /d "%~dp0.."
title Buffer dev environment setup
echo.
echo   Buffer - install JDK 17 + Android SDK 35 + Gradle into .\devtools
echo   folder: %CD%
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-dev-env.ps1" %*
set "RC=%ERRORLEVEL%"
echo.
if not "%RC%"=="0" goto failed
echo   [OK] next: open a NEW terminal, then:  cd android   gradlew.bat assembleDebug
goto end
:failed
echo   [FAILED] exit code %RC%. Scroll up to see the reason.
echo   Quick fixes:
echo     - retry once (finished steps are skipped)
echo     - network blocked: download the zip and put it into devtools\downloads
echo     - open the tools folder and read the .md guide there
:end
echo.
pause
