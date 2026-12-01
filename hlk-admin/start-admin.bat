@echo off
setlocal
pushd "%~dp0"

rem ---- 定位 Node: node_dir.txt(可选) -> NODE_HOME -> PATH ----
set "NODE_EXE="
if exist "%~dp0node_dir.txt" set /p NODEDIR=<"%~dp0node_dir.txt"
if defined NODEDIR if exist "%NODEDIR%\node.exe" set "NODE_EXE=%NODEDIR%\node.exe"
if not defined NODE_EXE if defined NODE_HOME if exist "%NODE_HOME%\node.exe" set "NODE_EXE=%NODE_HOME%\node.exe"
if not defined NODE_EXE (
  where node >nul 2>nul
  if not errorlevel 1 for /f "delims=" %%N in ('where node') do if not defined NODE_EXE set "NODE_EXE=%%N"
)
if not defined NODE_EXE (
  echo [ERROR] Node.js not found.
  echo [提示] 只使用后台不需要 Node：启动后端后访问 http://localhost:8080/hlk/dashboard
  echo       需要修改前端源码时，请安装 Node.js 18+ 并在 hlk-admin 目录执行 npm install
  pause
  exit /b 1
)
if not exist "%~dp0node_modules\vite\bin\vite.js" (
  echo [提示] 未安装前端依赖 node_modules。
  echo       后台页面可直接访问 http://localhost:8080/hlk/dashboard （由后端托管 dist）
  echo       要修改源码请先在 hlk-admin 目录执行: npm install
  pause
  exit /b 1
)

echo Starting Qingnang Admin on http://localhost:5100
"%NODE_EXE%" "%~dp0node_modules\vite\bin\vite.js" --port 5100 --host 127.0.0.1
pause