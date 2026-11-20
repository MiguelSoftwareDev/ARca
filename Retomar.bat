@echo off
setlocal
cd /d "%~dp0"
if defined ARCA_HOST goto producao
if defined ARCA_CERTIFICADO goto producao
java -jar "ARca.jar" --retomar --abrir
if errorlevel 1 pause
exit /b
:producao
call Iniciar-Producao.bat --retomar
