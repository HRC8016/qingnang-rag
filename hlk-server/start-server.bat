@echo off
pushd "%~dp0"
set /p JH=<"%~dp0java_home.txt"
if exist "%~dp0..\config\local.env" (
  for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%~dp0..\config\local.env") do set "%%A=%%B"
)
echo Starting Qingnang Server on http://localhost:8080
"%JH%\bin\java.exe" -Dfile.encoding=UTF-8 "-Dhlk.export.dir=%~dp0..\exports" "-Dhlk.ui.admin-dir=%~dp0..\hlk-admin\dist" "-Dhlk.ui.chat-dir=%~dp0.." -jar target\hlk-server-1.0.0.jar
pause
