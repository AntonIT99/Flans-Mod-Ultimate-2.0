@echo off
setlocal
set "tasks="
for %%T in (%*) do call :addTask %%T

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-validation.ps1" -Task "Build %*" -OutputMode Full Gradle %tasks%
if errorlevel 1 (
    echo.
    echo Build failed. See the messages above.
    pause
    exit /b 1
)
echo.
echo JARs are in versions\1.20.1\build\libs and versions\1.21.1\build\libs.
pause
exit /b 0

:addTask
set "tasks=%tasks% :forge-1.20.1:%1 :neoforge-1.21.1:%1"
exit /b 0
