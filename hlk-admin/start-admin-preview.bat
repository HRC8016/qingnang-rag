@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo Starting Qingnang Admin Preview on http://127.0.0.1:5190/login
call npm run preview
pause
