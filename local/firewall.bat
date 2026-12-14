@echo off
rem Check the Windows firewall rule that lets other devices reach the forum (TCP port %1).
rem The real rule is checked every time, so a rule that was deleted or switched off is noticed.
rem When it is missing, the user is asked once whether to add it (Windows asks for administrator approval).
rem Saying N is remembered in run\.firewall-done; delete that file to be asked again.
rem Usage: firewall.bat <port> [rule-name]
setlocal
cd /d "%~dp0"
set "PORT=%~1"
set "RULE=%~2"
if not defined RULE set "RULE=hundunChat"
set "MARKER=run\.firewall-done"
if not exist "run" mkdir "run"

rem ---- Is the rule there and switched on? ----
call :rule_present
if not errorlevel 1 exit /b 0

rem ---- Rule missing. If the user said No before, only remind. ----
set "SAVED="
if exist "%MARKER%" set /p SAVED=<"%MARKER%"
if /i "%SAVED%"=="no" (
    echo.
    echo Note: there is no firewall rule, so only this computer can open the forum.
    echo        To let other devices in, delete run\.firewall-done and run start.bat again.
    exit /b 0
)

rem ---- Ask ----
echo.
echo Other people can open this forum through this computer's IP address.
echo For that, Windows needs a firewall rule that allows connections to this forum.
choice /c YN /n /m "Add it now? (Y = yes, a Windows confirmation will appear / N = only this computer) "
if errorlevel 2 (
    echo no> "%MARKER%"
    echo.
    echo Saved. Only this computer can open the forum.
    exit /b 0
)
if errorlevel 1 (
    rem The question could not be answered: do not save anything, ask again next time
    exit /b 0
)

rem ---- Add the rule (a Windows confirmation will appear) ----
powershell -NoProfile -Command "Start-Process -Verb RunAs -Wait -WindowStyle Hidden netsh -ArgumentList 'advfirewall firewall add rule name=%RULE% dir=in action=allow protocol=TCP localport=%PORT%'" >nul 2>&1

rem ---- Look again, instead of trusting that it worked ----
call :rule_present
if not errorlevel 1 (
    echo yes> "%MARKER%"
    echo.
    echo The firewall rule is in place. Other devices can now reach the forum.
    exit /b 0
)
echo.
echo The rule was not added, so only this computer can open the forum.
echo Run start.bat again to retry.
exit /b 0

:rule_present
powershell -NoProfile -Command "if (Get-NetFirewallRule -DisplayName '%RULE%' -ErrorAction SilentlyContinue | Where-Object { $_.Enabled -eq 'True' }) { exit 0 } else { exit 1 }" >nul 2>&1
exit /b %errorlevel%
