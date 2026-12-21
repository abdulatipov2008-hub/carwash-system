@echo off
setlocal
cd /d "%~dp0" || exit /b 1
set "BASH_EXE=%ProgramFiles%\Git\bin\bash.exe"
if not exist "%BASH_EXE%" set "BASH_EXE=%LocalAppData%\Programs\Git\bin\bash.exe"
if not exist "%BASH_EXE%" (
  echo Install Git for Windows and try again.
  goto error
)
where docker.exe >nul 2>&1 || goto error
docker info >nul 2>&1
if errorlevel 1 (
  echo Starting Docker Desktop...
  docker desktop start --timeout 120 || goto error
)
"%BASH_EXE%" scripts/init.sh || goto error
docker compose up -d --build --wait --wait-timeout 240 || goto error
docker compose ps || goto error
"%BASH_EXE%" scripts/check.sh || goto error
echo Ready. Health URL: http://127.0.0.1:8080/health
echo Stop from this directory with docker compose down
pause
exit /b 0
:error
echo Startup failed. Check Docker Desktop, Git for Windows and port 8080.
pause
exit /b 1
