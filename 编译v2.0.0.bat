@echo off
echo ========================================
echo   编译 Buffer v2.0.0
echo ========================================
echo.

cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "build-safe.ps1"

if errorlevel 1 (
    echo.
    echo 编译失败！
    pause
    exit /b 1
)

echo.
echo ✅ 编译成功！APK已复制到桌面
pause
