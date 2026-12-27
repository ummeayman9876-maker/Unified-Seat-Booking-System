@echo off
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -d out -sourcepath src src\com\usbs\Main.java || exit /b 1
java -cp "out;lib\h2.jar" com.usbs.Main
