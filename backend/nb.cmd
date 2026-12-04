@echo off
rem NetBoard quick launcher: double-click to start, pass args to control.
rem   nb.cmd            start backend + frontend
rem   nb.cmd stop       stop both
rem   nb.cmd status     show status
rem   nb.cmd open       start and open browser
setlocal
set "PS=pwsh"
where pwsh >nul 2>nul || set "PS=powershell"
"%PS%" -NoProfile -ExecutionPolicy Bypass -File "%~dp0nb.ps1" %*
if "%~1"=="" pause
endlocal