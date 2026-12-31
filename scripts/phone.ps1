# Builds the app, installs it on the USB-connected phone and opens it.
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'D:\dev\jdk-17'
$env:GRADLE_USER_HOME = 'D:\dev\gradle-home'
$env:ANDROID_USER_HOME = 'D:\dev\android-home'
Set-Location (Split-Path $PSScriptRoot)
.\gradlew.bat :app:assembleDebug
if ($LASTEXITCODE) { exit $LASTEXITCODE }
$adb = 'D:\dev\platform-tools\adb.exe'
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
if ($LASTEXITCODE) { exit $LASTEXITCODE }
& $adb shell am start -n com.shakibmehrab.habitbuilder.debug/com.shakibmehrab.habitbuilder.MainActivity
