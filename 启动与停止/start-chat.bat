@echo off
pushd "%~dp0.."
set "PY=python"
where python >nul 2>nul
if errorlevel 1 (
  for /d %%D in ("%LOCALAPPDATA%\Doubao\User Data\sandbox_runtime\bases\*") do (
    if exist "%%D\python\python.exe" set "PY=%%D\python\python.exe"
  )
)
echo Æô¶¯ÎÊ´ðÒ³Ãæ http://localhost:3000
"%PY%" -m http.server 3000
pause
