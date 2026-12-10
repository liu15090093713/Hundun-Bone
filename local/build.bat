@echo off
rem Build the backend and the web pages, then put them into local\run.
rem After this, start the forum by double-clicking start.bat.
setlocal
cd /d "%~dp0.."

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
    echo         Install JDK 21, or set JAVA_HOME to it.
    pause
    exit /b 1
)
rem The build tool needs the JDK folder itself (not the bin folder)
for %%j in ("%JAVA_EXE%") do set "JAVA_BIN=%%~dpj"
pushd "%JAVA_BIN%"
cd ..
set "JAVA_HOME=%CD%"
popd
echo Using Java %JV%

rem ---- Backend ----
echo.
echo [1/4] Building the backend ...
pushd back-end\fifteen-hundun
call mvnw.cmd -q -DskipTests package
if errorlevel 1 (
    popd
    echo [ERROR] Backend build failed. See the messages above.
    pause
    exit /b 1
)
popd

rem ---- Web pages ----
echo.
echo [2/4] Building the web pages ...
pushd front-end\hundun-front
if not exist node_modules (
    echo       Installing web dependencies, this happens only once ...
    call pnpm install --no-frozen-lockfile
    if errorlevel 1 (
        popd
        echo [ERROR] Web dependency install failed. Is pnpm installed?
        pause
        exit /b 1
    )
)
call pnpm build
if errorlevel 1 (
    popd
    echo [ERROR] Web build failed. See the messages above.
    pause
    exit /b 1
)
popd

rem ---- Collect into local\run ----
echo.
echo [3/4] Copying the backend program ...
if not exist local\run mkdir local\run
copy /y "back-end\fifteen-hundun\target\fifteen-hundun-0.0.1-SNAPSHOT.jar" "local\run\app.jar" >nul
if errorlevel 1 (
    echo [ERROR] Could not copy the backend program.
    pause
    exit /b 1
)

echo [4/4] Copying the web pages ...
robocopy "front-end\hundun-front\dist" "local\run\web" /MIR /NFL /NDL /NJH /NJS /NP >nul
if errorlevel 8 (
    echo [ERROR] Could not copy the web pages.
    pause
    exit /b 1
)

echo.
echo Done. Double-click start.bat to start the forum.
pause
