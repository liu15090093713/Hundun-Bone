@echo off
rem Start the forum on this computer and open it in the browser.
rem Run build.bat first. Keep the window that opens; closing it stops the forum.
setlocal
cd /d "%~dp0"
set "PORT=5757"

if not exist "run\app.jar" (
    echo [ERROR] run\app.jar is missing. Double-click build.bat first.
    pause
    exit /b 1
)
if not exist "run\web\index.html" (
    echo [ERROR] run\web\index.html is missing. Double-click build.bat first.
    pause
    exit /b 1
)

rem ---- Already running? Then just open the browser ----
set "OPEN_BROWSER=1"
if "%~2"=="/nobrowser" set "OPEN_BROWSER="
curl -s -o NUL -m 3 "http://127.0.0.1:%PORT%/" >nul 2>&1
if not errorlevel 1 (
    echo The forum is already running.
    if defined OPEN_BROWSER start "" "http://127.0.0.1:%PORT%/"
    exit /b 0
)

rem ---- Find a JDK (17 or newer) ----
set "JAVA_EXE="
for /d %%d in ("%USERPROFILE%\.jdks\ms-21*") do if exist "%%d\bin\java.exe" set "JAVA_EXE=%%d\bin\java.exe"
if not defined JAVA_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE set "JAVA_EXE=java"
set "JAVA_MAJOR="
for /f "tokens=3" %%v in ('call "%JAVA_EXE%" -version 2^>^&1 ^| findstr /i "version"') do set "JV=%%~v"
for /f "tokens=1 delims=." %%a in ("%JV%") do set "JAVA_MAJOR=%%a"
if "%JAVA_MAJOR%"=="1" set "JAVA_MAJOR=8"
if %JAVA_MAJOR% LSS 17 (
    echo [ERROR] JDK 17 or newer is required. Found: %JV%
    pause
    exit /b 1
)

rem ---- Sign-in secret: created once and reused, so everyone stays signed in after a restart ----
if not exist "run\jwt.secret" (
    powershell -NoProfile -Command "[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')" > "run\jwt.secret"
)
set "JWT_SECRET="
set /p JWT_SECRET=<"run\jwt.secret"
if not defined JWT_SECRET (
    echo [ERROR] Could not create run\jwt.secret
    pause
    exit /b 1
)

rem ---- Firewall: asked once. Needed only if other people use this computer's forum ----
rem start.bat /nofirewall skips this question (for scripts and tests).
if "%~1"=="/nofirewall" goto skipfirewall
if not exist "run\.firewall-done" (
    echo.
    echo Other people can open this forum through this computer's IP address.
    echo For that, Windows must allow connections to the forum program.
    choice /c YN /n /m "Allow it now? (Y = yes, a Windows confirmation will appear / N = only this computer) "
    if not errorlevel 2 (
        powershell -NoProfile -Command "Start-Process -Verb RunAs -Wait -WindowStyle Hidden netsh -ArgumentList 'advfirewall firewall add rule name=hundunChat dir=in action=allow protocol=TCP localport=%PORT% program=\"%JAVA_EXE%\"'"
        if errorlevel 1 (
            echo The rule was not added. You can run start.bat again to retry.
        ) else (
            echo> "run\.firewall-done"
        )
    ) else (
        echo> "run\.firewall-done"
    )
)
:skipfirewall

set "REDIS_EMBEDDED=true"
set "REDIS_PASSWORD="
set "TURNSTILE_ENABLED=false"
set "SERVER_PORT=%PORT%"

rem ---- Leftover from a previous run ----
rem If the forum was closed abruptly last time, its built-in cache program may still be running
rem and hold port 6379. Stop it (only programs unpacked by the forum itself are touched).
rem (%% is needed in a batch file where a percent sign is meant literally)
powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name like 'redis-server%%'\" | Where-Object { $_.CommandLine -like '*\AppData\Local\Temp\redis-*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }" >nul 2>&1

echo.
echo Starting the forum. Keep this window open; closing it stops the forum.
echo Your address on the local network (give this to other people):
ipconfig | findstr /i "IPv4"
echo.
rem The program looks for the web pages in a "web" folder next to where it is started,
rem so run it from inside the "run" folder.
pushd run
start "hundunChat" /min "%JAVA_EXE%" -Dfile.encoding=UTF-8 -jar "app.jar"
popd

echo Waiting for the forum to come up ...
set /a TRIES=0
rem The pages answer a moment before the program is fully ready, so wait for /api/ping
:wait
curl -s -o NUL -m 3 -w "%%{http_code}" "http://127.0.0.1:%PORT%/api/ping" > "%TEMP%\hundun-ping.txt" 2>nul
set "PING="
set /p PING=<"%TEMP%\hundun-ping.txt"
del "%TEMP%\hundun-ping.txt" >nul 2>&1
if "%PING%"=="200" goto ready
set /a TRIES+=1
if %TRIES% GEQ 60 (
    echo [ERROR] The forum did not come up within two minutes.
    echo         Open the "hundunChat" window in the taskbar to see the reason.
    pause
    exit /b 1
)
rem A redirect-safe 2 second wait (timeout.exe refuses to run when input is redirected)
ping -n 3 127.0.0.1 >nul
goto wait

:ready
echo The forum is running at http://127.0.0.1:%PORT%/
if defined OPEN_BROWSER start "" "http://127.0.0.1:%PORT%/"
exit /b 0
