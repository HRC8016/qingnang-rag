@echo off
setlocal
"%SystemRoot%\System32\chcp.com" 936 >nul
set "ROOT=%~dp0"

echo ============================================
echo   青囊智答 - 一键启动
echo ============================================
echo.

echo [1/6] 等待 AnythingLLM 服务 (3001) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "for($i=0;$i -lt 30;$i++){ if(Get-NetTCPConnection -LocalPort 3001 -State Listen -ErrorAction SilentlyContinue){ exit 0 }; Start-Sleep -Seconds 1 }; exit 1"
if errorlevel 1 (
  echo   警告: 3001 未启动, 请先打开 AnythingLLM 桌面版, 否则检索会失败.
) else (
  echo   OK: AnythingLLM 已启动
)

echo [2/6] 检查 Ollama 服务 (11434) ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 11434 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
if errorlevel 1 (
  where ollama >nul 2>nul
  if not errorlevel 1 (
    echo   尝试启动 Ollama...
    start "" /min ollama serve
    timeout /t 8 /nobreak >nul
  )
  "%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "if(Get-NetTCPConnection -LocalPort 11434 -State Listen -ErrorAction SilentlyContinue){ exit 0 } else { exit 1 }"
  if errorlevel 1 (
    echo   警告: Ollama 未启动, 问答会失败; 请打开 Ollama 或运行 ollama serve.
  ) else (
    echo   OK: Ollama 已启动
  )
) else (
  echo   OK: Ollama 已启动
)

echo [3/6] 启动后端接口 (8080) ...
start "青囊 Server :8080" "%ROOT%hlk-server\start-server.bat"
timeout /t 12 /nobreak >nul

echo [4/6] 启动管理后台 (5100) ...
start "青囊 Admin :5100" "%ROOT%hlk-admin\start-admin.bat"

echo [5/6] 启动问答页面 (3000) ...
start "青囊 Chat :3000" "%ROOT%启动与停止\start-chat.bat"

echo [6/6] 启动鲸鱼娘语音服务 (3002) ...
start "青囊 TTS :3002" "%ROOT%启动与停止\start-tts.bat"

echo.
echo 等待四个服务就绪, 最多 40 秒 ...
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -Command "$ports=8080,5100,3000,3002; for($i=0;$i -lt 40;$i++){ $ok=0; foreach($p in $ports){ if(Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue){ $ok++ } }; if($ok -eq 4){ exit 0 }; Start-Sleep -Seconds 1 }; exit 1"
if errorlevel 1 (
  echo   启动超时: 请查看四个服务窗口是否报错, 然后重新双击 start-all.bat.
) else (
  echo   四个服务已就绪: 8080 / 5100 / 3000 / 3002
)

echo.
echo --------------------------------------------
echo  后端 API   http://localhost:8080/api/kb/sources
echo  管理后台   http://localhost:5100/hlk/dashboard
echo  问答页面   http://localhost:3000/index.html
echo  鲸鱼娘语音 http://localhost:3002/health
echo --------------------------------------------
echo  看到“四个服务已就绪”后再打开页面, 首次启动约需 15-30 秒.
echo.
pause
