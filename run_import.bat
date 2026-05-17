@echo off
chcp 65001 >nul
echo ============================================
echo   Import du lieu Excel vao MySQL
echo ============================================

set "CP=out;lib\mysql-connector-j.jar;lib\poi-5.5.1.jar;lib\poi-ooxml-5.5.1.jar;lib\poi-ooxml-full-5.5.1.jar;lib\commons-collections4-4.4.jar;lib\xmlbeans-5.3.0.jar;lib\commons-compress-1.26.1.jar;lib\log4j-api-2.21.1.jar;lib\log4j-core-2.21.1.jar;lib\commons-io-2.16.1.jar;lib\slf4j-api-2.0.9.jar;lib\slf4j-simple-2.0.9.jar"

:: Neu truyen duong dan file qua tham so
if "%~1"=="" (
    set FILE_PATH=data\CANBOCOITHI.xlsx
) else (
    set FILE_PATH=%~1
)

echo.
echo Doc file: %FILE_PATH%
echo.
java -cp "%CP%" util.ExcelReader "%FILE_PATH%"
pause
