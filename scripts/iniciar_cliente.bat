@echo off
cd /d "%~dp0.."
title Cliente Jugador - EFOOTBALL BITS
rem Para conectar a otra PC en red local, quita "rem" y pon la IP del servidor:
rem set SERVER_HOST=192.168.1.100

set "MVN_CMD="
if exist "mvnw.cmd" set "MVN_CMD=mvnw.cmd"
if not defined MVN_CMD (
    where mvn >nul 2>&1 && set "MVN_CMD=mvn"
)
if not defined MVN_CMD (
    for /d %%D in ("C:\Program Files\NetBeans*") do (
        if exist "%%~D\netbeans\java\maven\bin\mvn.cmd" set "MVN_CMD=%%~D\netbeans\java\maven\bin\mvn.cmd"
    )
)
if not defined MVN_CMD (
    for /d %%D in ("C:\Program Files\JetBrains\IntelliJ IDEA*" "%LOCALAPPDATA%\Programs\IntelliJ IDEA*") do (
        if exist "%%~D\plugins\maven\lib\maven3\bin\mvn.cmd" set "MVN_CMD=%%~D\plugins\maven\lib\maven3\bin\mvn.cmd"
    )
)
if not defined MVN_CMD (
    echo ERROR: No se encontro Maven en el PATH ni en NetBeans/IntelliJ.
    pause
    exit /b 1
)

echo Iniciando PRProyCliente...
call "%MVN_CMD%" exec:java -Dexec.mainClass="cliente.PRProyCliente"
pause