@echo off
setlocal
cd /d "%~dp0"
if not defined ARCA_CERTIFICADO goto config
if not defined ARCA_SENHA_CERTIFICADO goto config
if not defined ARCA_BACKUP goto config
if not defined ARCA_HOST goto config
java -jar ARca.jar %1
exit /b %errorlevel%
:config
echo Configure ARCA_HOST, ARCA_CERTIFICADO, ARCA_SENHA_CERTIFICADO e ARCA_BACKUP. Consulte OPERACAO.md.
pause
exit /b 1
