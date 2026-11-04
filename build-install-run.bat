@echo off
setlocal
cd /d "%~dp0"

call gradlew.bat :app:assembleDebug && adb install -r app\build\outputs\apk\debug\app-debug.apk && adb shell am start -n com.agentlab.bex/.layer01_execution.MainActivity
set "RESULT=%ERRORLEVEL%"

echo.
if not "%RESULT%"=="0" echo Build, install or launch failed. Exit code: %RESULT%
pause
exit /b %RESULT%
