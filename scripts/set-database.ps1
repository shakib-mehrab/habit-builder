# Sends the MongoDB connection string from a local file to Vercel, without showing it.
param(
    [string]$File = 'D:\_secrets\Habit_tracker\habit_tracker_secrets.txt',
    [switch]$CheckOnly
)
$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $File)) { Write-Host "File not found: $File"; exit 1 }
$found = @([regex]::Matches((Get-Content -LiteralPath $File -Raw), 'mongodb(\+srv)?://[^\s"'']+') | ForEach-Object { $_.Value } | Select-Object -Unique)
if ($found.Count -ne 1) { Write-Host "Expected one connection string in the file, found $($found.Count)."; exit 1 }
$uri = $found[0]
if ($uri -match '[<>]') { Write-Host 'The password is still missing: replace <db_password>, including the < and >.'; exit 1 }
if ($uri -notmatch '^mongodb(\+srv)?://[^:/@]+:[^:/@]+@[^@/]+(/.*)?$') {
    Write-Host 'The string does not look right. If the password has symbols such as @ : / it must be URL encoded. A generated password avoids this.'
    exit 1
}
Write-Host 'The connection string looks complete.'
if ($CheckOnly) { exit 0 }

Set-Location (Split-Path $PSScriptRoot)
$uri | pnpm dlx vercel env add MONGODB_URI --environment production --sensitive --yes
if ($LASTEXITCODE -eq 0) { Write-Host 'Saved in Vercel.' } else { Write-Host 'Vercel did not accept it. See the message above.'; exit 1 }
