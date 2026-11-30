@echo off
setlocal EnableExtensions
chcp 65001 >nul
set "PYTHONUTF8=1"
set "PYTHONIOENCODING=utf-8"

where py >nul 2>nul
if not errorlevel 1 (
  py -3 "%~dp0tests\rag_regression.py" %*
) else (
  where python >nul 2>nul
  if errorlevel 1 (
    echo [ERROR] Python 3 not found. Install Python 3 or run tests\rag_regression.py manually.
    if "%~1"=="" pause
    exit /b 2
  )
  python "%~dp0tests\rag_regression.py" %*
)

set "RC=%ERRORLEVEL%"
if "%~1"=="" pause
exit /b %RC%
