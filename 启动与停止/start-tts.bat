@echo off
"%SystemRoot%\System32\chcp.com" 936 >nul
pushd "%~dp0.."
echo ????????????????????... http://localhost:3002
"%SystemRoot%\System32\netstat.exe" -ano | "%SystemRoot%\System32\findstr.exe" ":3002" >nul
if not errorlevel 1 (
  echo 3002 ?????????????????§µ???????????
  exit /b 0
)

set "PY="
"%SystemRoot%\System32\where.exe" python >nul 2>nul
if not errorlevel 1 (
  python -c "import edge_tts" >nul 2>nul
  if not errorlevel 1 set "PY=python"
)
if not defined PY (
  for /d %%D in ("%LOCALAPPDATA%\Doubao\User Data\sandbox_runtime\bases\*") do (
    if exist "%%D\python\python.exe" (
      "%%D\python\python.exe" -c "import edge_tts" >nul 2>nul
      if not errorlevel 1 set "PY=%%D\python\python.exe"
    )
  )
)
if not defined PY (
  echo [????] ¦Ä????? edge-tts ?? Python?????????????????
  echo ????????: python -m pip install edge-tts
  pause
  exit /b 1
)

:have_python
set PYTHONIOENCODING=utf-8
"%PY%" tts-server.py
pause