@echo off
setlocal EnableDelayedExpansion
title Free POS

rem ------------------------------------------------------------------
rem  Free POS launcher
rem  Double-click to start. Keep this window open while you use the POS;
rem  closing it stops the server. Your data is saved in the "data" folder
rem  next to this file - back that folder up regularly.
rem
rem  Optional: set FREEPOS_PORT to use a port other than 8090.
rem ------------------------------------------------------------------

cd /d "%~dp0"

if not defined FREEPOS_PORT set "FREEPOS_PORT=8090"
set "URL=http://localhost:%FREEPOS_PORT%"

if not exist "free-pos.jar" (
  echo [ERROR] free-pos.jar was not found next to start.bat.
  echo         Extract the whole zip file into a folder and run start.bat from there.
  goto :fail
)

rem ---- Java 20 or newer is required ----
where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java is not installed.
  echo.
  echo  Free POS needs Java 21 ^(or newer^). Download the free installer from:
  echo     https://adoptium.net/temurin/releases/?version=21
  echo  Choose "Windows", ".msi", and tick "Set JAVA_HOME" and "Add to PATH" during setup.
  echo  Then run start.bat again.
  goto :fail
)

set "JAVA_MAJOR="
for /f "tokens=3" %%v in ('java -version 2^>^&1 ^| findstr /i "version"') do set "JAVA_VER=%%~v"
for /f "delims=." %%m in ("!JAVA_VER!") do set "JAVA_MAJOR=%%m"
if "!JAVA_MAJOR!"=="1" set "JAVA_MAJOR=8"
if defined JAVA_MAJOR if !JAVA_MAJOR! LSS 20 (
  echo [ERROR] Java !JAVA_VER! is installed, but Free POS needs Java 20 or newer ^(21 recommended^).
  echo         Download it from https://adoptium.net/temurin/releases/?version=21
  goto :fail
)

rem ---- Already running? Just open the browser. ----
netstat -ano | findstr /r /c:":%FREEPOS_PORT% .*LISTENING" >nul
if not errorlevel 1 (
  echo Free POS ^(or another program^) is already using port %FREEPOS_PORT%.
  echo Opening %URL% ...
  if not defined FREEPOS_NO_BROWSER start "" "%URL%"
  "%SystemRoot%\System32\timeout.exe" /t 5 >nul
  exit /b 0
)

if not exist "data" mkdir "data"

echo.
echo  ===============================================
echo   FREE POS
echo   Starting... the browser opens when it's ready.
echo   Address: %URL%
echo   Keep this window open. Close it to stop.
echo  ===============================================
echo.

rem ---- Open the browser in the background once the server answers ----
if not defined FREEPOS_NO_BROWSER (
  start "" /b powershell -NoProfile -WindowStyle Hidden -Command ^
    "for($i=0;$i -lt 120;$i++){try{Invoke-WebRequest -UseBasicParsing '%URL%/' -TimeoutSec 2 | Out-Null; Start-Process '%URL%'; break}catch{Start-Sleep -Seconds 1}}"
)

java -jar "free-pos.jar" ^
  --server.port=%FREEPOS_PORT% ^
  "--spring.datasource.url=jdbc:h2:file:./data/freepos" ^
  --spring.web.resources.static-locations=classpath:/static/ ^
  --spring.jpa.show-sql=false ^
  --spring.h2.console.enabled=false

echo.
echo Free POS has stopped.
pause
exit /b 0

:fail
echo.
pause
exit /b 1
