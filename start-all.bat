@echo off
setlocal
"%SystemRoot%\System32\chcp.com" 936 >nul
set "ROOT=%~dp0"

echo ============================================
echo   青囊智答 - 一键启动
echo ============================================
echo.

echo [1/6] 等待 AnythingLLM 启动 (3001) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "for($i=0;$i -lt 30;$i++){ if(Get-NetTCPConnection -LocalPort 3001 -State Listen -ErrorAction SilentlyContinue){ exit 0 }; Start-Sleep -Seconds 1 }; exit 1"
if errorlevel 1 (
  echo   提示: 3001 未监听, 请先启动 AnythingLLM 桌面版, 否则问答会失败.
) else (
  echo   OK: AnythingLLM 已启动
)

echo [2/6] 检查 Ollama 服务 (11434) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 11434 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if errorlevel 1 (
  where ollama >nul 2>nul
  if not errorlevel 1 (
    echo   正在启动 Ollama...
    start "" /min ollama serve
    timeout /t 8 /nobreak >nul
  )
  "%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 11434 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
  if errorlevel 1 (
    echo   提示: Ollama 未启动, 问答会失败; 请安装 Ollama 后执行 ollama serve.
  ) else (
    echo   OK: Ollama 已启动
  )
) else (
  echo   OK: Ollama 已启动
)

echo [3/6] 启动后端接口 (8080) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if errorlevel 1 (
  start "青囊 Server :8080" "%ROOT%hlk-server\start-server.bat"
  timeout /t 12 /nobreak >nul
) else (
  echo   OK: 8080 已在运行，跳过启动^(需要重启请先运行 stop-all.bat^)
)

echo [4/6] 启动管理后台 (5100) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 5100 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if errorlevel 1 (
  if exist "%ROOT%hlk-admin\node_modules\vite\bin\vite.js" (
    start "青囊 Admin :5100" "%ROOT%hlk-admin\start-admin.bat"
  ) else (
    echo   未检测到前端依赖, 后台改由后端托管: http://localhost:8080/hlk/dashboard
  )
) else (
  echo   OK: 5100 已在运行，跳过启动
)

echo [5/6] 启动问答页面 (3000) ...
set "CHAT_URL=http://localhost:8080/chat/index.html"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if not errorlevel 1 (
  set "CHAT_URL=http://localhost:3000/index.html"
  echo   OK: 3000 已在运行，跳过启动
) else (
  where python >nul 2>nul
  if not errorlevel 1 (
    start "青囊 Chat :3000" "%ROOT%启动与停止\start-chat.bat"
    set "CHAT_URL=http://localhost:3000/index.html"
  ) else (
    echo   未检测到 Python, 问答页改由后端托管: http://localhost:8080/chat/index.html
  )
)

echo [6/6] 启动鲸鱼娘语音服务 (3002) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 3002 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if not errorlevel 1 (
  echo   OK: 3002 已在运行，跳过启动
) else (
  where python >nul 2>nul
  if not errorlevel 1 (
    start "青囊 TTS :3002" "%ROOT%启动与停止\start-tts.bat"
  ) else (
    echo   未检测到 Python, 跳过语音播报^(不影响问答^)
  )
)

echo.
echo 等待服务就绪, 最长 40 秒 ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "$ports=8080; for($i=0;$i -lt 40;$i++){ $ok=0; foreach($p in $ports){ if(Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue){ $ok++ } }; if($ok -eq 1){ exit 0 }; Start-Sleep -Seconds 1 }; exit 1"
if errorlevel 1 (
  echo   启动超时: 请查看各个服务窗口是否报错, 然后重新双击 start-all.bat.
) else (
  echo   后端已启动: 8080
)

echo.
echo --------------------------------------------
echo  后端 API   http://localhost:8080/api/kb/sources
echo  管理后台   http://localhost:8080/hlk/dashboard
echo  问答页面   %CHAT_URL%
echo  语音服务   http://localhost:3002/health
echo --------------------------------------------
echo   若本机已装前端依赖, 后台也可用 http://localhost:5100
echo   首次启动模型加载约需 15-30 秒.
echo.
pause