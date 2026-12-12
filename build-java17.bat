@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"
if not exist "gradlew.bat" (
    echo Put this file into the RiverCraft folder next to gradlew.bat.
    pause
    exit /b 1
)
set "JDK17="
if defined JAVA_HOME call :check "%JAVA_HOME%"
for %%R in ("%ProgramFiles%\Eclipse Adoptium" "%ProgramFiles%\Java" "%ProgramFiles%\Microsoft" "%ProgramFiles%\Amazon Corretto" "%ProgramFiles%\BellSoft" "%ProgramFiles%\Zulu" "%USERPROFILE%\.jdks" "%LOCALAPPDATA%\Programs\Eclipse Adoptium") do (
    if not defined JDK17 if exist "%%~R" for /d %%D in ("%%~R\*") do if not defined JDK17 call :check "%%~fD"
)
if not defined JDK17 for /f "delims=" %%J in ('where java.exe 2^>nul') do if not defined JDK17 for %%D in ("%%~dpJ..") do call :check "%%~fD"
if not defined JDK17 (
    echo JDK 17 was not found automatically.
    echo Install JDK 17 or paste its folder path, not the bin folder.
    set /p "MANUAL=JDK 17 folder: "
    call :manual
)
if not defined JDK17 (
    echo A valid JDK 17 is required. Download from https://adoptium.net/temurin/releases/?version=17
    pause
    exit /b 1
)
set "JAVA_HOME=%JDK17%"
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo Using JDK: "%JAVA_HOME%"
"%JAVA_HOME%\bin\java.exe" -version
call gradlew.bat "-Dorg.gradle.java.home=%JAVA_HOME%" --stop
call gradlew.bat "-Dorg.gradle.java.home=%JAVA_HOME%" build
if errorlevel 1 (
    echo Build failed. Send a screenshot of the new error.
    pause
    exit /b 1
)
echo Build successful. Check build\libs.
pause
exit /b 0

:manual
if not defined MANUAL exit /b 0
set "MANUAL=%MANUAL:"=%"
call :check "%MANUAL%"
exit /b 0

:check
if defined JDK17 exit /b 0
if not exist "%~1\bin\java.exe" exit /b 0
if not exist "%~1\bin\javac.exe" exit /b 0
if not exist "%~1\release" exit /b 0
for /f "usebackq tokens=1,* delims==" %%A in ("%~1\release") do if "%%A"=="JAVA_VERSION" for /f "tokens=1 delims=." %%V in ("%%~B") do if "%%V"=="17" set "JDK17=%~f1"
exit /b 0
