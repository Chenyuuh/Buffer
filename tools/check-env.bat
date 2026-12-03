@echo off
chcp 65001 >nul 2>nul
title Buffer dev environment - check
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-dev-env.ps1" -Verify
echo.
pause
