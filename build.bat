@echo off
chcp 65001 >nul
echo ============================================
echo   Build du an PhangThi WebSocket
echo ============================================

:: Tao thu muc output
if not exist "out" mkdir out

:: Classpath chua tat ca JAR trong lib/
set "CP=lib\java_websocket.jar;lib\mysql-connector-j.jar;lib\poi-5.5.1.jar;lib\poi-ooxml-5.5.1.jar;lib\poi-ooxml-full-5.5.1.jar;lib\commons-collections4-4.4.jar;lib\xmlbeans-5.3.0.jar;lib\commons-compress-1.26.1.jar;lib\log4j-api-2.21.1.jar;lib\log4j-core-2.21.1.jar;lib\commons-io-2.16.1.jar;lib\slf4j-api-2.0.9.jar;lib\slf4j-simple-2.0.9.jar"

echo [1/3] Compiling sources...
javac -encoding UTF-8 -cp "%CP%" -d out ^
    src\db\DatabaseConfig.java ^
    src\model\CanBo.java ^
    src\model\PhongThi.java ^
    src\util\ExcelReader.java ^
    src\util\PhanCongManager.java ^
    src\server\PhangThiServer.java ^
    src\client\PhangThiClient.java

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [FAIL] Compile that bai!
    echo Kiem tra:
    echo   1. Da dat du JAR vao thu muc lib/ chua?
    echo   2. Java da cai chua? Chay: java -version
    pause
    exit /b 1
)

echo [2/3] Compile thanh cong!
echo [3/3] Files trong out/:
dir out /s /b *.class 2>nul | find /c ".class"
echo class files da duoc tao.
echo.
echo ============================================
echo  Build THANH CONG!
echo  Chay server: run_server.bat
echo  Chay client: run_client.bat [IP_SERVER]
echo ============================================
pause
