@echo off
gradle --version
if errorlevel 1 exit /b %errorlevel%
gradle :app:assembleDebug
if errorlevel 1 exit /b %errorlevel%
echo APK: app\build\outputs\apk\debug\app-debug.apk
