@echo off
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0setup-daily-backup.ps1"
if errorlevel 1 (
  echo.
  echo [ERROR] Failed to register the daily backup task.
) else (
  echo.
  echo [OK] Daily backup task is registered for 02:00.
)
pause
