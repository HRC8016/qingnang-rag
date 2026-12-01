@echo off
setlocal EnableExtensions
rem ============================================================
rem  Qingnang MySQL backup
rem  Default: full logical backup of hlk_kb, keep 14 days.
rem  Override DB_HOST / DB_PORT / DB_NAME / DB_USER / DB_PASSWORD
rem  in the environment before running if needed.
rem ============================================================

set "ROOT=%~dp0"
set "MYSQL_BIN="
if exist "%ProgramFiles%\MySQL\MySQL Server 8.0\bin\mysqldump.exe" set "MYSQL_BIN=%ProgramFiles%\MySQL\MySQL Server 8.0\bin"
if not defined MYSQL_BIN if exist "%ProgramFiles(x86)%\MySQL\MySQL Server 8.0\bin\mysqldump.exe" set "MYSQL_BIN=%ProgramFiles(x86)%\MySQL\MySQL Server 8.0\bin"
if not defined MYSQL_BIN if exist "D:\MySQL\MySQL Server 8.0\bin\mysqldump.exe" set "MYSQL_BIN=D:\MySQL\MySQL Server 8.0\bin"
if not defined MYSQL_BIN if defined MYSQL_HOME if exist "%MYSQL_HOME%\bin\mysqldump.exe" set "MYSQL_BIN=%MYSQL_HOME%\bin"
if not defined MYSQL_BIN (
  where mysqldump >nul 2>nul
  if not errorlevel 1 for /f "delims=" %%M in ('where mysqldump') do if not defined MYSQL_BIN set "MYSQL_BIN=%%~dpM"
)
if not defined MYSQL_BIN (
  echo [ERROR] mysqldump not found. Install MySQL 8.0 or set MYSQL_BIN to the MySQL bin directory.
  echo [错误] 未找到 mysqldump，请安装 MySQL 8.0，或设置环境变量 MYSQL_BIN 指向 MySQL 的 bin 目录。
  exit /b 1
)
if not defined DB_HOST set "DB_HOST=127.0.0.1"
if not defined DB_PORT set "DB_PORT=3306"
if not defined DB_NAME set "DB_NAME=hlk_kb"
if not defined DB_USER set "DB_USER=root"
if not defined DB_PASSWORD (
  if exist "%ROOT%config\local.env" (
    for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%ROOT%config\local.env") do (
      if /I "%%A"=="HLK_DB_PASSWORD" set "DB_PASSWORD=%%B"
      if /I "%%A"=="HLK_DB_USERNAME" set "DB_USER=%%B"
    )
  )
)
if not defined DB_PASSWORD (
  echo [ERROR] DB_PASSWORD is not set. Put HLK_DB_PASSWORD in config\local.env or set the environment variable.
  exit /b 1
)

set "BACKUP_DIR=%ROOT%backups\mysql"
set "MYSQLDUMP=%MYSQL_BIN%\mysqldump.exe"
set "LOG=%BACKUP_DIR%\backup.log"

if not exist "%MYSQLDUMP%" (
  echo [ERROR] mysqldump not found: %MYSQLDUMP%
  exit /b 1
)
if not exist "%BACKUP_DIR%" mkdir "%BACKUP_DIR%" >nul 2>&1

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd_HHmmss_fff"' ) do set "STAMP=%%i"
set "OUT=%BACKUP_DIR%\%DB_NAME%_%STAMP%.sql"
set "ERRFILE=%OUT%.err"

echo [%STAMP%] START backup %DB_NAME% -^> %OUT%
set "MYSQL_PWD=%DB_PASSWORD%"
"%MYSQLDUMP%" -h %DB_HOST% -P %DB_PORT% -u %DB_USER% ^
  --default-character-set=utf8mb4 --single-transaction --quick ^
  --routines --triggers --events --no-tablespaces --set-gtid-purged=OFF ^
  --result-file="%OUT%" "%DB_NAME%" 2>"%ERRFILE%"
set "RC=%ERRORLEVEL%"
set "MYSQL_PWD="

if not "%RC%"=="0" (
  echo [ERROR] mysqldump failed, exit code %RC%
  if exist "%ERRFILE%" type "%ERRFILE%"
  if exist "%OUT%" del /q "%OUT%"
  >>"%LOG%" echo [%STAMP%] FAILED %DB_NAME% rc=%RC%
  exit /b 1
)
if not exist "%OUT%" (
  echo [ERROR] dump file was not created
  >>"%LOG%" echo [%STAMP%] FAILED %DB_NAME% no-output
  exit /b 1
)

for %%A in ("%OUT%") do set "SIZE=%%~zA"
if "%SIZE%"=="0" (
  echo [ERROR] dump file is empty
  if exist "%OUT%" del /q "%OUT%"
  >>"%LOG%" echo [%STAMP%] FAILED %DB_NAME% empty
  exit /b 1
)
findstr /C:"CREATE TABLE" "%OUT%" >nul 2>&1
if errorlevel 1 (
  echo [ERROR] dump does not contain CREATE TABLE; refusing to keep it
  if exist "%OUT%" del /q "%OUT%"
  >>"%LOG%" echo [%STAMP%] FAILED %DB_NAME% no-schema
  exit /b 1
)

if exist "%ERRFILE%" del /q "%ERRFILE%"

rem Keep the newest 14 days; older .sql files are removed.
forfiles /p "%BACKUP_DIR%" /m "%DB_NAME%_*.sql" /d -14 /c "cmd /c del @path" >nul 2>&1

>>"%LOG%" echo [%STAMP%] OK %DB_NAME% %OUT% size=%SIZE%
echo [OK] backup created: %OUT%
echo [OK] size: %SIZE% bytes
exit /b 0
