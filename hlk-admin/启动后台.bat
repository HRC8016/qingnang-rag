@echo off
pushd "%~dp0"
set /p NODEDIR=<"%~dp0node_dir.txt"
echo Starting HLK Admin on http://localhost:5100
"%NODEDIR%\node.exe" "%NODEDIR%\node_modules\npm\bin\npm-cli.js" run dev
pause
