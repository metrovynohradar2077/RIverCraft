@echo off
setlocal
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build-windows.ps1"
if errorlevel 1 (echo Build failed. See messages above. & pause & exit /b 1)
echo Build successful. Check build\libs.
pause
