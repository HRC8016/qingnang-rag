@echo off
chcp 65001 >nul
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0restore-anythingllm.ps1" %*
set "CODE=%ERRORLEVEL%"
echo.
if "%CODE%"=="0" (echo 恢复脚本执行完成。) else (echo 恢复未完成，退出码 %CODE%。)
pause
exit /b %CODE%
