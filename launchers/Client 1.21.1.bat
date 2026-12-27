@echo off
title Flan's Mod Ultimate client 1.21.1
echo Starting Flan's Mod Ultimate client 1.21.1. The first start can take several minutes.
call "%~dp0..\gradlew.bat" -p "%~dp0.." :neoforge-1.21.1:runClient %*
if errorlevel 1 (
    echo.
    echo The client did not start or stopped with an error. See the messages above.
    pause
)
