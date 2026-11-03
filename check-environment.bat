@echo off
chcp 65001 >nul
setlocal
set "ROOT=%~dp0"
set "TEMP_FILE=%TEMP%\android-build-env-%RANDOM%-%RANDOM%.txt"
set "JDK_VERSION=未检测到"
set "GRADLE_VERSION=未检测到"
set "ANDROID_CLI_VERSION=未检测到"
set "SDK_VERSION=未检测到"
set "BUILD_TOOLS_VERSION=未检测到"
set "WRAPPER_VERSION=未生成"
set "JDK_DETECTED="
set "GRADLE_DETECTED="
set "ANDROID_DETECTED="

if defined JAVA_HOME call :ReadJdk
if defined GRADLE_HOME call :ReadGradle
call :ReadAndroidCli
call :ReadAndroidSdk
call :ReadWrapper

echo 需要的环境版本
echo JDK                         17
echo Gradle                      9.6.0
echo Android CLI                 已安装（版本不锁定）
echo Android SDK Platform        API 36
echo Android SDK Build Tools     36.0.0
echo Gradle Wrapper              9.6.0
echo --------------------------------------------------
echo 当前环境的版本
echo JDK                         %JDK_VERSION%
echo Gradle                      %GRADLE_VERSION%
echo Android CLI                 %ANDROID_CLI_VERSION%
echo Android SDK Platform        %SDK_VERSION%
echo Android SDK Build Tools     %BUILD_TOOLS_VERSION%
echo Gradle Wrapper              %WRAPPER_VERSION%

if exist "%TEMP_FILE%" del "%TEMP_FILE%" >nul 2>&1
echo.
pause
endlocal
exit /b

:ReadJdk
if not exist "%JAVA_HOME%\bin\java.exe" (
    set "JDK_VERSION=JAVA_HOME 无效"
    exit /b
)
"%JAVA_HOME%\bin\java.exe" -version >"%TEMP_FILE%" 2>&1
for /f "tokens=3" %%V in ('findstr /i /c:"version" "%TEMP_FILE%"') do if not defined JDK_DETECTED set "JDK_DETECTED=%%~V"
if defined JDK_DETECTED set "JDK_VERSION=%JDK_DETECTED%"
exit /b

:ReadGradle
if not exist "%GRADLE_HOME%\bin\gradle.bat" (
    set "GRADLE_VERSION=GRADLE_HOME 无效"
    exit /b
)
call "%GRADLE_HOME%\bin\gradle.bat" --version >"%TEMP_FILE%" 2>&1
for /f "tokens=2" %%V in ('findstr /b /c:"Gradle " "%TEMP_FILE%"') do if not defined GRADLE_DETECTED set "GRADLE_DETECTED=%%V"
if defined GRADLE_DETECTED set "GRADLE_VERSION=%GRADLE_DETECTED%"
exit /b

:ReadAndroidCli
set "ANDROID_EXE="
for /f "delims=" %%P in ('where android 2^>nul') do if not defined ANDROID_EXE set "ANDROID_EXE=%%P"
if not defined ANDROID_EXE exit /b
"%ANDROID_EXE%" -V >"%TEMP_FILE%" 2>&1
for /f "tokens=1" %%V in ('findstr /r "[0-9][0-9]*\.[0-9][0-9]*\.[0-9][0-9]*" "%TEMP_FILE%"') do if not defined ANDROID_DETECTED set "ANDROID_DETECTED=%%V"
if defined ANDROID_DETECTED set "ANDROID_CLI_VERSION=%ANDROID_DETECTED%"
exit /b

:ReadAndroidSdk
if not defined ANDROID_HOME (
    set "SDK_VERSION=ANDROID_HOME 未配置"
    set "BUILD_TOOLS_VERSION=ANDROID_HOME 未配置"
    exit /b
)
if exist "%ANDROID_HOME%\platforms\android-36\android.jar" (set "SDK_VERSION=API 36 已安装") else set "SDK_VERSION=API 36 未安装"
if exist "%ANDROID_HOME%\build-tools\36.0.0\aapt.exe" (set "BUILD_TOOLS_VERSION=36.0.0 已安装") else set "BUILD_TOOLS_VERSION=36.0.0 未安装"
exit /b

:ReadWrapper
if not exist "%ROOT%gradle\wrapper\gradle-wrapper.properties" exit /b
findstr /i /c:"gradle-9.6.0-" "%ROOT%gradle\wrapper\gradle-wrapper.properties" >nul
if not errorlevel 1 (set "WRAPPER_VERSION=9.6.0") else set "WRAPPER_VERSION=其他版本"
exit /b