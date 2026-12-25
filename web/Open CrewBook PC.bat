@echo off
title CrewBook Desktop Launcher
cd /d "%~dp0"
echo Starting CrewBook Desktop on http://localhost:8080 ...
start "" "http://localhost:8080"
where py >nul 2>nul && (py -m http.server 8080 & goto :eof)
where python >nul 2>nul && (python -m http.server 8080 & goto :eof)
where python3 >nul 2>nul && (python3 -m http.server 8080 & goto :eof)
echo.
echo Python was not found on this PC.
echo Please install Python from python.org (or use your GitHub Pages web link shown inside CrewBook Android: More - PC ^& Desktop Access).
pause
