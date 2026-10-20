@echo off
rem Builds the folder to send to players (Windows). Players need Java 17+, not Godot.
rem   dist\LeducHoldem\leduc-holdem.jar                  <- players start this
rem   dist\LeducHoldem\game\windows\LeducHoldem.exe
rem   dist\LeducHoldem\game\macos\LeducHoldem.app
rem   dist\LeducHoldem.zip                               <- the same folder, zipped
rem Needs the Godot path in launcher.properties and the export templates
rem (Godot editor: Editor > Manage Export Templates > Download and Install).
cd /d "%~dp0"

set GODOT=
for /f "usebackq tokens=1,* delims==" %%a in ("launcher.properties") do if "%%a"=="godot" set "GODOT=%%~b"
if "%GODOT%"=="" (
    echo Put the path to Godot in launcher.properties first: godot=C:\...\Godot_v4.7.2-stable_win64.exe
    exit /b 1
)
rem the _console version waits for the export and shows its messages
if exist "%GODOT:.exe=_console.exe%" set "GODOT=%GODOT:.exe=_console.exe%"

call "%~dp0build.bat" || exit /b 1

set OUT=dist\LeducHoldem
if exist dist rmdir /s /q dist
mkdir %OUT%\game\windows
mkdir %OUT%\game\macos
copy /y godot\engine\leduc-holdem.jar %OUT%\ >nul
copy /y PLAYERS-README.txt %OUT%\README.txt >nul

echo Exporting Windows...
"%GODOT%" --headless --path godot --export-release "Windows" "../%OUT%/game/windows/LeducHoldem.exe"
if not exist %OUT%\game\windows\LeducHoldem.exe (
    echo Windows export failed. Are the export templates installed?
    exit /b 1
)

echo Exporting macOS...
"%GODOT%" --headless --path godot --export-release "macOS" "../dist/LeducHoldem-macos.zip"
if not exist dist\LeducHoldem-macos.zip (
    echo macOS export failed: install the full export templates in the Godot editor
    echo ^(Editor ^> Manage Export Templates ^> Download and Install^), then run this again.
    rmdir %OUT%\game\macos
) else (
    tar -xf dist\LeducHoldem-macos.zip -C %OUT%\game\macos
    del dist\LeducHoldem-macos.zip
)

tar -a -c -f dist\LeducHoldem.zip -C dist LeducHoldem
echo.
echo Done: dist\LeducHoldem.zip
