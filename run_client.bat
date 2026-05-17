@echo off
chcp 65001 >nul
echo ============================================
echo   Chay WebSocket CLIENT
echo ============================================

set "CP=out;lib\java_websocket.jar;lib\slf4j-api-2.0.9.jar;lib\slf4j-simple-2.0.9.jar"

:: Neu truyen IP qua tham so: run_client.bat 192.168.1.100
if "%~1"=="" (
    set /p SERVER_IP="Nhap IP may SERVER: "
) else (
    set SERVER_IP=%~1
)

echo.
echo Dang ket noi den: ws://%SERVER_IP%:8887
echo.
java -cp "%CP%" client.PhangThiClient %SERVER_IP%
pause
