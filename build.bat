@echo off
setlocal
cd /d "%~dp0"

call gradlew.bat build %*
if errorlevel 1 exit /b %errorlevel%

echo.
echo Build complete:
echo   Plugin JAR:   build\libs\
echo   Resourcepack: build\resourcepack\
