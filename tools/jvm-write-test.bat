@echo off
setlocal
set JAVA_HOME=%~dp0..\devtools\jdk-17
set JAVA=%JAVA_HOME%\bin\java.exe

if not exist "%JAVA%" (
  echo [ERROR] java.exe not found: %JAVA%
  pause
  exit /b 1
)

echo ==================================================
echo  Buffer - can the JVM itself create files?
echo ==================================================
echo.

"%JAVA%" "%~dp0WriteTest.java" ^
  "%LOCALAPPDATA%\gradle-home\notifications\8.9" ^
  "%LOCALAPPDATA%\gradle-home\native\8.9\windows-amd64" ^
  "%TEMP%\buffer-jvm-test" ^
  "%~dp0..\.gradle-home\notifications\8.9" ^
  "D:\buffer-build\jvm-test"

echo.
echo exit code: %ERRORLEVEL%
pause
