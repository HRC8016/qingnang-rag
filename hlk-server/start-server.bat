@echo off
setlocal
pushd "%~dp0"

rem ---- 定位 Java: java_home.txt(可选) -> JAVA_HOME -> PATH ----
set "JAVA_EXE="
if exist "%~dp0java_home.txt" set /p JH=<"%~dp0java_home.txt"
if defined JH if exist "%JH%\bin\java.exe" set "JAVA_EXE=%JH%\bin\java.exe"
if not defined JAVA_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE (
  where java >nul 2>nul
  if not errorlevel 1 for /f "delims=" %%J in ('where java') do if not defined JAVA_EXE set "JAVA_EXE=%%J"
)
if not defined JAVA_EXE (
  echo [ERROR] Java not found. Please install JDK 17+ and set JAVA_HOME or add java to PATH.
  echo [错误] 未找到 Java，请安装 JDK 17 或更高版本。
  pause
  exit /b 1
)

rem ---- 校验 Java 主版本 ^>= 17 ----
"%JAVA_EXE%" -version > "%TEMP%\qn_java_version.txt" 2>&1
set "JVER="
for /f "tokens=3" %%v in ('type "%TEMP%\qn_java_version.txt" ^| findstr /i "version"') do if not defined JVER set "JVER=%%~v"
del "%TEMP%\qn_java_version.txt" >nul 2>&1
set "JMAJOR=0"
for /f "tokens=1 delims=._-" %%a in ("%JVER%") do set "JMAJOR=%%a"
if %JMAJOR% LSS 17 (
  echo [ERROR] Java 17+ is required, current version: %JVER%
  echo [错误] 当前 Java 版本为 %JVER%，本项目需要 JDK 17 或更高版本。
  echo        请安装 JDK 17+ 并把 JAVA_HOME 指向它，
  echo        或在 hlk-server\java_home.txt 写入 JDK 安装目录（例如 C:\Program Files\Java\jdk-17）。
  pause
  exit /b 1
)

rem ---- 首次运行：自动生成 config\local.env ----
if not exist "%~dp0..\config\local.env" (
  if exist "%~dp0..\config\local.env.example" (
    copy /y "%~dp0..\config\local.env.example" "%~dp0..\config\local.env" >nul 2>nul
    echo.
    echo [INFO] config\local.env not found, generated with default values ^(root / 123456^).
    echo [提示] 未找到配置文件，已按默认值生成 config\local.env（root / 123456）。
    echo        如果你的 MySQL 密码不是 123456，请修改其中的 HLK_DB_PASSWORD 后重新运行本脚本。
    echo.
  )
)
if exist "%~dp0..\config\local.env" (
  for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%~dp0..\config\local.env") do set "%%A=%%B"
)

if not exist "target\hlk-server-1.0.0.jar" (
  echo [ERROR] target\hlk-server-1.0.0.jar not found.
  echo [错误] 未找到后端 jar，请确认仓库完整；如需自行构建请安装 Maven 后执行: mvn -DskipTests package
  pause
  exit /b 1
)

echo Starting Qingnang Server on http://localhost:8080
echo   Java: %JAVA_EXE%
"%JAVA_EXE%" -Dfile.encoding=UTF-8 "-Dhlk.export.dir=%~dp0..\exports" "-Dhlk.ui.admin-dir=%~dp0..\hlk-admin\dist" "-Dhlk.ui.chat-dir=%~dp0.." "-Dhlk.document-root=%~dp0..\知识库源文档" -jar target\hlk-server-1.0.0.jar
if errorlevel 1 (
  echo.
  echo [ERROR] Server exited unexpectedly.
  echo [提示] 启动失败，请依次检查：
  echo        1. MySQL 是否已启动，3306 端口是否可连；
  echo        2. config\local.env 里的 HLK_DB_PASSWORD 是否为你 MySQL 的真实密码；
  echo        3. 数据库 hlk_kb 是否已用 hlk-server\sql\schema.sql 建好；
  echo        4. 8080 端口是否已被其他程序占用（例如本服务已经开着一个窗口）。
)
pause