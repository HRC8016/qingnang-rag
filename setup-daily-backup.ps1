# Qingnang: register the daily MySQL backup task.
# Default: every day at 02:00, runs backup-mysql.bat; retention is handled by that script.
$ErrorActionPreference = 'Stop'

$taskName = 'Qingnang-Daily-MySQL-Backup'
$backupBat = Join-Path $PSScriptRoot 'backup-mysql.bat'

if (-not (Test-Path -LiteralPath $backupBat)) {
    throw "backup-mysql.bat not found: $backupBat"
}

# /TR receives one command line; cmd /c is needed for a .bat file.
$taskRun = 'cmd /c "' + $backupBat + '"'

& schtasks.exe /Create /TN $taskName /TR $taskRun /SC DAILY /ST 02:00 /F
if ($LASTEXITCODE -ne 0) {
    throw "schtasks /Create failed with exit code $LASTEXITCODE"
}

# Allow the task to run on battery and catch up if the 02:00 start was missed.
$settings = New-ScheduledTaskSettingsSet `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -StartWhenAvailable `
    -ExecutionTimeLimit (New-TimeSpan -Minutes 30)
Set-ScheduledTask -TaskName $taskName -Settings $settings | Out-Null

& schtasks.exe /Query /TN $taskName /FO LIST /V
