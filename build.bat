@echo off
rem Compiles the Java code into godot\engine\leduc-holdem.jar (Windows). Run the game: java -jar godot\engine\leduc-holdem.jar
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
dir /s /b src\main\java\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt || exit /b 1
del sources.txt
if not exist godot\engine mkdir godot\engine
jar --create --file godot\engine\leduc-holdem.jar --main-class leduc.Launcher -C out .
echo Built godot\engine\leduc-holdem.jar
