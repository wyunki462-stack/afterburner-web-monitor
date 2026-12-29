@echo off
setlocal

if not defined JAVA_HOME (
    if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" (
        set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
    )
)
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

if not exist "%JAVA_HOME%\bin\java.exe" (
    echo [ERROR] Java not found. Set JAVA_HOME or install Android Studio.
    exit /b 1
)
if not exist "%ANDROID_HOME%\platforms" (
    echo [ERROR] Android SDK not found. Set ANDROID_HOME first.
    exit /b 1
)

call "%~dp0gradlew.bat" -p "%~dp0." assembleRelease
if errorlevel 1 exit /b 1

echo.
echo APK: %~dp0app\build\outputs\apk\release\app-release.apk
endlocal
