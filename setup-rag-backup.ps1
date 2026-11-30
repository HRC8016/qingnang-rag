# Qingnang: register the daily AnythingLLM / LanceDB backup task.
# Default: every day at 02:05, runs backup-anythingllm.bat; retention is handled by that script.
$ErrorActionPreference = 'Stop'

$taskName = 'Qingnang-Daily-RAG-Backup'
$backupBat = Join-Path $PSScriptRoot 'backup-anythingllm.bat'

if (-not (Test-Path -LiteralPath $backupBat)) {
    throw "backup-anythingllm.bat not found: $backupBat"
}

$taskRun = 'cmd /c "' + $backupBat + '"'
& schtasks.exe /Create /TN $taskName /TR $taskRun /SC DAILY /ST 02:05 /F
if ($LASTEXITCODE -ne 0) {
    throw "schtasks /Create failed with exit code $LASTEXITCODE"
}

$settings = New-ScheduledTaskSettingsSet `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -StartWhenAvailable `
    -ExecutionTimeLimit (New-TimeSpan -Minutes 30)
Set-ScheduledTask -TaskName $taskName -Settings $settings | Out-Null

& schtasks.exe /Query /TN $taskName /FO LIST /V
