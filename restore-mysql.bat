@echo off
setlocal EnableExtensions
rem ============================================================
rem  Qingnang MySQL restore
rem  Usage:
rem    restore-mysql.bat                 restore the newest backup
rem    restore-mysql.bat file.sql        restore a chosen dump
rem  Before restoring, this script creates a safety backup automatically.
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
set "MYSQL=%MYSQL_BIN%\mysql.exe"
set "LOG=%BACKUP_DIR%\restore.log"

if not exist "%MYSQL%" (
  echo [ERROR] mysql client not found: %MYSQL%
  exit /b 1
)

if "%~1"=="" (
  for /f "delims=" %%i in ('powershell -NoProfile -Command "Get-ChildItem -LiteralPath '%BACKUP_DIR%' -Filter '%DB_NAME%_*.sql' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName"' ) do set "DUMPFILE=%%i"
) else (
  set "DUMPFILE=%~1"
)

if not defined DUMPFILE (
  echo [ERROR] no backup file found in %BACKUP_DIR%
  exit /b 1
)
if not exist "%DUMPFILE%" (
  echo [ERROR] backup file not found: %DUMPFILE%
  exit /b 1
)

echo ============================================================
echo  WARNING: this will overwrite tables in database "%DB_NAME%"
echo  host: %DB_HOST%:%DB_PORT%
echo  file: %DUMPFILE%
echo ============================================================
set /p CONFIRM=Type YES to continue: 
if /i not "%CONFIRM%"=="YES" (
  echo [CANCELLED] restore aborted
  exit /b 1
)

echo [1/2] creating safety backup before restore...
call "%ROOT%backup-mysql.bat"
if errorlevel 1 (
  echo [ERROR] safety backup failed; restore aborted
  >>"%LOG%" echo [%date% %time%] ABORTED pre-backup failed
  exit /b 1
)

echo [2/2] restoring %DB_NAME%...
set "MYSQL_PWD=%DB_PASSWORD%"
"%MYSQL%" -h %DB_HOST% -P %DB_PORT% -u %DB_USER% --default-character-set=utf8mb4 "%DB_NAME%" < "%DUMPFILE%"
set "RC=%ERRORLEVEL%"
set "MYSQL_PWD="

if not "%RC%"=="0" (
  echo [ERROR] restore failed with exit code %RC%
  >>"%LOG%" echo [%date% %time%] FAILED %DB_NAME% %DUMPFILE% rc=%RC%
  exit /b 1
)

>>"%LOG%" echo [%date% %time%] OK %DB_NAME% %DUMPFILE%
echo [OK] restore completed: %DUMPFILE%
exit /b 0
