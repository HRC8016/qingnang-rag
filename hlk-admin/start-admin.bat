@echo off
pushd "%~dp0"
set /p NODEDIR=<"%~dp0node_dir.txt"
echo Starting Qingnang Admin on http://localhost:5100
"%NODEDIR%\node.exe" "%~dp0node_modules\vite\bin\vite.js" --port 5100 --host 127.0.0.1
pause
