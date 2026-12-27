@echo off
title Flan's Mod Ultimate client with a single pack
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0..\scripts\start-pack-client.ps1" %*
if errorlevel 1 (
    echo.
    echo The client did not start or stopped with an error. See the messages above.
    pause
)
