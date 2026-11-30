@echo off
setlocal
schtasks /Delete /TN "Qingnang-Daily-MySQL-Backup" /F
if errorlevel 1 (
  echo [WARN] Task not found or could not be deleted.
) else (
  echo [OK] Daily backup task removed.
)
pause
