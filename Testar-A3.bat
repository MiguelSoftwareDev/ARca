@echo off
setlocal
cd /d "%~dp0"
where javac >nul 2>nul || (echo Instale o JDK 17 ou superior. & exit /b 1)
set "CLASSES=%TEMP%\arca-test-%RANDOM%-%RANDOM%"
mkdir "%CLASSES%" || exit /b 1
javac --release 17 -encoding UTF-8 -d "%CLASSES%" src\*.java Server\*.java SystemPriority\*.java tests\TesteA3.java tests\TesteCargaA3.java
if errorlevel 1 goto falha
java -cp "%CLASSES%" TesteA3
if errorlevel 1 goto falha
java -cp "%CLASSES%" TesteCargaA3
if errorlevel 1 goto falha
rmdir /s /q "%CLASSES%"
exit /b 0
:falha
rmdir /s /q "%CLASSES%"
exit /b 1
