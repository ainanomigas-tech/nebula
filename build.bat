@echo off
rem Сборка Nebula: debug APK -> app\build\outputs\apk\debug\app-debug.apk
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.3.9-hotspot"
set "ANDROID_HOME=C:\Android\Sdk"
set "GRADLE_USER_HOME=C:\Android\gradle-home"
set HTTPS_PROXY=
set HTTP_PROXY=
cd /d "%~dp0"
call gradlew.bat assembleDebug %*
