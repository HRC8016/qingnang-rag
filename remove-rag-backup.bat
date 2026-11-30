@echo off
setlocal
schtasks.exe /Delete /TN "Qingnang-Daily-RAG-Backup" /F
if errorlevel 1 (
  echo Delete failed. The task may not exist.
) else (
  echo Qingnang-Daily-RAG-Backup deleted.
)
pause
