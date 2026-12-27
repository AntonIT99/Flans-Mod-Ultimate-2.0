@echo off
title Flan's Mod Ultimate client 1.20.1 - Player2
echo Starting Flan's Mod Ultimate client 1.20.1 - Player2. The first start can take several minutes.
call "%~dp0..\gradlew.bat" -p "%~dp0.." :forge-1.20.1:runClient2 %*
if errorlevel 1 (
    echo.
    echo The client did not start or stopped with an error. See the messages above.
    pause
)
