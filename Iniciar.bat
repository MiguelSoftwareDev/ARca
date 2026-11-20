@echo off
setlocal
cd /d "%~dp0"
where java >nul 2>nul || (echo Instale o Java 17 ou superior para abrir o ARca. & pause & exit /b 1)
java -jar "ARca.jar" --abrir
if errorlevel 1 pause
