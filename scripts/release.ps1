# Publishes a new version: builds, tests, signs, and puts it on GitHub. Installed apps then offer it.
# Example: powershell -ExecutionPolicy Bypass -File scripts\release.ps1 -Version 1.1.0 -Notes "What is new"
param(
    [Parameter(Mandatory)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version,
    [Parameter(Mandatory)][string]$Notes
)
$ErrorActionPreference = 'Stop'
function Assert-Ok($what) { if ($LASTEXITCODE) { Write-Host "Stopped: $what failed."; exit 1 } }

$env:JAVA_HOME = 'D:\dev\jdk-17'
$env:GRADLE_USER_HOME = 'D:\dev\gradle-home'
$env:ANDROID_USER_HOME = 'D:\dev\android-home'
$root = Split-Path $PSScriptRoot
Set-Location $root

if (-not (Test-Path 'keys\signing.properties') -or -not (Test-Path 'keys\release.jks')) {
    Write-Host 'The signing key is missing. Copy release.jks and signing.properties from your backup into the keys folder.'; exit 1
}
if (git ls-files keys) { Write-Host 'The signing key is tracked by Git. Remove it before anything is pushed.'; exit 1 }
if (git status --porcelain) { Write-Host 'Commit your changes first.'; exit 1 }
if ((git branch --show-current) -ne 'main') { Write-Host 'Switch to the main branch first.'; exit 1 }
if (git tag --list "v$Version") { Write-Host "Version $Version was already released."; exit 1 }

# Android only accepts an update whose code is higher than the last one.
$props = Join-Path $root 'gradle.properties'
$text = [IO.File]::ReadAllText($props)
$code = [int][regex]::Match($text, 'habit\.versionCode=(\d+)').Groups[1].Value + 1
$text = $text -replace 'habit\.versionCode=\d+', "habit.versionCode=$code" -replace 'habit\.versionName=[^\r\n]+', "habit.versionName=$Version"
[IO.File]::WriteAllText($props, $text)

.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --console=plain
if ($LASTEXITCODE) { git checkout -- gradle.properties; Write-Host 'Stopped: the build or a test failed. Nothing was published.'; exit 1 }

$out = Join-Path $root 'build\release'
New-Item -ItemType Directory -Force $out | Out-Null
$apk = Join-Path $out 'habit-builder.apk'
Copy-Item 'app\build\outputs\apk\release\app-release.apk' $apk -Force
& 'D:\dev\android-sdk\build-tools\37.0.0\apksigner.bat' verify $apk
if ($LASTEXITCODE) { git checkout -- gradle.properties; Write-Host 'Stopped: the app file is not signed properly.'; exit 1 }

$json = [ordered]@{
    code = $code; name = $Version; notes = $Notes
    apk = "https://github.com/shakib-mehrab/habit-builder/releases/download/v$Version/habit-builder.apk"
    size = (Get-Item $apk).Length; sha256 = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
} | ConvertTo-Json
[IO.File]::WriteAllText("$out\update.json", $json)
[IO.File]::WriteAllText("$out\notes.md", $Notes)

git commit -qam "Release $Version"; Assert-Ok 'the commit'
git tag "v$Version"; Assert-Ok 'the tag'
git push -q origin main "v$Version"; Assert-Ok 'the push'
gh release create "v$Version" $apk "$out\update.json" --title "Habit Builder $Version" --notes-file "$out\notes.md" --latest --verify-tag
Assert-Ok 'the GitHub release'
Write-Host "Version $Version is out. Installed apps will offer it within a few hours."
