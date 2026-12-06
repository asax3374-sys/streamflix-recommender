@echo off
chcp 65001 >nul
cd /d "%~dp0"
title StreamFlix - Sistema de Recomendaciones Java
where java >nul 2>nul
if errorlevel 1 (
  echo ERROR: No se encontro Java. Instala Java 8 o superior.
  pause
  exit /b 1
)
where javac >nul 2>nul
if not errorlevel 1 (
  if not exist out mkdir out
  echo [1/2] Compilando el sistema Java...
  javac -source 1.8 -target 1.8 -encoding UTF-8 -d out src\streamflix\*.java
  if errorlevel 1 (
    echo ERROR: La compilacion fallo. Se intentara usar la version precompilada incluida.
    if not exist out\streamflix\Main.class (
      pause
      exit /b 1
    )
  )
) else (
  if not exist out\streamflix\Main.class (
    echo ERROR: No hay compilador JDK ni clases precompiladas.
    pause
    exit /b 1
  )
  echo No se encontro javac. Se utilizara el ejecutable precompilado compatible con Java 8.
)
echo [2/2] Iniciando StreamFlix...
set STREAMFLIX_PORT=8080
echo Abre el navegador en http://localhost:%STREAMFLIX_PORT%
echo Usuario: ana  ^|  Clave: demo123
echo Administrador: admin  ^|  Clave: streamflix2026
echo Para detener el servidor presiona CTRL+C.
java -Dstreamflix.port=%STREAMFLIX_PORT% -cp out streamflix.Main
pause
